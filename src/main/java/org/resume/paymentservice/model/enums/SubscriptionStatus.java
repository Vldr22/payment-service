package org.resume.paymentservice.model.enums;

/**
 * Отражает состояние подписки в её жизненном цикле.
 */
public enum SubscriptionStatus {
    ACTIVE,
    PAST_DUE,
    PROCESSING,
    SUSPENDED,
    CANCELLED
}
