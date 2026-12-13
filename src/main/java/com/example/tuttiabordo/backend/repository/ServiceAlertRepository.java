package com.example.tuttiabordo.backend.repository;

import com.example.tuttiabordo.backend.model.ServiceAlertEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ServiceAlertRepository extends JpaRepository<ServiceAlertEntity, String> {
    List<ServiceAlertEntity> findByExpiresAtMillisGreaterThanOrderByCreatedAtMillisDesc(long nowMillis);

    void deleteByTripId(String tripId);

    void deleteByTripIdAndIdStartingWith(String tripId, String idPrefix);

    Optional<ServiceAlertEntity> findFirstByTripIdAndDelayMinutesAndMessageIgnoreCaseAndExpiresAtMillisGreaterThanOrderByCreatedAtMillisDesc(
            String tripId, int delayMinutes, String message, long nowMillis);
}
