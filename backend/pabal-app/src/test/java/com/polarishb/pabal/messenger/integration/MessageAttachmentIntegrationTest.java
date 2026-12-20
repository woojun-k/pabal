package com.polarishb.pabal.messenger.integration;

import com.polarishb.pabal.common.exception.InvalidInputException;
import com.polarishb.pabal.messenger.application.command.handler.DeleteMessageCommandHandler;
import com.polarishb.pabal.messenger.application.command.handler.DeleteUnsentUploadsCommandHandler;
import com.polarishb.pabal.messenger.application.command.handler.EditMessageCommandHandler;
import com.polarishb.pabal.messenger.application.command.handler.SendMessageCommandHandler;
import com.polarishb.pabal.messenger.application.command.handler.UploadMessageFileCommandHandler;
import com.polarishb.pabal.messenger.application.command.handler.UploadMessageImageCommandHandler;
import com.polarishb.pabal.messenger.application.command.input.DeleteMessageCommand;
import com.polarishb.pabal.messenger.application.command.input.DeleteUnsentUploadsCommand;
import com.polarishb.pabal.messenger.application.command.input.EditMessageCommand;
import com.polarishb.pabal.messenger.application.command.input.GetOrCreateDirectRoomCommand;
import com.polarishb.pabal.messenger.application.command.input.SendMessageCommand;
import com.polarishb.pabal.messenger.application.command.input.UploadMessageFileCommand;
import com.polarishb.pabal.messenger.application.command.input.UploadMessageImageCommand;
import com.polarishb.pabal.messenger.application.facade.DirectMessageFacade;
import com.polarishb.pabal.messenger.application.query.handler.ListRoomsHandler;
import com.polarishb.pabal.messenger.application.query.handler.ReadMessageFileHandler;
import com.polarishb.pabal.messenger.application.query.handler.ReadMessageHandler;
import com.polarishb.pabal.messenger.application.query.handler.ReadMessageImageHandler;
import com.polarishb.pabal.messenger.application.query.handler.SearchMessagesHandler;
import com.polarishb.pabal.messenger.application.query.input.ListRoomsQuery;
import com.polarishb.pabal.messenger.application.query.input.ReadMessageFileQuery;
import com.polarishb.pabal.messenger.application.query.input.ReadMessageImageQuery;
import com.polarishb.pabal.messenger.application.query.input.ReadMessageQuery;
import com.polarishb.pabal.messenger.application.query.input.SearchMessagesQuery;
import com.polarishb.pabal.messenger.application.query.output.FoundMessageDto;
import com.polarishb.pabal.messenger.application.query.output.MessageDto;
import com.polarishb.pabal.messenger.application.query.output.MessageFileDto;
import com.polarishb.pabal.messenger.domain.exception.MessageFileNotFoundException;
import com.polarishb.pabal.messenger.domain.exception.MessageImageNotFoundException;
import com.polarishb.pabal.messenger.domain.model.vo.MessageFile;
import com.polarishb.pabal.messenger.domain.model.vo.MessageImage;
import com.polarishb.pabal.messenger.domain.model.vo.SearchKeyword;
import com.polarishb.pabal.messenger.domain.model.vo.ImageToken;
import com.polarishb.pabal.support.PabalSpringBootIntegrationTest;
import com.polarishb.pabal.tenant.application.command.handler.CreateTenantCommandHandler;
import com.polarishb.pabal.tenant.application.command.input.CreateTenantCommand;
import com.polarishb.pabal.user.application.command.handler.CreateUserCommandHandler;
import com.polarishb.pabal.user.application.command.input.CreateUserCommand;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.io.ByteArrayInputStream;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@PabalSpringBootIntegrationTest
class MessageAttachmentIntegrationTest {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 1, 2, 3};

    @Autowired
    private UploadMessageImageCommandHandler uploadImage;
    @Autowired
    private UploadMessageFileCommandHandler uploadFile;
    @Autowired
    private DeleteUnsentUploadsCommandHandler deleteUnsentUploads;
    @Autowired
    private DirectMessageFacade directMessages;
    @Autowired
    private SendMessageCommandHandler sendMessage;
    @Autowired
    private EditMessageCommandHandler editMessage;
    @Autowired
    private DeleteMessageCommandHandler deleteMessage;
    @Autowired
    private ReadMessageHandler readMessage;
    @Autowired
    private ReadMessageImageHandler readImage;
    @Autowired
    private ReadMessageFileHandler readFile;
    @Autowired
    private ListRoomsHandler listRooms;
    @Autowired
    private SearchMessagesHandler searchMessages;
    @Autowired
    private CreateTenantCommandHandler createTenant;
    @Autowired
    private CreateUserCommandHandler createUser;
    @Autowired
    private JdbcTemplate jdbc;

    private UUID tenantId;
    private UUID aliceId;
    private UUID bobId;
    private UUID roomId;

    @BeforeEach
    void setUp() {
        tenantId = createTenant.handle(new CreateTenantCommand("Tenant")).tenantId();
        aliceId = newUser();
        bobId = newUser();
        roomId = directMessages.send(
                new GetOrCreateDirectRoomCommand(tenantId, aliceId, bobId), UUID.randomUUID(), "안녕", List.of()
        ).chatRoomId();
    }

    @Test
    void images_can_be_placed_anywhere_in_the_text_without_a_count_limit() {
        List<UUID> imageIds = IntStream.range(0, 30).mapToObj(index -> newImage(aliceId)).toList();
        StringBuilder content = new StringBuilder("시작");
        imageIds.forEach(imageId -> content.append(token(imageId)).append(" 다음 "));

        UUID messageId = send(content.toString());

        assertThat(read(messageId).content()).isEqualTo(content.toString());
        assertThat(imageIds).allSatisfy(imageId -> assertThat(readImage(bobId, imageId)).isEqualTo(PNG));
    }

    @Test
    void previews_and_search_show_a_label_instead_of_the_token() {
        send("여기" + token(newImage(aliceId)) + "저기");

        assertThat(listRooms.handle(new ListRoomsQuery(tenantId, bobId)).getFirst().lastMessagePreview())
                .isEqualTo("여기[사진]저기");
        assertThat(search("저기")).containsExactly("여기[사진]저기");
        assertThat(search("image")).isEmpty();
    }

    @Test
    void a_message_can_only_use_unused_images_and_files_its_sender_uploaded() {
        UUID bobsImage = newImage(bobId);
        UUID usedImage = newImage(aliceId);
        send(token(usedImage));
        UUID bobsFile = newFile(bobId, "a.txt");
        UUID usedFile = newFile(aliceId, "b.txt");
        send("", usedFile);

        assertThatThrownBy(() -> send(token(bobsImage))).isInstanceOf(InvalidInputException.class);
        assertThatThrownBy(() -> send(token(usedImage))).isInstanceOf(InvalidInputException.class);
        assertThatThrownBy(() -> send(token(UUID.randomUUID()))).isInstanceOf(InvalidInputException.class);
        assertThatThrownBy(() -> send("", bobsFile)).isInstanceOf(InvalidInputException.class);
        assertThatThrownBy(() -> send("", usedFile)).isInstanceOf(InvalidInputException.class);
    }

    @Test
    void editing_keeps_adds_and_removes_images() {
        UUID kept = newImage(aliceId);
        UUID removed = newImage(aliceId);
        UUID messageId = send(token(kept) + token(removed));
        UUID added = newImage(aliceId);

        editMessage.handle(new EditMessageCommand(
                tenantId, roomId, messageId, aliceId, token(added) + "바꿈" + token(kept)
        ));

        assertThat(readImage(bobId, kept)).isEqualTo(PNG);
        assertThat(readImage(bobId, added)).isEqualTo(PNG);
        assertThatThrownBy(() -> readImage(bobId, removed)).isInstanceOf(MessageImageNotFoundException.class);
    }

    @Test
    void files_keep_their_order_name_and_contents() {
        UUID second = newFile(aliceId, "둘째.txt");
        UUID first = newFile(aliceId, "첫째.txt");

        UUID messageId = send("", first, second);

        assertThat(read(messageId).files()).extracting(MessageFileDto::name).containsExactly("첫째.txt", "둘째.txt");
        assertThat(readFile.handle(new ReadMessageFileQuery(tenantId, roomId, first, bobId)).data())
                .isEqualTo("첫째.txt".getBytes());
    }

    @Test
    void only_members_of_the_room_can_read_images_and_files() {
        UUID imageId = newImage(aliceId);
        UUID fileId = newFile(aliceId, "a.txt");
        UUID unsentImageId = newImage(aliceId);
        send(token(imageId), fileId);
        UUID carolId = newUser();
        UUID otherRoomId = directMessages.send(
                new GetOrCreateDirectRoomCommand(tenantId, carolId, bobId), UUID.randomUUID(), "안녕", List.of()
        ).chatRoomId();

        assertThatThrownBy(() -> readImage(carolId, imageId)).isInstanceOf(RuntimeException.class);
        assertThatThrownBy(() -> readImage.handle(new ReadMessageImageQuery(tenantId, otherRoomId, imageId, carolId)))
                .isInstanceOf(MessageImageNotFoundException.class);
        assertThatThrownBy(() -> readFile.handle(new ReadMessageFileQuery(tenantId, otherRoomId, fileId, carolId)))
                .isInstanceOf(MessageFileNotFoundException.class);
        assertThatThrownBy(() -> readImage(bobId, unsentImageId)).isInstanceOf(MessageImageNotFoundException.class);
    }

    @Test
    void deleting_a_message_deletes_its_images_and_files() {
        UUID messageId = send(token(newImage(aliceId)), newFile(aliceId, "a.txt"));

        deleteMessage.handle(new DeleteMessageCommand(tenantId, roomId, messageId, aliceId));

        assertThat(read(messageId).files()).isEmpty();
        assertThat(count("message_image")).isZero();
        assertThat(count("message_file")).isZero();
    }

    @Test
    void sending_the_same_message_again_returns_the_first_one() {
        SendMessageCommand command = new SendMessageCommand(
                tenantId, aliceId, roomId, UUID.randomUUID(), token(newImage(aliceId)), List.of(newFile(aliceId, "a.txt"))
        );

        UUID messageId = sendMessage.handle(command).messageId();

        assertThat(sendMessage.handle(command).messageId()).isEqualTo(messageId);
    }

    @Test
    void only_old_uploads_that_were_never_sent_are_cleaned_up() {
        UUID sentImage = newImage(aliceId);
        send(token(sentImage), newFile(aliceId, "sent.txt"));
        newImage(aliceId);
        newFile(aliceId, "old.txt");
        jdbc.update("update message_image set created_at = created_at - interval '2 days' where tenant_id = ?", tenantId);
        jdbc.update("update message_file set created_at = created_at - interval '2 days' where tenant_id = ?", tenantId);
        newImage(aliceId);

        deleteUnsentUploads.handle(new DeleteUnsentUploadsCommand(Duration.ofDays(1)));

        assertThat(readImage(bobId, sentImage)).isEqualTo(PNG);
        assertThat(count("message_image")).isEqualTo(2);
        assertThat(count("message_file")).isEqualTo(1);
    }

    private UUID newImage(UUID uploaderId) {
        return uploadImage.handle(new UploadMessageImageCommand(tenantId, uploaderId, MessageImage.of(PNG)));
    }

    /** 이름을 그대로 내용으로 쓴다. */
    private UUID newFile(UUID uploaderId, String name) {
        byte[] data = name.getBytes();
        return uploadFile.handle(new UploadMessageFileCommand(
                tenantId, uploaderId, MessageFile.of(name, "text/plain", data.length), new ByteArrayInputStream(data)
        ));
    }

    private static String token(UUID imageId) {
        return ImageToken.of(imageId, 640, 480);
    }

    private UUID send(String content, UUID... fileIds) {
        return sendMessage.handle(new SendMessageCommand(
                tenantId, aliceId, roomId, UUID.randomUUID(), content, List.of(fileIds)
        )).messageId();
    }

    private MessageDto read(UUID messageId) {
        return readMessage.handle(new ReadMessageQuery(tenantId, roomId, messageId, aliceId));
    }

    private byte[] readImage(UUID userId, UUID imageId) {
        return readImage.handle(new ReadMessageImageQuery(tenantId, roomId, imageId, userId)).data();
    }

    private List<String> search(String keyword) {
        return searchMessages.handle(new SearchMessagesQuery(
                tenantId, bobId, roomId, new SearchKeyword(keyword), null, 20
        )).messages().stream().map(FoundMessageDto::preview).toList();
    }

    private Integer count(String table) {
        return jdbc.queryForObject("select count(*) from " + table + " where tenant_id = ?", Integer.class, tenantId);
    }

    private UUID newUser() {
        UUID userId = UUID.randomUUID();
        createUser.handle(new CreateUserCommand(userId, tenantId, "User", null));
        return userId;
    }
}
