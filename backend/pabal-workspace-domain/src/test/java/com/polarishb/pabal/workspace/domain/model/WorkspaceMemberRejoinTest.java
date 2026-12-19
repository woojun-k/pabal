package com.polarishb.pabal.workspace.domain.model;

import com.polarishb.pabal.workspace.domain.exception.WorkspaceMemberAlreadyActiveException;
import com.polarishb.pabal.workspace.domain.model.type.WorkspaceRole;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WorkspaceMemberRejoinTest {

    private static final Instant JOINED_AT = Instant.parse("2026-07-02T01:00:00Z");
    private static final Instant REJOINED_AT = Instant.parse("2026-07-02T03:00:00Z");

    @Test
    void left_admin_rejoins_with_the_given_role_instead_of_the_previous_one() {
        WorkspaceMember left = member(WorkspaceRole.ADMIN).leave(Instant.parse("2026-07-02T02:00:00Z"), false);

        WorkspaceMember rejoined = left.rejoin(WorkspaceRole.MEMBER, REJOINED_AT);

        assertThat(rejoined.isActive()).isTrue();
        assertThat(rejoined.getRole()).isEqualTo(WorkspaceRole.MEMBER);
        assertThat(rejoined.getJoinedAt()).isEqualTo(REJOINED_AT);
        assertThat(rejoined.getLeftAt()).isNull();
        assertThat(rejoined.getCreatedAt()).isEqualTo(JOINED_AT);
        assertThat(left.isActive()).isFalse();
    }

    @Test
    void active_member_cannot_rejoin() {
        assertThatThrownBy(() -> member(WorkspaceRole.MEMBER).rejoin(WorkspaceRole.MEMBER, REJOINED_AT))
                .isInstanceOf(WorkspaceMemberAlreadyActiveException.class);
    }

    private static WorkspaceMember member(WorkspaceRole role) {
        return WorkspaceMember.join(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), role, JOINED_AT);
    }
}
