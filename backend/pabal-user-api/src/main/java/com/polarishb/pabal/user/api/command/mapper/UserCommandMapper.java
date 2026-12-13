package com.polarishb.pabal.user.api.command.mapper;

import com.polarishb.pabal.security.authentication.PabalPrincipal;
import com.polarishb.pabal.user.api.command.http.request.CreateUserRequest;
import com.polarishb.pabal.user.api.command.http.response.CreateUserResponse;
import com.polarishb.pabal.user.application.command.input.CreateUserCommand;
import com.polarishb.pabal.user.application.command.output.CreateUserResult;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

@Component
public class UserCommandMapper {

    public CreateUserCommand toCreateUserCommand(CreateUserRequest request, Authentication authentication) {
        PabalPrincipal principal = PabalPrincipal.require(authentication);
        return new CreateUserCommand(
                principal.userId(),
                principal.tenantId(),
                request.name(),
                request.profileImageUrl()
        );
    }

    public CreateUserResponse toCreateUserResponse(CreateUserResult result) {
        return new CreateUserResponse(
                result.userId(),
                result.tenantId(),
                result.name(),
                result.profileImageUrl(),
                result.status(),
                result.createdAt()
        );
    }
}
