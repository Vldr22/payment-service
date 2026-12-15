package org.resume.paymentservice.model.enums;

/**
 * Отражает состояние заявки на возврат и результат её обработки.
 */
public enum RefundStatus {
    PENDING,
    APPROVED,
    REJECTED,
    SUCCEEDED,
    FAILED
}
