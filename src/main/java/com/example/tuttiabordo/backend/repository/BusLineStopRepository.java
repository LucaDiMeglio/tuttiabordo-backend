package com.example.tuttiabordo.backend.repository;

import com.example.tuttiabordo.backend.model.BusLineStopEntity;
import com.example.tuttiabordo.backend.model.BusLineStopId;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BusLineStopRepository extends JpaRepository<BusLineStopEntity, BusLineStopId> {
    List<BusLineStopEntity> findByIdLineIdOrderByIdStopOrderAsc(String lineId);

    List<BusLineStopEntity> findAllByOrderByIdLineIdAscIdStopOrderAsc();
}
