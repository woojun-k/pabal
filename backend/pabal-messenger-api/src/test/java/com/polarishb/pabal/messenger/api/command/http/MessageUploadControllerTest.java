package com.polarishb.pabal.messenger.api.command.http;

import com.polarishb.pabal.messenger.api.command.mapper.MessageCommandMapper;
import com.polarishb.pabal.messenger.application.command.handler.UploadMessageFileCommandHandler;
import com.polarishb.pabal.messenger.application.command.handler.UploadMessageImageCommandHandler;
import com.polarishb.pabal.messenger.application.command.input.UploadMessageFileCommand;
import com.polarishb.pabal.messenger.application.command.input.UploadMessageImageCommand;
import com.polarishb.pabal.messenger.domain.model.type.ImageType;
import com.polarishb.pabal.messenger.domain.model.vo.MessageFile;
import com.polarishb.pabal.security.authentication.PabalPrincipal;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class MessageUploadControllerTest {

    private final UploadMessageImageCommandHandler uploadImage = mock(UploadMessageImageCommandHandler.class);
    private final UploadMessageFileCommandHandler uploadFile = mock(UploadMessageFileCommandHandler.class);
    private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(
            new MessageUploadController(new MessageCommandMapper(), uploadImage, uploadFile)
    ).build();

    private final UUID tenantId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();

    @Test
    void uploadImage_decodes_base64() throws Exception {
        UUID imageId = UUID.randomUUID();
        when(uploadImage.handle(any(UploadMessageImageCommand.class))).thenReturn(imageId);

        mockMvc.perform(post("/api/v1/message-images")
                        .principal(authentication())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"data\": \"iVBORw0KGgo=\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imageId").value(imageId.toString()));

        ArgumentCaptor<UploadMessageImageCommand> command = ArgumentCaptor.forClass(UploadMessageImageCommand.class);
        verify(uploadImage).handle(command.capture());
        assertThat(command.getValue().tenantId()).isEqualTo(tenantId);
        assertThat(command.getValue().uploaderId()).isEqualTo(userId);
        assertThat(command.getValue().image().type()).isEqualTo(ImageType.PNG);
    }

    @Test
    void uploadImage_rejects_text_that_is_not_base64() {
        assertThatThrownBy(() -> mockMvc.perform(post("/api/v1/message-images")
                .principal(authentication())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"data\": \"data:image/png;base64,iVBORw0KGgo=\"}")))
                .hasMessageContaining("base64");

        verifyNoInteractions(uploadImage);
    }

    @Test
    void uploadFile_returns_the_stored_name_and_size() throws Exception {
        UUID fileId = UUID.randomUUID();
        when(uploadFile.handle(any(UploadMessageFileCommand.class))).thenReturn(fileId);

        mockMvc.perform(multipart("/api/v1/message-files")
                        .file(new MockMultipartFile("file", "보고서.pdf", "application/pdf", new byte[]{1, 2, 3}))
                        .principal(authentication()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fileId").value(fileId.toString()))
                .andExpect(jsonPath("$.name").value("보고서.pdf"))
                .andExpect(jsonPath("$.size").value(3));

        ArgumentCaptor<UploadMessageFileCommand> command = ArgumentCaptor.forClass(UploadMessageFileCommand.class);
        verify(uploadFile).handle(command.capture());
        assertThat(command.getValue().file()).isEqualTo(new MessageFile("보고서.pdf", "application/pdf", 3));
    }

    private Authentication authentication() {
        return new UsernamePasswordAuthenticationToken(new PabalPrincipal(userId, tenantId, "subject"), "n/a");
    }
}
