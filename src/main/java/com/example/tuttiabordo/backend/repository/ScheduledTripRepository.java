package com.example.tuttiabordo.backend.repository;

import com.example.tuttiabordo.backend.model.ScheduledTripEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ScheduledTripRepository extends JpaRepository<ScheduledTripEntity, String> {
    List<ScheduledTripEntity> findAllByOrderByDepartureMinuteAscLineIdAsc();

    List<ScheduledTripEntity> findByLineIdOrderByDepartureMinuteAsc(String lineId);
}
