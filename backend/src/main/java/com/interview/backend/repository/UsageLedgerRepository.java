package com.interview.backend.repository;

import com.interview.backend.entity.UsageLedger;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UsageLedgerRepository extends JpaRepository<UsageLedger, Long> {
    Optional<UsageLedger> findByEmailIgnoreCase(String email);
}
