package com.polarishb.pabal.messenger.domain.model.vo;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * 메시지 본문에서 이미지가 들어갈 자리를 나타내는 {@code <image:imageId:가로x세로>} 표기.
 * 크기는 이미지를 받기 전에 화면에 자리를 잡는 데만 쓴다.
 */
public final class ImageToken {

    /** SQL에서도 같은 표기를 찾도록 PostgreSQL 정규식과 함께 쓸 수 있는 문법만 쓴다. */
    public static final String REGEX =
            "<image:([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}):[1-9][0-9]{0,4}x[1-9][0-9]{0,4}>";

    /** 이미지를 그릴 수 없는 목록 미리보기와 검색 결과에서 이미지를 대신하는 말. */
    public static final String LABEL = "[사진]";

    private static final Pattern PATTERN = Pattern.compile(REGEX);

    private ImageToken() {
    }

    public static String of(UUID imageId, int width, int height) {
        return "<image:" + imageId + ":" + width + "x" + height + ">";
    }

    public static Set<UUID> findImageIds(String content) {
        Set<UUID> imageIds = new LinkedHashSet<>();
        PATTERN.matcher(content).results().forEach(match -> imageIds.add(UUID.fromString(match.group(1))));
        return imageIds;
    }

    public static String remove(String content) {
        return PATTERN.matcher(content).replaceAll("");
    }

    /** 글자 위치를 바꾸지 않고 {@code mask}로 가린다. */
    public static String mask(String content, char mask) {
        return PATTERN.matcher(content).replaceAll(match -> String.valueOf(mask).repeat(match.group().length()));
    }

    public static String replaceWithLabel(String content) {
        return PATTERN.matcher(content).replaceAll(LABEL);
    }
}
