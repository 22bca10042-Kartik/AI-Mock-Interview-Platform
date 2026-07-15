package com.interview.backend.repository;

import com.interview.backend.entity.OtpVerification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;

public interface OtpRepository extends JpaRepository<OtpVerification, Long> {

    Optional<OtpVerification> findTopByEmailAndUsedFalseOrderByIdDesc(String email);

    Optional<OtpVerification> findTopByEmailOrderByIdDesc(String email);

    @Query("SELECT COUNT(o) FROM OtpVerification o WHERE o.email = :email AND o.createdAt > :since")
    long countRecentByEmail(@Param("email") String email, @Param("since") LocalDateTime since);

    void deleteByEmail(String email);
}
