package org.resume.paymentservice.payment;

import org.instancio.Instancio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.resume.paymentservice.exception.AlreadyExistsException;
import org.resume.paymentservice.exception.NotFoundException;
import org.resume.paymentservice.exception.PaymentException;
import org.resume.paymentservice.model.entity.Payment;
import org.resume.paymentservice.model.entity.Refund;
import org.resume.paymentservice.model.entity.Staff;
import org.resume.paymentservice.model.enums.PaymentStatus;
import org.resume.paymentservice.model.enums.RefundReason;
import org.resume.paymentservice.model.enums.RefundStatus;
import org.resume.paymentservice.model.entity.User;
import org.resume.paymentservice.repository.RefundRepository;
import org.resume.paymentservice.service.payment.RefundService;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.instancio.Select.field;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("RefundService - операции с возвратами платежей")
class RefundServiceTest {

    private static final String STRIPE_REFUND_ID = "re_test_123";
    private static final String STRIPE_PAYMENT_ID = "pi_existing_123";
    private static final String NONEXISTENT_REFUND = "pi_nonexistent_999";

    @Mock
    private RefundRepository refundRepository;

    @InjectMocks
    private RefundService refundService;

    private Payment succeededPayment;
    private User user;
    private Staff reviewer;

    @BeforeEach
    void setUp() {
        user = Instancio.create(User.class);
        reviewer = Instancio.create(Staff.class);

        succeededPayment = Instancio.of(Payment.class)
                .set(field(Payment::getStatus), PaymentStatus.SUCCEEDED)
                .set(field(Payment::getStripePaymentIntentId), STRIPE_PAYMENT_ID)
                .create();
    }

    @Test
    @DisplayName("Сохраняет заявку на возврат успешного платежа")
    void createRefundRequest_shouldSavePendingRequest_whenPaymentSucceeded() {
        // given
        when(refundRepository.existsByPaymentIdAndStatusIn(any(), any())).thenReturn(false);
        when(refundRepository.save(any(Refund.class))).thenAnswer(inv -> inv.getArgument(0));

        // when
        Refund result = refundService.createRefundRequest(succeededPayment, user, RefundReason.DUPLICATE);

        // then
        assertThat(result.getStatus()).isEqualTo(RefundStatus.PENDING);
        assertThat(result.getPayment()).isEqualTo(succeededPayment);
        assertThat(result.getUser()).isEqualTo(user);
        verify(refundRepository).save(any(Refund.class));
    }

    @Test
    @DisplayName("Запрещает возврат незавершённого платежа")
    void createRefundRequest_shouldRejectRequest_whenPaymentHasNotSucceeded() {
        // given
        Payment pendingPayment = Instancio.of(Payment.class)
                .set(field(Payment::getStatus), PaymentStatus.PENDING)
                .create();

        // when / then
        assertThatThrownBy(() ->
                refundService.createRefundRequest(pendingPayment, user, RefundReason.DUPLICATE)
        ).isInstanceOf(PaymentException.class);
    }

    @Test
    @DisplayName("Запрещает повторную заявку на возврат")
    void createRefundRequest_shouldRejectDuplicate_whenRequestAlreadyExists() {
        // given
        when(refundRepository.existsByPaymentIdAndStatusIn(any(), any())).thenReturn(true);

        // when / then
        assertThatThrownBy(() ->
                refundService.createRefundRequest(succeededPayment, user, RefundReason.DUPLICATE)
        ).isInstanceOf(AlreadyExistsException.class);
    }

    @Test
    @DisplayName("Находит заявку по ID")
    void findById_shouldReturnRefund_whenIdExists() {
        // given
        Refund refund = Instancio.create(Refund.class);
        when(refundRepository.findById(refund.getId())).thenReturn(Optional.of(refund));

        // when
        Refund result = refundService.findById(refund.getId());

        // then
        assertThat(result).isEqualTo(refund);
    }

    @Test
    @DisplayName("Сообщает об отсутствии заявки")
    void findById_shouldThrowNotFound_whenIdIsUnknown() {
        // given
        when(refundRepository.findById(99L)).thenReturn(Optional.empty());

        // when / then
        assertThatThrownBy(() -> refundService.findById(99L))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    @DisplayName("Возвращает заявки, ожидающие решения")
    void findPendingRefunds_shouldReturnPendingRefunds_whenRequestsExist() {
        // given
        List<Refund> pending = List.of(
                Instancio.of(Refund.class).set(field(Refund::getStatus), RefundStatus.PENDING).create(),
                Instancio.of(Refund.class).set(field(Refund::getStatus), RefundStatus.PENDING).create()
        );

        when(refundRepository.findByStatus(RefundStatus.PENDING)).thenReturn(pending);

        // when
        List<Refund> result = refundService.findPendingRefunds();

        // then
        assertThat(result)
                .hasSize(2)
                .isEqualTo(pending)
                .allMatch(r -> r.getStatus() == RefundStatus.PENDING);
    }

    @Test
    @DisplayName("Записывает одобрение, сотрудника и ID возврата Stripe")
    void approveRefund_shouldRecordApproval_whenRequestIsPending() {
        // given
        Refund refund = Instancio.of(Refund.class)
                .set(field(Refund::getStatus), RefundStatus.PENDING)
                .create();

        // when
        refundService.approveRefund(refund, reviewer, STRIPE_REFUND_ID);

        // then
        assertThat(refund.getStatus()).isEqualTo(RefundStatus.APPROVED);
        assertThat(refund.getStripeRefundId()).isEqualTo(STRIPE_REFUND_ID);
        assertThat(refund.getReviewedBy()).isEqualTo(reviewer);
        verify(refundRepository).save(refund);
    }

    @Test
    @DisplayName("Записывает отклонение и сотрудника")
    void rejectRefund_shouldRecordRejection_whenRequestIsPending() {
        // given
        Refund refund = Instancio.of(Refund.class)
                .set(field(Refund::getStatus), RefundStatus.PENDING)
                .create();

        // when
        refundService.rejectRefund(refund, reviewer);

        // then
        assertThat(refund.getStatus()).isEqualTo(RefundStatus.REJECTED);
        assertThat(refund.getReviewedBy()).isEqualTo(reviewer);
        verify(refundRepository).save(refund);
    }

    @Test
    @DisplayName("Записывает результат для одобренной заявки")
    void updateRefundStatusByPaymentIntentId_shouldUpdateStatus_whenApprovedRequestExists() {
        // given
        Refund refund = Instancio.of(Refund.class)
                .set(field(Refund::getStatus), RefundStatus.APPROVED)
                .create();

        when(refundRepository.findByPaymentStripePaymentIntentIdAndStatus(STRIPE_PAYMENT_ID, RefundStatus.APPROVED))
                .thenReturn(Optional.of(refund));

        // when
        refundService.updateRefundStatusByPaymentIntentId(STRIPE_PAYMENT_ID, RefundStatus.SUCCEEDED);

        // then
        assertThat(refund.getStatus()).isEqualTo(RefundStatus.SUCCEEDED);
        verify(refundRepository).save(refund);
    }

    @Test
    @DisplayName("Сообщает об отсутствии одобренной заявки")
    void updateRefundStatusByPaymentIntentId_shouldThrowNotFound_whenApprovedRequestIsMissing() {
        // given
        when(refundRepository.findByPaymentStripePaymentIntentIdAndStatus(NONEXISTENT_REFUND, RefundStatus.APPROVED))
                .thenReturn(Optional.empty());

        // when / then
        assertThatThrownBy(() ->
                refundService.updateRefundStatusByPaymentIntentId(NONEXISTENT_REFUND, RefundStatus.SUCCEEDED)
        ).isInstanceOf(NotFoundException.class);
    }

    @Test
    @DisplayName("Разрешает обработку заявки в статусе PENDING")
    void validatePendingStatus_shouldAcceptRequest_whenRequestIsPending() {
        // given
        Refund refund = Instancio.of(Refund.class)
                .set(field(Refund::getStatus), RefundStatus.PENDING)
                .create();

        // when / then
        assertThatCode(() -> refundService.validatePendingStatus(refund)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Запрещает обработку заявки, если решение уже принято")
    void validatePendingStatus_shouldRejectRequest_whenRequestIsNotPending() {
        // given
        Refund refund = Instancio.of(Refund.class)
                .set(field(Refund::getStatus), RefundStatus.APPROVED)
                .create();

        // when / then
        assertThatThrownBy(() -> refundService.validatePendingStatus(refund))
                .isInstanceOf(PaymentException.class);
    }
}
