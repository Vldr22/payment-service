package org.resume.paymentservice.utils;

import lombok.experimental.UtilityClass;

import java.math.BigDecimal;

/**
 * Преобразует суммы для валют с двумя знаками после запятой.
 */
@UtilityClass
public class MoneyUtils {

    private static final int MINOR_UNIT_SCALE = 2;

    /**
     * Переводит сумму в минорные единицы валюты.
     *
     * @throws ArithmeticException если результат невозможно представить целым числом типа {@code long}
     */
    public static long toMinorUnits(BigDecimal amount) {
        return amount.movePointRight(MINOR_UNIT_SCALE).longValueExact();
    }

    /**
     * Переводит минорные единицы валюты в сумму.
     */
    public static BigDecimal toMajorUnits(long minorUnits) {
        return BigDecimal.valueOf(minorUnits).movePointLeft(MINOR_UNIT_SCALE);
    }

}
