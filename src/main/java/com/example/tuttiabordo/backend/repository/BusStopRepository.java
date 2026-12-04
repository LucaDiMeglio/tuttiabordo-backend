package com.example.tuttiabordo.backend.repository;

import com.example.tuttiabordo.backend.model.BusStopEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BusStopRepository extends JpaRepository<BusStopEntity, String> {
    List<BusStopEntity> findAllByOrderByNameAsc();
}
