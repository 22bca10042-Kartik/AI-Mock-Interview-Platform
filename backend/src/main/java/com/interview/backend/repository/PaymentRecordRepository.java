package com.interview.backend.repository;

import com.interview.backend.entity.PaymentRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PaymentRecordRepository extends JpaRepository<PaymentRecord, Long> {
    Optional<PaymentRecord> findByRazorpayOrderId(String razorpayOrderId);

    Optional<PaymentRecord> findByPaymentRef(String paymentRef);

    List<PaymentRecord> findByStatusInOrderByCreatedAtDesc(List<String> statuses);

    List<PaymentRecord> findByEmailIgnoreCaseAndStatusInOrderByCreatedAtDesc(String email, List<String> statuses);

    List<PaymentRecord> findAllByOrderByCreatedAtDesc();

    void deleteByEmail(String email);
}
