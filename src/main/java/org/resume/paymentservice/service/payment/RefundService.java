package org.resume.paymentservice.service.payment;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.resume.paymentservice.exception.AlreadyExistsException;
import org.resume.paymentservice.exception.NotFoundException;
import org.resume.paymentservice.exception.PaymentException;
import org.resume.paymentservice.model.entity.Payment;
import org.resume.paymentservice.model.entity.Refund;
import org.resume.paymentservice.model.entity.Staff;
import org.resume.paymentservice.model.entity.User;
import org.resume.paymentservice.model.enums.PaymentStatus;
import org.resume.paymentservice.model.enums.RefundReason;
import org.resume.paymentservice.model.enums.RefundStatus;
import org.resume.paymentservice.repository.RefundRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Управляет заявками на возврат и хранит результаты их обработки.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RefundService {

    private final RefundRepository refundRepository;

    @Transactional
    public Refund createRefundRequest(Payment payment, User user, RefundReason reason) {
        validateRefundable(payment);
        validateNoDuplicateRequest(payment);

        Refund refund = new Refund(payment, user, reason);
        Refund savedRefund = refundRepository.save(refund);

        log.info("Refund request created: id={}, paymentId={}, reason={}",
                savedRefund.getId(), payment.getId(), reason);

        return savedRefund;
    }

    public Refund findById(Long refundId) {
        return refundRepository.findById(refundId)
                .orElseThrow(() -> NotFoundException.refundById(refundId));
    }

    public List<Refund> findPendingRefunds() {
        return refundRepository.findByStatus(RefundStatus.PENDING);
    }


    @Transactional
    public Refund approveRefund(Refund refund, Staff reviewer, String stripeRefundId) {
        refund.setStatus(RefundStatus.APPROVED);
        refund.setStripeRefundId(stripeRefundId);
        refund.setReviewedBy(reviewer);
        Refund approvedRefund = refundRepository.save(refund);
        log.info("Refund approved: refundId={}, stripeRefundId={}, reviewedBy={}",
                refund.getId(), stripeRefundId, reviewer.getEmail());
        return approvedRefund;
    }

    public void rejectRefund(Refund refund, Staff reviewer) {
        refund.setStatus(RefundStatus.REJECTED);
        refund.setReviewedBy(reviewer);
        refundRepository.save(refund);

        log.info("Refund rejected: id={}, reviewedBy={}", refund.getId(), reviewer.getEmail());
    }

    /**
     * Записывает результат возврата для одобренной заявки по идентификатору платежа Stripe.
     */
    public void updateRefundStatusByPaymentIntentId(String paymentIntentId, RefundStatus status) {
        Refund refund = refundRepository.findByPaymentStripePaymentIntentIdAndStatus(
                paymentIntentId, RefundStatus.APPROVED
        ).orElseThrow(() -> NotFoundException.refundByPaymentIntentId(paymentIntentId));

        RefundStatus oldStatus = refund.getStatus();
        refund.setStatus(status);
        refundRepository.save(refund);

        log.info("Refund status updated: paymentIntentId={}, {} -> {}", paymentIntentId, oldStatus, status);
    }

    public void validatePendingStatus(Refund refund) {
        if (refund.getStatus() != RefundStatus.PENDING) {
            throw PaymentException.refundNotPending(
                    String.valueOf(refund.getId()),
                    refund.getStatus().name()
            );
        }
    }

    private void validateRefundable(Payment payment) {
        if (payment.getStatus() != PaymentStatus.SUCCEEDED) {
            throw PaymentException.notRefundable(
                    payment.getStripePaymentIntentId(),
                    payment.getStatus().name()
            );
        }
    }

    private void validateNoDuplicateRequest(Payment payment) {
        boolean exists = refundRepository.existsByPaymentIdAndStatusIn(
                payment.getId(),
                List.of(RefundStatus.PENDING, RefundStatus.APPROVED, RefundStatus.SUCCEEDED)
        );

        if (exists) {
            throw AlreadyExistsException.refundByPaymentId(payment.getId());
        }
    }
}
