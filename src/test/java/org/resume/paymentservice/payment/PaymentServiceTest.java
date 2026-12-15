package org.resume.paymentservice.payment;

import com.stripe.model.PaymentIntent;
import org.instancio.Instancio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.resume.paymentservice.exception.NotFoundException;
import org.resume.paymentservice.model.dto.data.PaymentCreationData;
import org.resume.paymentservice.model.entity.Payment;
import org.resume.paymentservice.model.entity.SavedCard;
import org.resume.paymentservice.model.entity.Subscription;
import org.resume.paymentservice.model.entity.User;
import org.resume.paymentservice.model.enums.PaymentStatus;
import org.resume.paymentservice.repository.PaymentRepository;
import org.resume.paymentservice.service.payment.PaymentService;
import org.resume.paymentservice.service.user.UserService;
import org.springframework.security.access.AccessDeniedException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.instancio.Select.field;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("PaymentService - операции с платежами в БД")
class PaymentServiceTest {

    private static final String EXISTING_STRIPE_ID = "pi_existing_123";
    private static final String NONEXISTENT_STRIPE_ID = "pi_nonexistent_999";
    private static final String BILLING_STRIPE_ID = "pi_billing_456";

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private UserService userService;

    @InjectMocks
    private PaymentService paymentService;

    private User owner;
    private User anotherUser;
    private Payment payment;

    @BeforeEach
    void setUp() {
        owner = Instancio.of(User.class)
                .set(field(User::getId), 1L)
                .create();

        anotherUser = Instancio.of(User.class)
                .set(field(User::getId), 2L)
                .create();

        payment = Instancio.of(Payment.class)
                .set(field(Payment::getUser), owner)
                .set(field(Payment::getStripePaymentIntentId), EXISTING_STRIPE_ID)
                .create();
    }

    @Test
    @DisplayName("Сохраняет новый платёж со статусом PENDING")
    void savePayment_shouldSavePendingPayment_whenDataIsValid() {
        // given
        PaymentCreationData data = Instancio.of(PaymentCreationData.class)
                .set(field(PaymentCreationData::getUserId), owner.getId())
                .create();

        when(userService.getUserById(owner.getId())).thenReturn(owner);
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));

        // when
        Payment result = paymentService.savePayment(data);

        // then
        assertThat(result.getStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(result.getUser()).isEqualTo(owner);
        assertThat(result.getStripePaymentIntentId()).isEqualTo(data.getStripePaymentIntentId());
        assertThat(result.getAmount()).isEqualTo(data.getAmount());
        verify(paymentRepository).save(any(Payment.class));
    }

    @Test
    @DisplayName("Сохраняет платёж по подписке с привязанной картой")
    void saveBillingPayment_shouldSavePendingPaymentWithCard_whenPaymentIsNew() {
        // given
        Subscription subscription = Instancio.of(Subscription.class)
                .set(field(Subscription::getUser), owner)
                .create();

        PaymentIntent paymentIntent = buildPaymentIntent(BILLING_STRIPE_ID);
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));

        // when
        Payment result = paymentService.saveBillingPayment(paymentIntent, subscription);

        // then
        assertThat(result.getStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(result.getUser()).isEqualTo(owner);
        assertThat(result.getSavedCard()).isEqualTo(subscription.getSavedCard());
        assertThat(result.getStripePaymentIntentId()).isEqualTo(BILLING_STRIPE_ID);
    }

    @Test
    @DisplayName("Находит платёж по ID Stripe")
    void findByStripePaymentIntentId_shouldReturnPayment_whenIdExists() {
        // given
        when(paymentRepository.findByStripePaymentIntentId(EXISTING_STRIPE_ID))
                .thenReturn(Optional.of(payment));

        // when
        Payment result = paymentService.findByStripePaymentIntentId(EXISTING_STRIPE_ID);

        // then
        assertThat(result).isEqualTo(payment);
    }

    @Test
    @DisplayName("Сообщает об отсутствии платежа по ID Stripe")
    void findByStripePaymentIntentId_shouldThrowNotFound_whenIdIsUnknown() {
        // given
        when(paymentRepository.findByStripePaymentIntentId(NONEXISTENT_STRIPE_ID))
                .thenReturn(Optional.empty());

        // when / then
        assertThatThrownBy(() -> paymentService.findByStripePaymentIntentId(NONEXISTENT_STRIPE_ID))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    @DisplayName("Возвращает платёж владельцу")
    void findByStripePaymentIntentIdAndUser_shouldReturnPayment_whenUserOwnsPayment() {
        // given
        when(paymentRepository.findByStripePaymentIntentId(EXISTING_STRIPE_ID))
                .thenReturn(Optional.of(payment));

        // when
        Payment result = paymentService.findByStripePaymentIntentIdAndUser(EXISTING_STRIPE_ID, owner);

        // then
        assertThat(result).isEqualTo(payment);
    }

    @Test
    @DisplayName("Запрещает доступ к чужому платежу")
    void findByStripePaymentIntentIdAndUser_shouldDenyAccess_whenUserDoesNotOwnPayment() {
        // given
        when(paymentRepository.findByStripePaymentIntentId(EXISTING_STRIPE_ID))
                .thenReturn(Optional.of(payment));

        // when / then
        assertThatThrownBy(() ->
                paymentService.findByStripePaymentIntentIdAndUser(EXISTING_STRIPE_ID, anotherUser)
        ).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("Сообщает об отсутствии платежа")
    void findByStripePaymentIntentIdAndUser_shouldThrowNotFound_whenPaymentIsMissing() {
        // given
        when(paymentRepository.findByStripePaymentIntentId(NONEXISTENT_STRIPE_ID))
                .thenReturn(Optional.empty());

        // when / then
        assertThatThrownBy(() ->
                paymentService.findByStripePaymentIntentIdAndUser(NONEXISTENT_STRIPE_ID, owner)
        ).isInstanceOf(NotFoundException.class);
    }

    @Test
    @DisplayName("Сохраняет допустимый новый статус платежа")
    void updatePaymentStatus_shouldSaveNewStatus_whenTransitionIsAllowed() {
        // given
        payment = Instancio.of(Payment.class)
                .set(field(Payment::getUser), owner)
                .set(field(Payment::getStripePaymentIntentId), EXISTING_STRIPE_ID)
                .set(field(Payment::getStatus), PaymentStatus.PENDING)
                .create();

        when(paymentRepository.findByStripePaymentIntentId(EXISTING_STRIPE_ID))
                .thenReturn(Optional.of(payment));

        // when
        paymentService.updatePaymentStatus(EXISTING_STRIPE_ID, PaymentStatus.SUCCEEDED);

        // then
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
        verify(paymentRepository).save(payment);
    }

    @Test
    @DisplayName("Пропускает запись при неизменном статусе")
    void updatePaymentStatus_shouldSkipSave_whenStatusIsUnchanged() {
        // given
        payment = Instancio.of(Payment.class)
                .set(field(Payment::getUser), owner)
                .set(field(Payment::getStripePaymentIntentId), EXISTING_STRIPE_ID)
                .set(field(Payment::getStatus), PaymentStatus.PENDING)
                .create();

        when(paymentRepository.findByStripePaymentIntentId(EXISTING_STRIPE_ID))
                .thenReturn(Optional.of(payment));

        // when
        paymentService.updatePaymentStatus(EXISTING_STRIPE_ID, PaymentStatus.PENDING);

        // then
        verify(paymentRepository, never()).save(any());
    }

    @Test
    @DisplayName("Сохраняет текущий статус при недопустимом переходе")
    void updatePaymentStatus_shouldKeepCurrentStatus_whenTransitionIsForbidden() {
        // given
        payment = Instancio.of(Payment.class)
                .set(field(Payment::getUser), owner)
                .set(field(Payment::getStripePaymentIntentId), EXISTING_STRIPE_ID)
                .set(field(Payment::getStatus), PaymentStatus.SUCCEEDED)
                .create();

        when(paymentRepository.findByStripePaymentIntentId(EXISTING_STRIPE_ID))
                .thenReturn(Optional.of(payment));

        // when
        paymentService.updatePaymentStatus(EXISTING_STRIPE_ID, PaymentStatus.PROCESSING);

        // then
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
        verify(paymentRepository, never()).save(any());
    }

    @Test
    @DisplayName("Сохраняет статус REFUNDED при повторном подтверждении")
    void updatePaymentStatus_shouldKeepRefundedStatus_whenPaymentIsRefunded() {
        // given
        payment = Instancio.of(Payment.class)
                .set(field(Payment::getUser), owner)
                .set(field(Payment::getStripePaymentIntentId), EXISTING_STRIPE_ID)
                .set(field(Payment::getStatus), PaymentStatus.REFUNDED)
                .create();

        when(paymentRepository.findByStripePaymentIntentId(EXISTING_STRIPE_ID))
                .thenReturn(Optional.of(payment));

        // when
        paymentService.updatePaymentStatus(EXISTING_STRIPE_ID, PaymentStatus.SUCCEEDED);

        // then
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.REFUNDED);
        verify(paymentRepository, never()).save(any());
    }

    @Test
    @DisplayName("Привязывает карту к платежу")
    void updateSavedCard_shouldAttachCard_whenPaymentExists() {
        // given
        SavedCard card = Instancio.create(SavedCard.class);

        when(paymentRepository.findByStripePaymentIntentId(EXISTING_STRIPE_ID))
                .thenReturn(Optional.of(payment));

        // when
        paymentService.updateSavedCard(EXISTING_STRIPE_ID, card);

        // then
        assertThat(payment.getSavedCard()).isEqualTo(card);
        verify(paymentRepository).save(payment);
    }

    /**
     * Создаёт замоканный PaymentIntent с заданным Stripe ID.
     */
    private PaymentIntent buildPaymentIntent(String stripeId) {
        PaymentIntent paymentIntent = mock(PaymentIntent.class);
        when(paymentIntent.getId()).thenReturn(stripeId);
        return paymentIntent;
    }
}
