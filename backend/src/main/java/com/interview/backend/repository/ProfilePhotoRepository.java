package com.interview.backend.repository;

import com.interview.backend.entity.ProfilePhoto;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ProfilePhotoRepository extends JpaRepository<ProfilePhoto, Long> {

    Optional<ProfilePhoto> findByUserId(Long userId);

    void deleteByUserId(Long userId);
}
