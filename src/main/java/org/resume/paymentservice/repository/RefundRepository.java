package org.resume.paymentservice.repository;

import org.resume.paymentservice.model.entity.Refund;
import org.resume.paymentservice.model.enums.RefundStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface RefundRepository extends JpaRepository<Refund, Long> {

    @Override
    @Query("SELECT r FROM Refund r JOIN FETCH r.payment JOIN FETCH r.user WHERE r.id = :id")
    Optional<Refund> findById(@Param("id") Long id);

    List<Refund> findByStatus(RefundStatus status);

    Optional<Refund> findByPaymentStripePaymentIntentIdAndStatus(String stripePaymentIntentId, RefundStatus status);

    boolean existsByPaymentIdAndStatusIn(Long paymentId, List<RefundStatus> statuses);

}
