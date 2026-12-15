package org.resume.paymentservice.contants;

import lombok.experimental.UtilityClass;

/**
 * Задаёт формат ключа идемпотентности Stripe для возвратов.
 */
@UtilityClass
public class RefundConstants {

    public static final String IDEMPOTENCY_KEY_FORMAT = "refund_%d";
}
