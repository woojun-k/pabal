package com.polarishb.pabal.workspace.domain.exception.code;

import com.polarishb.pabal.common.exception.code.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum WorkspaceErrorCode implements ErrorCode {

    WORKSPACE_PERMISSION_DENIED("WSP403001", "workspace 멤버를 관리할 권한이 없습니다", 403),
    WORKSPACE_MEMBER_NOT_FOUND("WSP404002", "workspace 멤버를 찾을 수 없습니다", 404),
    WORKSPACE_MEMBER_ALREADY_ACTIVE("WSP409003", "이미 workspace 멤버입니다", 409),
    WORKSPACE_MEMBER_LEAVE_NOT_ALLOWED("WSP409001", "workspace member가 탈퇴할 수 없습니다", 409),
    WORKSPACE_MEMBER_ROLE_CHANGE_NOT_ALLOWED("WSP409002", "workspace member role을 변경할 수 없습니다", 409),
    WORKSPACE_NOT_FOUND("WSP404001", "workspace를 찾을 수 없습니다", 404);

    private final String code;
    private final String message;
    private final int httpStatus;
}
