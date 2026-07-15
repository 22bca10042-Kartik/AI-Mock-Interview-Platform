package com.interview.backend.repository;

import com.interview.backend.entity.Interview;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface InterviewRepository
        extends JpaRepository<Interview, Long> {

    List<Interview> findByEmailOrderByInterviewDateDesc(String email);

    Optional<Interview> findTopByEmailOrderByInterviewDateDesc(String email);

    Optional<Interview> findTopByEmailAndReportIsNullOrderByInterviewDateDesc(String email);

    Optional<Interview> findTopByEmailAndInterviewTypeOrderByInterviewDateDesc(String email, String interviewType);

    Optional<Interview> findTopByEmailAndInterviewTypeAndReportIsNullOrderByInterviewDateDesc(
            String email, String interviewType);

    void deleteByEmail(String email);
}