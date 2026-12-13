package com.polarishb.pabal.user.domain.model.vo;

import com.polarishb.pabal.common.exception.InvalidInputException;

import java.net.URI;
import java.net.URISyntaxException;

public record ProfileImageUrl(String value) {

    private static final int MAX_LENGTH = 2048;

    public ProfileImageUrl {
        if (value == null || value.length() > MAX_LENGTH || !isHttpUrl(value)) {
            throw new InvalidInputException(
                    String.format("프로필 이미지 주소는 %d자 이하의 http 또는 https URL이어야 합니다", MAX_LENGTH)
            );
        }
    }

    public static ProfileImageUrl ofNullable(String value) {
        return value == null || value.isBlank() ? null : new ProfileImageUrl(value.trim());
    }

    private static boolean isHttpUrl(String value) {
        try {
            URI uri = new URI(value);
            return uri.getHost() != null
                    && ("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()));
        } catch (URISyntaxException e) {
            return false;
        }
    }
}
