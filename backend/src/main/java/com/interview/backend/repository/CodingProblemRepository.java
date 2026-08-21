package com.interview.backend.repository;

import com.interview.backend.entity.CodingProblem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.Optional;

public interface CodingProblemRepository extends JpaRepository<CodingProblem, Long> {

    Optional<CodingProblem> findByIdAndOwnerEmail(Long id, String ownerEmail);

    void deleteByCreatedAtBefore(LocalDateTime cutoff);
}
