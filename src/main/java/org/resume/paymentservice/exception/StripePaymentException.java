package org.resume.paymentservice.exception;

import lombok.Getter;
import org.resume.paymentservice.constants.ErrorMessages;

/**
 * Обозначает ошибку при выполнении платёжного запроса к Stripe.
 */
@Getter
public class StripePaymentException extends RuntimeException {

    private final String stripeError;

    private StripePaymentException(String message, String stripeError, Throwable cause) {
        super(message, cause);
        this.stripeError = stripeError;
    }

    public static StripePaymentException byCreationError(String stripeMessage, Throwable cause) {
        return new StripePaymentException(
                String.format("%s%s", ErrorMessages.STRIPE_PAYMENT_CREATION_FAILED, stripeMessage),
                stripeMessage,
                cause
        );
    }

    public static StripePaymentException byStatusError(String stripePaymentIntentId, Throwable cause) {
        return new StripePaymentException(
                String.format("%s%s", ErrorMessages.STRIPE_PAYMENT_STATUS_Error, stripePaymentIntentId),
                stripePaymentIntentId,
                cause
        );
    }

    public static StripePaymentException byConfirmedError(String stripeMessage, Throwable cause) {
        return new StripePaymentException(
                String.format("%s%s", ErrorMessages.STRIPE_PAYMENT_CONFIRMED_FAILED, stripeMessage),
                stripeMessage,
                cause
        );
    }

    public static StripePaymentException byRefundError(String stripeMessage, Throwable cause) {
        return new StripePaymentException(
                String.format("%s%s", ErrorMessages.STRIPE_REFUND_FAILED, stripeMessage),
                stripeMessage,
                cause
        );
    }
}
