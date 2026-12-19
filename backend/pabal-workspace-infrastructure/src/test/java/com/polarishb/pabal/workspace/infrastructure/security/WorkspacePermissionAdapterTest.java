package com.polarishb.pabal.workspace.infrastructure.security;

import com.polarishb.pabal.authorization.AuthorityNormalizer;
import com.polarishb.pabal.authorization.PermissionAuthorityMatcher;
import com.polarishb.pabal.authorization.RbacPermissionStore;
import com.polarishb.pabal.security.authentication.PabalPrincipal;
import com.polarishb.pabal.security.context.CurrentAuthentication;
import com.polarishb.pabal.workspace.application.authorization.WorkspacePermission;
import com.polarishb.pabal.workspace.application.port.out.persistence.WorkspaceMemberRepository;
import com.polarishb.pabal.workspace.domain.model.type.WorkspaceRole;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static com.polarishb.pabal.workspace.application.authorization.WorkspacePermission.WORKSPACE_MEMBER_ADMIN_REMOVE;
import static com.polarishb.pabal.workspace.application.authorization.WorkspacePermission.WORKSPACE_MEMBER_INVITE;
import static com.polarishb.pabal.workspace.application.authorization.WorkspacePermission.WORKSPACE_MEMBER_REMOVE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class WorkspacePermissionAdapterTest {

    private static final UUID TENANT_ID = UUID.randomUUID();
    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID WORKSPACE_ID = UUID.randomUUID();

    private final WorkspaceMemberRepository memberRepository = mock(WorkspaceMemberRepository.class);
    private final RbacPermissionStore permissionStore = mock(RbacPermissionStore.class);

    @ParameterizedTest
    @CsvSource({
            "OWNER, true, true, true",
            "ADMIN, true, true, false",
            "MEMBER, false, false, false"
    })
    void membership_role_decides_permissions(
            WorkspaceRole role, boolean invite, boolean remove, boolean removeAdmin
    ) {
        when(memberRepository.findActiveRole(TENANT_ID, WORKSPACE_ID, USER_ID)).thenReturn(Optional.of(role));

        assertPermissions(Set.of(), WORKSPACE_ID, invite, remove, removeAdmin);
        assertPermissions(Set.of(), UUID.randomUUID(), false, false, false);
    }

    @Test
    void jwt_roles_decide_permissions_within_their_scope() {
        assertPermissions(Set.of("ROLE_TENANT_ADMIN"), WORKSPACE_ID, true, true, true);
        assertPermissions(Set.of(role("tenant", TENANT_ID, "owner")), WORKSPACE_ID, true, true, true);
        assertPermissions(Set.of(role("tenant", UUID.randomUUID(), "owner")), WORKSPACE_ID, false, false, false);
        assertPermissions(Set.of("ROLE_WORKSPACE_OWNER"), WORKSPACE_ID, true, true, true);
        assertPermissions(Set.of("ROLE_WORKSPACE_ADMIN"), WORKSPACE_ID, true, true, false);
        assertPermissions(Set.of(role("workspace", WORKSPACE_ID, "admin")), WORKSPACE_ID, true, true, false);
        assertPermissions(Set.of(role("workspace", UUID.randomUUID(), "owner")), WORKSPACE_ID, false, false, false);
    }

    @Test
    void direct_and_stored_permissions_are_honored() {
        assertPermissions(
                Set.of("workspace:%s:workspace:member:invite".formatted(WORKSPACE_ID)), WORKSPACE_ID, true, false, false);

        when(permissionStore.findPermissionValues(TENANT_ID, USER_ID)).thenReturn(Set.of("workspace:member:remove"));
        assertPermissions(Set.of(), WORKSPACE_ID, false, true, false);
    }

    @Test
    void requester_must_match_the_authenticated_principal() {
        WorkspacePermissionAdapter adapter = adapter(Set.of("ROLE_TENANT_ADMIN"));

        assertThat(adapter.hasPermission(UUID.randomUUID(), USER_ID, WORKSPACE_ID, WORKSPACE_MEMBER_INVITE)).isFalse();
        assertThat(adapter.hasPermission(TENANT_ID, UUID.randomUUID(), WORKSPACE_ID, WORKSPACE_MEMBER_INVITE)).isFalse();
    }

    private void assertPermissions(
            Set<String> authorities, UUID workspaceId, boolean invite, boolean remove, boolean removeAdmin
    ) {
        assertPermission(authorities, workspaceId, WORKSPACE_MEMBER_INVITE, invite);
        assertPermission(authorities, workspaceId, WORKSPACE_MEMBER_REMOVE, remove);
        assertPermission(authorities, workspaceId, WORKSPACE_MEMBER_ADMIN_REMOVE, removeAdmin);
    }

    private void assertPermission(
            Set<String> authorities, UUID workspaceId, WorkspacePermission permission, boolean expected
    ) {
        assertThat(adapter(authorities).hasPermission(TENANT_ID, USER_ID, workspaceId, permission))
                .as("%s with %s", permission, authorities)
                .isEqualTo(expected);
    }

    private WorkspacePermissionAdapter adapter(Set<String> authorities) {
        CurrentAuthentication authentication = new CurrentAuthentication(
                new PabalPrincipal(USER_ID, TENANT_ID, "subject"),
                authorities
        );
        return new WorkspacePermissionAdapter(
                () -> Optional.of(authentication),
                memberRepository,
                new PermissionAuthorityMatcher(),
                permissionStore
        );
    }

    private static String role(String scope, UUID id, String role) {
        return AuthorityNormalizer.role("%s:%s:%s".formatted(scope, id, role));
    }
}
