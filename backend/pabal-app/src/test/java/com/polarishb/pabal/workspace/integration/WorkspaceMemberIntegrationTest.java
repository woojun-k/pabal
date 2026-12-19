package com.polarishb.pabal.workspace.integration;

import com.polarishb.pabal.authorization.RbacPermissionStore;
import com.polarishb.pabal.support.PabalSpringBootIntegrationTest;
import com.polarishb.pabal.tenant.application.command.handler.CreateTenantCommandHandler;
import com.polarishb.pabal.tenant.application.command.input.CreateTenantCommand;
import com.polarishb.pabal.user.application.command.handler.CreateUserCommandHandler;
import com.polarishb.pabal.user.application.command.input.CreateUserCommand;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;

import javax.sql.DataSource;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.Statement;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

@PabalSpringBootIntegrationTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "pabal.websocket.room-access.recheck-interval=200ms"
)
class WorkspaceMemberIntegrationTest {

    private final HttpClient httpClient = HttpClient.newHttpClient();

    @LocalServerPort
    private int port;

    @Autowired
    private CreateTenantCommandHandler createTenant;

    @Autowired
    private CreateUserCommandHandler createUser;

    @Autowired
    private RbacPermissionStore permissionStore;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private DataSource dataSource;

    private UUID tenantId;
    private UUID ownerId;
    private UUID userId;
    private String workspaceId;

    @BeforeEach
    void setUp() throws Exception {
        tenantId = newTenant();
        ownerId = newUser(tenantId);
        userId = newUser(tenantId);
        workspaceId = field(post(ownerId, "/workspaces", "{\"name\":\"Engineering\"}"), "workspaceId");
    }

    @Test
    void added_user_can_join_and_use_a_channel() throws Exception {
        String channelId = createChannel("general", false);
        assertError(put(userId, "/chat-rooms/" + channelId + "/members/me"), 403, "MSG403007");

        HttpResponse<String> added = addMember(ownerId, userId);

        assertThat(added.statusCode()).isEqualTo(200);
        assertThat(field(added, "userId")).isEqualTo(userId.toString());
        assertThat(field(added, "role")).isEqualTo("MEMBER");
        assertThat(put(userId, "/chat-rooms/" + channelId + "/members/me").statusCode()).isEqualTo(204);
        assertThat(sendMessage(userId, channelId).statusCode()).isEqualTo(200);
    }

    @Test
    void adding_is_rejected_for_duplicates_and_users_outside_the_tenant() throws Exception {
        assertThat(addMember(ownerId, userId).statusCode()).isEqualTo(200);
        assertError(addMember(ownerId, userId), 409, "WSP409003");
        assertError(addMember(ownerId, newUser(newTenant())), 400, "CMN002");
    }

    @Test
    void simultaneous_adds_of_the_same_user_succeed_only_once() throws Exception {
        assertThat(runTogether(
                () -> addMember(ownerId, userId).statusCode(),
                () -> addMember(ownerId, userId).statusCode()
        )).containsExactlyInAnyOrder(200, 409);
    }

    @Test
    void members_and_users_of_other_tenants_cannot_manage_members() throws Exception {
        UUID otherUserId = newUser(tenantId);
        assertError(addMember(otherUserId, userId), 403, "WSP403001");
        addMember(ownerId, userId);
        assertError(addMember(userId, otherUserId), 403, "WSP403001");
        assertError(removeMember(userId, ownerId), 403, "WSP403001");

        UUID foreignTenantId = newTenant();
        UUID foreignId = newUser(foreignTenantId);
        String foreignAdminToken = token(foreignId, foreignTenantId, "tenant_admin");
        assertError(send(foreignAdminToken, "POST", membersPath(), "{\"userId\":\"%s\"}".formatted(foreignId)),
                404, "WSP404001");
        assertError(send(foreignAdminToken, "DELETE", membersPath() + "/" + userId, null), 404, "WSP404001");
        assertThat(isActiveMember(userId)).isTrue();
    }

    @Test
    void admin_can_remove_only_plain_members() throws Exception {
        UUID adminId = newUser(tenantId);
        UUID otherAdminId = newUser(tenantId);
        for (UUID id : List.of(userId, adminId, otherAdminId)) {
            addMember(ownerId, id);
        }
        setRole(adminId, "ADMIN");
        setRole(otherAdminId, "ADMIN");

        assertError(removeMember(adminId, otherAdminId), 403, "WSP403001");
        assertError(removeMember(adminId, ownerId), 403, "WSP403001");
        assertThat(removeMember(adminId, userId).statusCode()).isEqualTo(204);
        assertThat(removeMember(ownerId, otherAdminId).statusCode()).isEqualTo(204);
        assertThat(isActiveMember(adminId)).isTrue();
    }

    @Test
    void last_owner_cannot_be_removed_even_by_tenant_admin() throws Exception {
        String tenantAdminToken = token(newUser(tenantId), tenantId, "tenant_admin");

        assertError(send(tenantAdminToken, "DELETE", membersPath() + "/" + ownerId, null), 409, "WSP409001");

        assertThat(isActiveMember(ownerId)).isTrue();
    }

    @Test
    void two_owners_removing_each_other_leave_one_owner() throws Exception {
        addMember(ownerId, userId);
        setRole(userId, "OWNER");

        assertThat(runTogether(
                () -> removeMember(ownerId, userId).statusCode(),
                () -> removeMember(userId, ownerId).statusCode()
        )).containsExactlyInAnyOrder(204, 403);

        assertThat(isActiveMember(ownerId) ^ isActiveMember(userId)).isTrue();
    }

    @Test
    void removed_member_loses_channels_and_does_not_regain_them_when_added_again() throws Exception {
        addMember(ownerId, userId);
        String publicId = createChannel("general", false);
        String privateId = createChannel("secret", true, userId);
        String otherWorkspaceId = workspaceId;
        workspaceId = field(post(ownerId, "/workspaces", "{\"name\":\"Other\"}"), "workspaceId");
        addMember(ownerId, userId);
        String unrelatedId = createChannel("general", true, userId);
        workspaceId = otherWorkspaceId;
        put(userId, "/chat-rooms/" + publicId + "/members/me");

        assertThat(removeMember(ownerId, userId).statusCode()).isEqualTo(204);

        for (String channelId : List.of(publicId, privateId)) {
            assertThat(get(userId, "/chat-rooms/" + channelId + "/messages").statusCode()).isEqualTo(403);
            assertThat(sendMessage(userId, channelId).statusCode()).isEqualTo(403);
        }
        assertThat(get(userId, "/chat-rooms").body()).contains(unrelatedId).doesNotContain(publicId, privateId);
        assertError(removeMember(ownerId, userId), 404, "WSP404002");

        setRole(userId, "ADMIN");
        assertThat(field(addMember(ownerId, userId), "role")).isEqualTo("MEMBER");
        assertThat(get(userId, "/chat-rooms/" + privateId + "/messages").statusCode()).isEqualTo(403);
        assertError(put(userId, "/chat-rooms/" + privateId + "/members/me"), 403, "MSG403007");
        assertThat(put(userId, "/chat-rooms/" + publicId + "/members/me").statusCode()).isEqualTo(204);
    }

    @Test
    void removal_also_leaves_a_channel_being_created_at_the_same_time() throws Exception {
        addMember(ownerId, userId);

        List<HttpResponse<String>> responses = runWhileBlocking("chat_room_member",
                () -> createChannelWith(userId),
                () -> removeMember(ownerId, userId));

        assertThat(responses.get(0).statusCode()).as(responses.get(0).body()).isBetween(200, 201);
        assertThat(responses.get(1).statusCode()).isEqualTo(204);
        addMember(ownerId, userId);
        String channelId = field(responses.get(0), "chatRoomId");
        assertThat(get(userId, "/chat-rooms/" + channelId + "/messages").statusCode()).isEqualTo(403);
    }

    @Test
    void removal_also_leaves_a_channel_being_joined_at_the_same_time() throws Exception {
        addMember(ownerId, userId);
        String channelId = createChannel("general", false);

        List<HttpResponse<String>> responses = runWhileBlocking("chat_room_member",
                () -> put(userId, "/chat-rooms/" + channelId + "/members/me"),
                () -> removeMember(ownerId, userId));

        assertThat(responses).extracting(HttpResponse::statusCode).containsExactly(204, 204);
        addMember(ownerId, userId);
        assertThat(get(userId, "/chat-rooms/" + channelId + "/messages").statusCode()).isEqualTo(403);
    }

    @Test
    void member_being_removed_cannot_be_added_to_a_new_channel() throws Exception {
        addMember(ownerId, userId);

        List<HttpResponse<String>> responses = runWhileBlocking("security_refresh_token",
                () -> removeMember(ownerId, userId),
                () -> createChannelWith(userId));

        assertThat(responses.get(0).statusCode()).isEqualTo(204);
        assertError(responses.get(1), 403, "MSG403010");
    }

    @Test
    void removal_clears_permission_cache_and_revokes_refresh_tokens() throws Exception {
        addMember(ownerId, userId);
        permissionStore.findPermissionValues(tenantId, userId);
        String cacheKey = "rbac:permissions:%s:%s".formatted(tenantId, userId);
        assertThat(redisTemplate.hasKey(cacheKey)).isTrue();
        UUID refreshTokenId = insertRefreshToken();

        assertThat(removeMember(ownerId, userId).statusCode()).isEqualTo(204);

        assertThat(redisTemplate.hasKey(cacheKey)).isFalse();
        assertThat(jdbc().sql("SELECT revoked_at IS NOT NULL FROM security_refresh_token WHERE id = ?")
                .param(refreshTokenId).query(Boolean.class).single()).isTrue();
    }

    /**
     * {@code table}에 쓰지 못하게 막아 첫 요청을 transaction 중간에 세운 뒤 둘째 요청을 보낸다.
     * 둘째 요청이 끝나거나 첫 요청을 기다리기 시작하면 막은 것을 푼다.
     */
    private List<HttpResponse<String>> runWhileBlocking(
            String table,
            Callable<HttpResponse<String>> first,
            Callable<HttpResponse<String>> second
    ) throws Exception {
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
             Connection blocker = dataSource.getConnection()) {
            blocker.setAutoCommit(false);
            try (Statement statement = blocker.createStatement()) {
                statement.execute("LOCK TABLE " + table + " IN SHARE MODE");
                Future<HttpResponse<String>> firstResponse = executor.submit(first);
                awaitUntil(() -> lockWaitCount() == 1);
                Future<HttpResponse<String>> secondResponse = executor.submit(second);
                awaitUntil(() -> secondResponse.isDone() || lockWaitCount() == 2);
                blocker.rollback();
                return List.of(firstResponse.get(10, TimeUnit.SECONDS), secondResponse.get(10, TimeUnit.SECONDS));
            } finally {
                blocker.rollback();
                blocker.setAutoCommit(true);
            }
        }
    }

    private int lockWaitCount() {
        return jdbc().sql("""
                SELECT count(*) FROM pg_stat_activity
                 WHERE datname = current_database() AND wait_event_type = 'Lock'
                """).query(Integer.class).single();
    }

    private static void awaitUntil(BooleanSupplier condition) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (!condition.getAsBoolean()) {
            assertThat(System.nanoTime()).as("condition met in time").isLessThan(deadline);
            Thread.sleep(20);
        }
    }

    private HttpResponse<String> createChannelWith(UUID participantId) throws Exception {
        return post(ownerId, "/chat-rooms/channels", """
                {"workspaceId":"%s","channelName":"secret","isPrivate":true,"participantIds":["%s"]}
                """.formatted(workspaceId, participantId));
    }

    private UUID insertRefreshToken() {
        UUID id = UUID.randomUUID();
        jdbc().sql("""
                INSERT INTO security_refresh_token
                    (id, token_hash, tenant_id, user_id, subject, authority_claims, issued_at, expires_at)
                VALUES (?, ?, ?, ?, 'subject', '{}', now() - interval '1 minute', now() + interval '1 day')
                """).params(id, id.toString(), tenantId, userId).update();
        return id;
    }

    private String createChannel(String name, boolean isPrivate, UUID... participantIds) throws Exception {
        String participants = participantIds.length == 0 ? "" : "\"" + participantIds[0] + "\"";
        HttpResponse<String> created = post(ownerId, "/chat-rooms/channels", """
                {"workspaceId":"%s","channelName":"%s","isPrivate":%s,"participantIds":[%s]}
                """.formatted(workspaceId, name, isPrivate, participants));
        assertThat(created.statusCode()).as(created.body()).isBetween(200, 201);
        return field(created, "chatRoomId");
    }

    private HttpResponse<String> sendMessage(UUID senderId, String channelId) throws Exception {
        return post(senderId, "/chat-rooms/" + channelId + "/messages",
                "{\"clientMessageId\":\"%s\",\"content\":\"hello\"}".formatted(UUID.randomUUID()));
    }

    private HttpResponse<String> addMember(UUID requesterId, UUID newMemberId) throws Exception {
        return post(requesterId, membersPath(), "{\"userId\":\"%s\"}".formatted(newMemberId));
    }

    private HttpResponse<String> removeMember(UUID requesterId, UUID memberId) throws Exception {
        return send(token(requesterId, tenantId), "DELETE", membersPath() + "/" + memberId, null);
    }

    private String membersPath() {
        return "/workspaces/" + workspaceId + "/members";
    }

    private UUID newTenant() {
        return createTenant.handle(new CreateTenantCommand("Tenant")).tenantId();
    }

    private UUID newUser(UUID userTenantId) {
        UUID id = UUID.randomUUID();
        createUser.handle(new CreateUserCommand(id, userTenantId, "User", null));
        return id;
    }

    private void setRole(UUID memberId, String role) {
        jdbc().sql("UPDATE workspace_member SET role = ? WHERE workspace_id = ? AND user_id = ?")
                .params(role, UUID.fromString(workspaceId), memberId).update();
    }

    private boolean isActiveMember(UUID memberId) {
        return jdbc().sql("""
                SELECT count(*) FROM workspace_member
                 WHERE workspace_id = ? AND user_id = ? AND status = 'ACTIVE'
                """).params(UUID.fromString(workspaceId), memberId).query(Integer.class).single() == 1;
    }

    private JdbcClient jdbc() {
        return JdbcClient.create(dataSource);
    }

    private HttpResponse<String> get(UUID requesterId, String path) throws Exception {
        return send(token(requesterId, tenantId), "GET", path, null);
    }

    private HttpResponse<String> put(UUID requesterId, String path) throws Exception {
        return send(token(requesterId, tenantId), "PUT", path, null);
    }

    private HttpResponse<String> post(UUID requesterId, String path, String body) throws Exception {
        return send(token(requesterId, tenantId), "POST", path, body);
    }

    private HttpResponse<String> send(String token, String method, String path, String body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1" + path))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "application/json")
                .method(method, body == null
                        ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(body))
                .build();
        return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private String token(UUID tokenUserId, UUID tokenTenantId, String... roles) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(
                "http://localhost:" + port + "/dev/token?userId=" + tokenUserId + "&tenantId=" + tokenTenantId
                        + "&role=" + String.join("&role=", roles))).build();
        return field(httpClient.send(request, HttpResponse.BodyHandlers.ofString()), "accessToken");
    }

    private static void assertError(HttpResponse<String> response, int status, String code) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        assertThat(field(response, "code")).isEqualTo(code);
    }

    private static String field(HttpResponse<String> response, String name) {
        Matcher matcher = Pattern.compile("\"" + name + "\"\\s*:\\s*\"([^\"]+)\"").matcher(response.body());
        assertThat(matcher.find()).as("%s in %s", name, response.body()).isTrue();
        return matcher.group(1);
    }

    @SafeVarargs
    private static List<Integer> runTogether(Callable<Integer>... calls) throws Exception {
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            return executor.invokeAll(List.of(calls)).stream().map(Future::resultNow).toList();
        }
    }
}
