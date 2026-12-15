package org.resume.paymentservice.facade;

import org.instancio.Instancio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.resume.paymentservice.model.dto.response.RefundDetailResponse;
import org.resume.paymentservice.model.entity.Payment;
import org.resume.paymentservice.model.entity.Refund;
import org.resume.paymentservice.model.entity.Staff;
import org.resume.paymentservice.model.entity.User;
import org.resume.paymentservice.model.enums.RefundStatus;
import org.resume.paymentservice.service.facade.SupportFacadeService;
import org.resume.paymentservice.service.payment.RefundService;
import org.resume.paymentservice.service.payment.StripeService;
import org.resume.paymentservice.service.user.StaffService;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.instancio.Select.field;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("SupportFacadeService - обработка возвратов сотрудниками поддержки")
class SupportFacadeServiceTest {

    private static final String STRIPE_REFUND_ID = "re_test_123";

    @Mock
    private RefundService refundService;

    @Mock
    private StripeService stripeService;

    @Mock
    private StaffService staffService;

    @InjectMocks
    private SupportFacadeService supportFacadeService;

    private Staff reviewer;
    private Refund refund;

    @BeforeEach
    void setUp() {
        reviewer = Instancio.create(Staff.class);

        User client = Instancio.create(User.class);
        Payment payment = Instancio.create(Payment.class);

        refund = Instancio.of(Refund.class)
                .set(field(Refund::getUser), client)
                .set(field(Refund::getPayment), payment)
                .set(field(Refund::getStatus), RefundStatus.PENDING)
                .create();
    }

    @Test
    @DisplayName("Возвращает заявки, ожидающие решения поддержки")
    void getPendingRefunds_shouldReturnMappedRefunds_whenPendingRefundsExist() {
        // given
        when(refundService.findPendingRefunds()).thenReturn(List.of(refund));

        // when
        List<RefundDetailResponse> result = supportFacadeService.getPendingRefunds();

        // then
        assertThat(result).hasSize(1);
        assertThat(result.getFirst().refundId()).isEqualTo(refund.getId());
    }

    @Test
    @DisplayName("Запрашивает возврат в Stripe и сохраняет результат одобрения")
    void approveRefund_shouldRequestStripeRefund_whenRequestIsPending() {
        // given
        when(staffService.getCurrentStaff()).thenReturn(reviewer);
        when(refundService.findById(refund.getId())).thenReturn(refund);
        when(stripeService.createRefund(any(), any(), any())).thenReturn(STRIPE_REFUND_ID);
        when(refundService.approveRefund(refund, reviewer, STRIPE_REFUND_ID)).thenReturn(refund);

        // when
        RefundDetailResponse result = supportFacadeService.approveRefund(refund.getId());

        // then
        assertThat(result).isNotNull();
        verify(refundService).validatePendingStatus(refund);
        verify(stripeService).createRefund(
                refund.getPayment().getStripePaymentIntentId(),
                refund.getReason(),
                refund.getId()
        );
        verify(refundService).approveRefund(refund, reviewer, STRIPE_REFUND_ID);
    }

    @Test
    @DisplayName("Отклоняет заявку без вызова Stripe")
    void rejectRefund_shouldRejectWithoutStripe_whenRequestIsPending() {
        // given
        when(staffService.getCurrentStaff()).thenReturn(reviewer);
        when(refundService.findById(refund.getId())).thenReturn(refund);

        // when
        RefundDetailResponse result = supportFacadeService.rejectRefund(refund.getId());

        // then
        assertThat(result).isNotNull();
        verify(refundService).validatePendingStatus(refund);
        verify(refundService).rejectRefund(refund, reviewer);
        verifyNoInteractions(stripeService);
    }
}
