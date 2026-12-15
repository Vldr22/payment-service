package org.resume.paymentservice.payment;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.resume.paymentservice.model.enums.PaymentStatus;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("PaymentStatus - граф допустимых переходов")
class PaymentStatusTest {

    @DisplayName("Разрешает допустимые переходы между статусами платежа")
    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({
            "PENDING, PROCESSING",
            "PENDING, SUCCEEDED",
            "PENDING, FAILED",
            "PENDING, CANCELED",

            "PROCESSING, PENDING",
            "PROCESSING, SUCCEEDED",
            "PROCESSING, FAILED",
            "PROCESSING, CANCELED",

            "FAILED, PENDING",
            "FAILED, PROCESSING",
            "FAILED, SUCCEEDED",
            "FAILED, CANCELED",

            "SUCCEEDED, REFUNDED"
    })
    void isPossibleTransitionTo_shouldReturnTrue_whenTransitionIsAllowed(PaymentStatus from, PaymentStatus target) {
        // when
        boolean allowed = from.isPossibleTransitionTo(target);

        // then
        assertThat(allowed).isTrue();
    }

    @DisplayName("Запрещает недопустимые переходы и повтор текущего статуса")
    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({
            "PENDING, PENDING",
            "PROCESSING, PROCESSING",
            "FAILED, FAILED",

            "PENDING, REFUNDED",
            "PROCESSING, REFUNDED",
            "FAILED, REFUNDED",

            "SUCCEEDED, PENDING",
            "SUCCEEDED, PROCESSING",
            "SUCCEEDED, SUCCEEDED",
            "SUCCEEDED, FAILED",
            "SUCCEEDED, CANCELED",

            "CANCELED, PENDING",
            "CANCELED, PROCESSING",
            "CANCELED, SUCCEEDED",
            "CANCELED, FAILED",
            "CANCELED, CANCELED",
            "CANCELED, REFUNDED",

            "REFUNDED, PENDING",
            "REFUNDED, PROCESSING",
            "REFUNDED, SUCCEEDED",
            "REFUNDED, FAILED",
            "REFUNDED, CANCELED",
            "REFUNDED, REFUNDED"
    })
    void isPossibleTransitionTo_shouldReturnFalse_whenTransitionIsForbidden(PaymentStatus from, PaymentStatus target) {
        // when
        boolean allowed = from.isPossibleTransitionTo(target);

        // then
        assertThat(allowed).isFalse();
    }

}
