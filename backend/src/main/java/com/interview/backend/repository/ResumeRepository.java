package com.interview.backend.repository;

import com.interview.backend.entity.Resume;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ResumeRepository extends JpaRepository<Resume, Long> {

    Optional<Resume> findTopByEmailOrderByIdDesc(String email);

    void deleteByEmail(String email);
}