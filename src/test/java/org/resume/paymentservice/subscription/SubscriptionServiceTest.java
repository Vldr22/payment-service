package org.resume.paymentservice.subscription;

import org.instancio.Instancio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.resume.paymentservice.exception.AlreadyExistsException;
import org.resume.paymentservice.exception.NotFoundException;
import org.resume.paymentservice.model.entity.BillingAttempt;
import org.resume.paymentservice.model.entity.Payment;
import org.resume.paymentservice.model.entity.SavedCard;
import org.resume.paymentservice.model.entity.Subscription;
import org.resume.paymentservice.model.entity.User;
import org.resume.paymentservice.model.enums.Currency;
import org.resume.paymentservice.model.enums.SubscriptionStatus;
import org.resume.paymentservice.model.enums.SubscriptionType;
import org.resume.paymentservice.properties.BillingProperties;
import org.resume.paymentservice.repository.SubscriptionRepository;
import org.resume.paymentservice.service.subscription.SubscriptionService;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.instancio.Select.field;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("SubscriptionService - управление подписками и биллинг")
class SubscriptionServiceTest {

    private static final int MAX_RETRY_COUNT = 3;
    private static final int RETRY_INTERVAL = 3;
    private static final int INTERVAL_DAYS = 30;
    private static final BigDecimal BASIC_PRICE = new BigDecimal("9.99");
    private static final BigDecimal PREMIUM_PRICE = new BigDecimal("19.99");
    private static final LocalDateTime BILLING_PERIOD = LocalDateTime.of(2026, 9, 1, 12, 0);

    @Mock
    private SubscriptionRepository subscriptionRepository;

    private BillingProperties billingProperties;

    private SubscriptionService subscriptionService;

    private User user;
    private SavedCard savedCard;
    private Subscription subscription;

    @BeforeEach
    void setUp() {
        billingProperties = new BillingProperties(
                MAX_RETRY_COUNT,
                RETRY_INTERVAL,
                INTERVAL_DAYS,
                BASIC_PRICE,
                PREMIUM_PRICE,
                Currency.USD
        );

        subscriptionService = new SubscriptionService(billingProperties, subscriptionRepository);

        user = Instancio.create(User.class);
        savedCard = Instancio.create(SavedCard.class);

        subscription = Instancio.of(Subscription.class)
                .set(field(Subscription::getUser), user)
                .set(field(Subscription::getRetryCount), 0)
                .set(field(Subscription::getSubscriptionStatus), SubscriptionStatus.ACTIVE)
                .create();
    }

    @Test
    @DisplayName("Находит подписку по ID")
    void findById_shouldReturnSubscription_whenIdExists() {
        // given
        when(subscriptionRepository.findById(subscription.getId()))
                .thenReturn(Optional.of(subscription));

        // when
        Subscription result = subscriptionService.findById(subscription.getId());

        // then
        assertThat(result).isEqualTo(subscription);
    }

    @Test
    @DisplayName("Сообщает об отсутствии подписки по ID")
    void findById_shouldThrowNotFound_whenIdIsUnknown() {
        // given
        when(subscriptionRepository.findById(99L)).thenReturn(Optional.empty());

        // when / then
        assertThatThrownBy(() -> subscriptionService.findById(99L))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    @DisplayName("Возвращает текущую подписку пользователя")
    void findByUserId_shouldReturnSubscription_whenUserHasOne() {
        // given
        when(subscriptionRepository.findByUserIdAndSubscriptionStatusNot(user.getId(), SubscriptionStatus.CANCELLED))
                .thenReturn(Optional.of(subscription));

        // when
        Subscription result = subscriptionService.findByUserId(user.getId());

        // then
        assertThat(result).isEqualTo(subscription);
    }

    @Test
    @DisplayName("Сообщает об отсутствии текущей подписки")
    void findByUserId_shouldThrowNotFound_whenUserHasNoCurrentSubscription() {
        // given
        when(subscriptionRepository.findByUserIdAndSubscriptionStatusNot(user.getId(), SubscriptionStatus.CANCELLED))
                .thenReturn(Optional.empty());

        // when / then
        assertThatThrownBy(() -> subscriptionService.findByUserId(user.getId()))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    @DisplayName("Возвращает подписки к списанию")
    void findDueSubscriptions_shouldReturnSubscriptions_whenBillingIsDue() {
        // given
        List<Subscription> due = List.of(subscription);
        when(subscriptionRepository.findDueSubscriptions(any(), any())).thenReturn(due);

        // when
        List<Subscription> result = subscriptionService.findDueSubscriptions();

        // then
        assertThat(result).hasSize(1).isEqualTo(due);
    }

    @Test
    @DisplayName("Находит подписку, связанную с картой")
    void hasSubscriptionByCard_shouldReturnTrue_whenCardIsLinked() {
        // given
        when(subscriptionRepository.existsBySavedCardId(savedCard.getId()))
                .thenReturn(true);

        // when
        boolean result = subscriptionService.hasSubscriptionByCard(savedCard.getId());

        // then
        assertThat(result).isTrue();
    }

    @Test
    @DisplayName("Запрещает новую подписку при наличии просроченной")
    void create_shouldRejectCreation_whenPastDueSubscriptionExists() {
        // given
        subscription.setSubscriptionStatus(SubscriptionStatus.PAST_DUE);
        when(subscriptionRepository.findByUserId(user.getId())).thenReturn(Optional.of(subscription));

        // when / then
        assertThatThrownBy(() -> subscriptionService.create(user, savedCard, SubscriptionType.BASIC))
                .isInstanceOf(AlreadyExistsException.class);
    }

    @Test
    @DisplayName("Назначает повторное списание, пока есть попытки")
    void markFailed_shouldScheduleRetry_whenRetryLimitIsNotReached() {
        // given
        BillingAttempt attempt = billingAttempt(1);

        // when
        subscriptionService.markFailed(subscription, attempt);

        // then
        assertThat(subscription.getSubscriptionStatus()).isEqualTo(SubscriptionStatus.PAST_DUE);
        assertThat(subscription.getRetryCount()).isEqualTo(1);
        assertThat(subscription.getNextBillingDate()).isEqualTo(BILLING_PERIOD.plusDays(RETRY_INTERVAL));
        verify(subscriptionRepository).save(subscription);
    }

    @Test
    @DisplayName("Приостанавливает подписку после исчерпания попыток")
    void markFailed_shouldSuspendSubscription_whenRetryLimitIsReached() {
        // given
        BillingAttempt attempt = billingAttempt(MAX_RETRY_COUNT);

        // when
        subscriptionService.markFailed(subscription, attempt);

        // then
        assertThat(subscription.getSubscriptionStatus()).isEqualTo(SubscriptionStatus.SUSPENDED);
        assertThat(subscription.getRetryCount()).isEqualTo(MAX_RETRY_COUNT);
        verify(subscriptionRepository).save(subscription);
    }

    @Test
    @DisplayName("Активирует подписку и сбрасывает счётчик попыток")
    void markSucceeded_shouldActivateAndResetRetries_whenChargeSucceeds() {
        // given
        Payment payment = Instancio.create(Payment.class);
        BillingAttempt attempt = billingAttempt(1);
        subscription.setRetryCount(2);

        // when
        subscriptionService.markSucceeded(subscription, payment, attempt);

        // then
        assertThat(subscription.getSubscriptionStatus()).isEqualTo(SubscriptionStatus.ACTIVE);
        assertThat(subscription.getRetryCount()).isEqualTo(0);
        assertThat(subscription.getLastPayment()).isEqualTo(payment);
        assertThat(subscription.getNextBillingDate()).isEqualTo(BILLING_PERIOD.plusDays(INTERVAL_DAYS));
        assertThat(subscription.getEndDate()).isEqualTo(BILLING_PERIOD.plusDays(INTERVAL_DAYS));
        verify(subscriptionRepository).save(subscription);
    }

    @Test
    @DisplayName("Сохраняет дату следующего списания при повторной обработке периода")
    void markSucceeded_shouldKeepBillingDate_whenSamePeriodIsProcessedTwice() {
        // given
        Payment payment = Instancio.create(Payment.class);
        BillingAttempt attempt = billingAttempt(1);

        // when
        subscriptionService.markSucceeded(subscription, payment, attempt);
        LocalDateTime afterFirstRenewal = subscription.getNextBillingDate();
        subscriptionService.markSucceeded(subscription, payment, attempt);

        // then
        assertThat(subscription.getNextBillingDate()).isEqualTo(afterFirstRenewal);
    }

    @Test
    @DisplayName("Переводит подписку в статус CANCELLED")
    void cancel_shouldCancelSubscription_whenRequested() {
        // when
        subscriptionService.cancel(subscription);

        // then
        assertThat(subscription.getSubscriptionStatus()).isEqualTo(SubscriptionStatus.CANCELLED);
        verify(subscriptionRepository).save(subscription);
    }

    @Test
    @DisplayName("Создаёт первую подписку пользователя")
    void create_shouldCreateSubscription_whenUserHasNone() {
        // given
        when(subscriptionRepository.findByUserId(user.getId())).thenReturn(Optional.empty());
        when(subscriptionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        // when
        Subscription result = subscriptionService.create(user, savedCard, SubscriptionType.BASIC);

        // then
        assertThat(result.getSubscriptionStatus()).isEqualTo(SubscriptionStatus.PAST_DUE);
        assertThat(result.getAmount()).isEqualTo(billingProperties.getBasicAmount());
        verify(subscriptionRepository).save(any());
    }

    @Test
    @DisplayName("Запрещает вторую активную подписку")
    void create_shouldRejectCreation_whenActiveSubscriptionExists() {
        // given
        subscription.setSubscriptionStatus(SubscriptionStatus.ACTIVE);
        when(subscriptionRepository.findByUserId(user.getId())).thenReturn(Optional.of(subscription));

        // when / then
        assertThatThrownBy(() -> subscriptionService.create(user, savedCard, SubscriptionType.BASIC))
                .isInstanceOf(AlreadyExistsException.class);
    }

    @Test
    @DisplayName("Возобновляет отменённую подписку с выбранным тарифом")
    void create_shouldReactivateSubscription_whenPreviousWasCancelled() {
        // given
        subscription.setSubscriptionStatus(SubscriptionStatus.CANCELLED);
        when(subscriptionRepository.findByUserId(user.getId())).thenReturn(Optional.of(subscription));
        when(subscriptionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        // when
        Subscription result = subscriptionService.create(user, savedCard, SubscriptionType.PREMIUM);

        // then
        assertThat(result.getSubscriptionStatus()).isEqualTo(SubscriptionStatus.PAST_DUE);
        assertThat(result.getSavedCard()).isEqualTo(savedCard);
        assertThat(result.getSubscriptionType()).isEqualTo(SubscriptionType.PREMIUM);
        assertThat(result.getRetryCount()).isEqualTo(0);
    }

    private BillingAttempt billingAttempt(int attemptNumber) {
        return Instancio.of(BillingAttempt.class)
                .set(field(BillingAttempt::getAttemptNumber), attemptNumber)
                .set(field(BillingAttempt::getBillingPeriod), BILLING_PERIOD)
                .create();
    }
}
