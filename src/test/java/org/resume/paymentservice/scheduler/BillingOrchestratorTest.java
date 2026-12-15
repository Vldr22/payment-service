package org.resume.paymentservice.scheduler;

import com.stripe.model.PaymentIntent;
import org.instancio.Instancio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.resume.paymentservice.exception.StripePaymentException;
import org.resume.paymentservice.model.dto.data.BillingChargeData;
import org.resume.paymentservice.model.entity.BillingAttempt;
import org.resume.paymentservice.model.entity.Subscription;
import org.resume.paymentservice.service.payment.PaymentService;
import org.resume.paymentservice.service.payment.StripeService;
import org.resume.paymentservice.service.scheduler.BillingOrchestrator;
import org.resume.paymentservice.service.subscription.BillingAttemptService;
import org.resume.paymentservice.service.subscription.SubscriptionService;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.instancio.Select.field;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("BillingOrchestrator - списание по подписке")
class BillingOrchestratorTest {

    private static final Long SUBSCRIPTION_ID = 1L;
    private static final String STRIPE_PAYMENT_ID = "pi_billing_001";
    private static final String EXPECTED_IDEMPOTENCY_KEY = "sub_1_2026-01-01T09:00";
    private static final LocalDateTime BILLING_PERIOD = LocalDateTime.of(2026, 1, 1, 9, 0);

    @Mock
    private SubscriptionService subscriptionService;

    @Mock
    private BillingAttemptService billingAttemptService;

    @Mock
    private StripeService stripeService;

    @Mock
    private PaymentService paymentService;

    @InjectMocks
    private BillingOrchestrator billingOrchestrator;

    private Subscription subscription;
    private BillingAttempt attempt;
    private PaymentIntent paymentIntent;

    @BeforeEach
    void setUp() {
        subscription = Instancio.of(Subscription.class)
                .set(field(Subscription::getId), SUBSCRIPTION_ID)
                .set(field(Subscription::getNextBillingDate), BILLING_PERIOD)
                .set(field(Subscription::getRetryCount), 0)
                .create();

        attempt = new BillingAttempt(subscription, 1, BILLING_PERIOD);

        paymentIntent = mock(PaymentIntent.class);
    }

    @Test
    @DisplayName("Помечает подписку как PROCESSING до запроса в Stripe")
    void processSubscription_shouldMarkProcessing_whenChargeStarts() {
        // given
        givenAttemptCreated();
        givenChargeSucceeds();

        // when
        billingOrchestrator.processSubscription(subscription);

        // then
        InOrder inOrder = inOrder(subscriptionService, stripeService);
        inOrder.verify(subscriptionService).markProcessing(subscription);
        inOrder.verify(stripeService).chargeWithSavedCard(any(BillingChargeData.class));
    }

    @Test
    @DisplayName("Формирует ключ списания из ID подписки и периода")
    void processSubscription_shouldSendStableKey_whenChargingSubscription() {
        // given
        givenAttemptCreated();
        givenChargeSucceeds();

        // when
        billingOrchestrator.processSubscription(subscription);

        // then
        ArgumentCaptor<BillingChargeData> captor = ArgumentCaptor.forClass(BillingChargeData.class);
        verify(stripeService).chargeWithSavedCard(captor.capture());
        assertThat(captor.getValue().getIdempotencyKey()).isEqualTo(EXPECTED_IDEMPOTENCY_KEY);
    }

    @Test
    @DisplayName("Записывает платёж после успешного запроса в Stripe")
    void processSubscription_shouldRecordPayment_whenChargeSucceeds() {
        // given
        givenAttemptCreated();
        givenChargeSucceeds();

        // when
        billingOrchestrator.processSubscription(subscription);

        // then
        assertThat(attempt.getStripePaymentIntentId()).isEqualTo(STRIPE_PAYMENT_ID);
        verify(billingAttemptService).save(attempt);
        verify(paymentService).saveBillingPayment(paymentIntent, subscription);
        verify(subscriptionService, never()).markFailed(any(Subscription.class), any(BillingAttempt.class));
    }

    @Test
    @DisplayName("Фиксирует неудачную попытку при ошибке Stripe")
    void processSubscription_shouldMarkFailed_whenStripeRejectsCharge() {
        // given
        givenAttemptCreated();
        when(stripeService.chargeWithSavedCard(any(BillingChargeData.class)))
                .thenThrow(StripePaymentException.byCreationError("card_declined", new RuntimeException()));

        // when
        billingOrchestrator.processSubscription(subscription);

        // then
        verify(billingAttemptService).markFailed(eq(attempt), anyString());
        verify(subscriptionService).markFailed(subscription, attempt);
        verify(paymentService, never()).saveBillingPayment(any(PaymentIntent.class), any(Subscription.class));
    }

    @Test
    @DisplayName("Сохраняет статус попытки при сбое записи после запроса в Stripe")
    void processSubscription_shouldKeepAttemptOpen_whenRecordingFailsAfterCharge() {
        // given
        givenAttemptCreated();
        givenChargeSucceeds();
        when(paymentService.saveBillingPayment(paymentIntent, subscription))
                .thenThrow(new RuntimeException("db is down"));

        // when / then
        assertThatNoException().isThrownBy(() -> billingOrchestrator.processSubscription(subscription));

        verify(subscriptionService, never()).markFailed(any(Subscription.class), any(BillingAttempt.class));
        verify(billingAttemptService, never()).markFailed(any(BillingAttempt.class), anyString());
    }

    @Test
    @DisplayName("Рассчитывает номер попытки по счётчику повторов")
    void processSubscription_shouldUseNextAttemptNumber_whenSubscriptionHasRetries() {
        // given
        subscription.setRetryCount(2);
        when(billingAttemptService.findOrCreatePending(subscription, 3, BILLING_PERIOD)).thenReturn(attempt);
        givenChargeSucceeds();

        // when
        billingOrchestrator.processSubscription(subscription);

        // then
        verify(billingAttemptService).findOrCreatePending(subscription, 3, BILLING_PERIOD);
    }

    private void givenAttemptCreated() {
        when(billingAttemptService.findOrCreatePending(subscription, 1, BILLING_PERIOD)).thenReturn(attempt);
    }

    private void givenChargeSucceeds() {
        when(paymentIntent.getId()).thenReturn(STRIPE_PAYMENT_ID);
        when(stripeService.chargeWithSavedCard(any(BillingChargeData.class))).thenReturn(paymentIntent);
    }
}
