package com.example.tuttiabordo.backend.repository;

import com.example.tuttiabordo.backend.model.VehiclePositionEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface VehiclePositionRepository extends JpaRepository<VehiclePositionEntity, String> {
    List<VehiclePositionEntity> findByTimestampMillisBefore(long thresholdMillis);
}
