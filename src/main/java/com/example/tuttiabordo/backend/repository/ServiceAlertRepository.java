package com.example.tuttiabordo.backend.repository;

import com.example.tuttiabordo.backend.model.ServiceAlertEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ServiceAlertRepository extends JpaRepository<ServiceAlertEntity, String> {
    List<ServiceAlertEntity> findByExpiresAtMillisGreaterThanOrderByCreatedAtMillisDesc(long nowMillis);
}
