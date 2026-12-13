package com.polarishb.pabal.messenger.domain.policy;

import java.util.Collection;
import java.util.List;

public final class RoomNameFormatter {

    private static final int MAX_DISPLAYED_MEMBERS = 3;

    private RoomNameFormatter() {
    }

    public static String formatMemberNames(Collection<String> memberNames) {
        List<String> sortedNames = memberNames.stream().sorted().toList();
        if (sortedNames.size() <= MAX_DISPLAYED_MEMBERS) {
            return String.join(", ", sortedNames);
        }

        String displayed = String.join(", ", sortedNames.subList(0, MAX_DISPLAYED_MEMBERS));
        int remaining = sortedNames.size() - MAX_DISPLAYED_MEMBERS;
        return displayed + " 외 " + remaining + "명";
    }
}
