package org.resume.paymentservice.utils;

import lombok.experimental.UtilityClass;

/**
 * Нормализует и маскирует российские номера телефонов.
 */
@UtilityClass
public class PhoneUtils {

    private static final String RUSSIAN_COUNTRY_CODE = "7";
    private static final String OLD_RUSSIAN_PREFIX = "8";
    private static final int VISIBLE_PHONE_DIGITS = 4;
    private static final String PHONE_MASK = "***";

    /**
     * Убирает оформление номера и приводит его к виду с префиксом {@code 7}.
     */
    public static String normalize(String phone) {
        String digitsOnly = phone.trim().replaceAll("\\D", "");

        if (digitsOnly.startsWith(OLD_RUSSIAN_PREFIX)) {
            digitsOnly = RUSSIAN_COUNTRY_CODE + digitsOnly.substring(1);
        }

        if (!digitsOnly.startsWith(RUSSIAN_COUNTRY_CODE)) {
            digitsOnly = RUSSIAN_COUNTRY_CODE + digitsOnly;
        }

        return digitsOnly;
    }

    /**
     * Оставляет последние четыре цифры нормализованного номера.
     * Для короткого или отсутствующего номера возвращает только маску.
     */
    public static String mask(String phone) {
        if (phone == null || phone.length() <= VISIBLE_PHONE_DIGITS) {
            return PHONE_MASK;
        }
        return PHONE_MASK + phone.substring(phone.length() - VISIBLE_PHONE_DIGITS);
    }
}
