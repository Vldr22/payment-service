package org.resume.paymentservice.contants;

import lombok.experimental.UtilityClass;

@UtilityClass
public class RefundConstants {

    public static final String IDEMPOTENCY_KEY_FORMAT = "refund_%d";
}
