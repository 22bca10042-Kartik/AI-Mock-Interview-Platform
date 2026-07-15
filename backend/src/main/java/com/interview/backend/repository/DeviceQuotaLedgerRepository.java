package com.interview.backend.repository;

import com.interview.backend.entity.DeviceQuotaLedger;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface DeviceQuotaLedgerRepository extends JpaRepository<DeviceQuotaLedger, Long> {
    Optional<DeviceQuotaLedger> findByDeviceHash(String deviceHash);
}
