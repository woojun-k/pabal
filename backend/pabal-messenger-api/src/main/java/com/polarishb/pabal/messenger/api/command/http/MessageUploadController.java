package com.polarishb.pabal.messenger.api.command.http;

import com.polarishb.pabal.messenger.api.command.http.request.UploadMessageImageRequest;
import com.polarishb.pabal.messenger.api.command.http.response.UploadMessageFileResponse;
import com.polarishb.pabal.messenger.api.command.http.response.UploadMessageImageResponse;
import com.polarishb.pabal.messenger.api.command.mapper.MessageCommandMapper;
import com.polarishb.pabal.messenger.application.command.handler.UploadMessageFileCommandHandler;
import com.polarishb.pabal.messenger.application.command.handler.UploadMessageImageCommandHandler;
import com.polarishb.pabal.messenger.domain.model.vo.MessageFile;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.UUID;

/** 메시지를 보내기 전에 본문 이미지와 첨부파일을 하나씩 올린다. */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class MessageUploadController {

    private final MessageCommandMapper messageCommandMapper;
    private final UploadMessageImageCommandHandler uploadMessageImageCommandHandler;
    private final UploadMessageFileCommandHandler uploadMessageFileCommandHandler;

    @PostMapping("/message-images")
    public UploadMessageImageResponse uploadImage(
            @Valid @RequestBody UploadMessageImageRequest request,
            Authentication authentication
    ) {
        return new UploadMessageImageResponse(uploadMessageImageCommandHandler.handle(
                messageCommandMapper.toUploadMessageImageCommand(request, authentication)
        ));
    }

    @PostMapping(path = "/message-files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public UploadMessageFileResponse uploadFile(
            @RequestParam("file") MultipartFile upload,
            Authentication authentication
    ) throws IOException {
        MessageFile file = MessageFile.of(upload.getOriginalFilename(), upload.getContentType(), upload.getSize());
        try (InputStream data = upload.getInputStream()) {
            UUID fileId = uploadMessageFileCommandHandler.handle(
                    messageCommandMapper.toUploadMessageFileCommand(file, data, authentication)
            );
            return new UploadMessageFileResponse(fileId, file.name(), file.contentType(), file.size());
        }
    }
}
