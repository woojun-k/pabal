package com.polarishb.pabal.messenger.api.command.http.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** @param data 이미지 파일을 base64로 바꾼 값. {@code data:} 접두사는 붙이지 않는다 */
public record UploadMessageImageRequest(
    /* 5MB를 base64로 바꾼 길이다 */
    @NotBlank @Size(max = 6_990_508) String data
) {}
