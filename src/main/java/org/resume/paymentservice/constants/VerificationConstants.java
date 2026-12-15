package org.resume.paymentservice.constants;

import lombok.experimental.UtilityClass;

/**
 * Задаёт префиксы ключей Redis и шаблон сообщения для кодов подтверждения.
 */
@UtilityClass
public class VerificationConstants {
    public static final String CODE_PREFIX = "verification:";
    public static final String ATTEMPTS_PREFIX = "verification:attempts:";
    public static final String CODE_MESSAGE_FORMAT = "Код подтверждения: %s";
}
