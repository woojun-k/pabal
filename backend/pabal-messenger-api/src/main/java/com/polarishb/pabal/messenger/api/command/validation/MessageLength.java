package com.polarishb.pabal.messenger.api.command.validation;

import com.polarishb.pabal.messenger.domain.model.vo.MessageContent;
import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** 메시지 본문의 길이를 제한한다. 본문에 넣은 이미지의 표기는 글자 수에 넣지 않는다. */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = MessageLength.Validator.class)
public @interface MessageLength {

    String message() default "메시지 내용이 너무 깁니다";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validator implements ConstraintValidator<MessageLength, String> {

        @Override
        public boolean isValid(String content, ConstraintValidatorContext context) {
            return content == null || MessageContent.isWithinLimit(content);
        }
    }
}
