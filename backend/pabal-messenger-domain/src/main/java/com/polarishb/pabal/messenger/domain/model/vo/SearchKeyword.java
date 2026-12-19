package com.polarishb.pabal.messenger.domain.model.vo;

import com.polarishb.pabal.common.exception.InvalidInputException;

/** 메시지에서 찾을 글자. 띄어쓰기를 포함해 이어진 글자 그대로 찾는다. */
public record SearchKeyword(String value) {

    private static final int MAX_LENGTH = 100;

    public SearchKeyword {
        if (value == null || value.isBlank()) {
            throw new InvalidInputException("검색어는 필수입니다");
        }
        value = value.strip();
        if (value.length() > MAX_LENGTH) {
            throw new InvalidInputException("검색어는 %d자 이하여야 합니다".formatted(MAX_LENGTH));
        }
        /* PostgreSQL의 text에 넣을 수 없는 글자다 */
        if (value.indexOf('\0') >= 0) {
            throw new InvalidInputException("검색어에 쓸 수 없는 글자가 있습니다");
        }
    }
}
