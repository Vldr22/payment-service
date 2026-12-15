package org.resume.paymentservice.model.enums;

/**
 * Определяет причину, по которой запрошен возврат платежа.
 */
public enum RefundReason {
    DUPLICATE,
    FRAUDULENT,
    REQUESTED_BY_CUSTOMER
}
