package ai.caramel.support.chat;

import ai.caramel.support.config.ChatProperties;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

/** Spring-managed validator, so the limit comes from configuration rather than a constant. */
public class MessageLengthValidator implements ConstraintValidator<MessageLength, String> {

    private final ChatProperties properties;

    public MessageLengthValidator(ChatProperties properties) {
        this.properties = properties;
    }

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        return value == null || value.length() <= properties.chat().maxMessageLength();
    }
}
