package org.resume.paymentservice.model.enums;

/**
 * Отражает состояние отдельной попытки списания по подписке.
 */
public enum BillingAttemptStatus {
    PENDING,
    SUCCEEDED,
    FAILED
}
