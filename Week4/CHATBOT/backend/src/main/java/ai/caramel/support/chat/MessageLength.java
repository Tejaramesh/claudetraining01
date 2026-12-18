package ai.caramel.support.chat;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** The text is at most {@code caramel.chat.max-message-length} characters (configurable). */
@Documented
@Constraint(validatedBy = MessageLengthValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
public @interface MessageLength {

    String message() default "message is too long";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
