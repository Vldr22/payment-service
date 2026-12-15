package org.resume.paymentservice.subscription;

import org.instancio.Instancio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.resume.paymentservice.exception.NotFoundException;
import org.resume.paymentservice.model.entity.BillingAttempt;
import org.resume.paymentservice.model.entity.Payment;
import org.resume.paymentservice.model.entity.Subscription;
import org.resume.paymentservice.model.enums.BillingAttemptStatus;
import org.resume.paymentservice.repository.BillingAttemptRepository;
import org.resume.paymentservice.service.subscription.BillingAttemptService;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.instancio.Select.field;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("BillingAttemptService - операции с попытками биллинга")
class BillingAttemptServiceTest {

    private static final String STRIPE_PAYMENT_ID = "pi_existing_123";
    private static final String NONEXISTENT_STRIPE_ID = "pi_nonexistent_999";
    private static final String ERROR_MESSAGE = "Card declined";
    private static final LocalDateTime BILLING_PERIOD = LocalDateTime.of(2026, 1, 1, 9, 0);

    @Mock
    private BillingAttemptRepository billingAttemptRepository;

    @InjectMocks
    private BillingAttemptService billingAttemptService;

    private BillingAttempt attempt;
    private Subscription subscription;

    @BeforeEach
    void setUp() {
        subscription = Instancio.create(Subscription.class);

        attempt = Instancio.of(BillingAttempt.class)
                .set(field(BillingAttempt::getStatus), BillingAttemptStatus.PENDING)
                .set(field(BillingAttempt::getSubscription), subscription)
                .create();
    }

    @Test
    @DisplayName("Создаёт попытку списания за новый период")
    void findOrCreatePending_shouldCreatePendingAttempt_whenPeriodHasNoAttempt() {
        // given
        when(billingAttemptRepository.findBySubscriptionIdAndBillingPeriod(subscription.getId(), BILLING_PERIOD))
                .thenReturn(Optional.empty());
        when(billingAttemptRepository.save(any(BillingAttempt.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        // when
        BillingAttempt result = billingAttemptService.findOrCreatePending(subscription, 1, BILLING_PERIOD);

        // then
        assertThat(result.getStatus()).isEqualTo(BillingAttemptStatus.PENDING);
        assertThat(result.getSubscription()).isEqualTo(subscription);
        assertThat(result.getAttemptNumber()).isEqualTo(1);
        assertThat(result.getBillingPeriod()).isEqualTo(BILLING_PERIOD);
        verify(billingAttemptRepository).save(any(BillingAttempt.class));
    }

    @Test
    @DisplayName("Возвращает существующую попытку за тот же период")
    void findOrCreatePending_shouldReuseAttempt_whenPeriodAlreadyStarted() {
        // given
        when(billingAttemptRepository.findBySubscriptionIdAndBillingPeriod(subscription.getId(), BILLING_PERIOD))
                .thenReturn(Optional.of(attempt));

        // when
        BillingAttempt result = billingAttemptService.findOrCreatePending(subscription, 1, BILLING_PERIOD);

        // then
        assertThat(result).isEqualTo(attempt);
        verify(billingAttemptRepository, never()).save(any(BillingAttempt.class));
    }

    @Test
    @DisplayName("Записывает платёж и ID Stripe для успешной попытки")
    void markSucceeded_shouldRecordPayment_whenChargeSucceeds() {
        // given
        Payment payment = Instancio.create(Payment.class);

        // when
        billingAttemptService.markSucceeded(attempt, payment, STRIPE_PAYMENT_ID);

        // then
        assertThat(attempt.getStatus()).isEqualTo(BillingAttemptStatus.SUCCEEDED);
        assertThat(attempt.getPayment()).isEqualTo(payment);
        assertThat(attempt.getStripePaymentIntentId()).isEqualTo(STRIPE_PAYMENT_ID);
        assertThat(attempt.getExecutedAt()).isNotNull();
        verify(billingAttemptRepository).save(attempt);
    }

    @Test
    @DisplayName("Записывает причину неудачного списания")
    void markFailed_shouldRecordError_whenChargeFails() {
        // when
        billingAttemptService.markFailed(attempt, ERROR_MESSAGE);

        // then
        assertThat(attempt.getStatus()).isEqualTo(BillingAttemptStatus.FAILED);
        assertThat(attempt.getErrorMessage()).isEqualTo(ERROR_MESSAGE);
        assertThat(attempt.getExecutedAt()).isNotNull();
        verify(billingAttemptRepository).save(attempt);
    }

    @Test
    @DisplayName("Находит попытку по ID платежа Stripe")
    void findByStripePaymentIntentId_shouldReturnAttempt_whenStripeIdExists() {
        // given
        when(billingAttemptRepository.findByStripePaymentIntentId(STRIPE_PAYMENT_ID))
                .thenReturn(Optional.of(attempt));

        // when
        BillingAttempt result = billingAttemptService.findByStripePaymentIntentId(STRIPE_PAYMENT_ID);

        // then
        assertThat(result).isEqualTo(attempt);
    }

    @Test
    @DisplayName("Сообщает об отсутствии попытки по ID Stripe")
    void findByStripePaymentIntentId_shouldThrowNotFound_whenStripeIdIsUnknown() {
        // given
        when(billingAttemptRepository.findByStripePaymentIntentId(NONEXISTENT_STRIPE_ID))
                .thenReturn(Optional.empty());

        // when / then
        assertThatThrownBy(() -> billingAttemptService.findByStripePaymentIntentId(NONEXISTENT_STRIPE_ID))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    @DisplayName("Возвращает историю попыток по подписке")
    void findAllBySubscriptionId_shouldReturnAttempts_whenSubscriptionHasHistory() {
        // given
        List<BillingAttempt> attempts = List.of(attempt, Instancio.create(BillingAttempt.class));
        when(billingAttemptRepository.findAllBySubscriptionId(subscription.getId()))
                .thenReturn(attempts);

        // when
        List<BillingAttempt> result = billingAttemptService.findAllBySubscriptionId(subscription.getId());

        // then
        assertThat(result).hasSize(2).isEqualTo(attempts);
    }

    @Test
    @DisplayName("Передаёт попытку на сохранение")
    void save_shouldSaveAttempt_whenAttemptIsProvided() {
        // when
        billingAttemptService.save(attempt);

        // then
        verify(billingAttemptRepository).save(attempt);
    }
}
