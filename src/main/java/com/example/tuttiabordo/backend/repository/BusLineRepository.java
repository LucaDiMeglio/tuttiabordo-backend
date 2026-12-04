package com.example.tuttiabordo.backend.repository;

import com.example.tuttiabordo.backend.model.BusLineEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BusLineRepository extends JpaRepository<BusLineEntity, String> {
    List<BusLineEntity> findAllByOrderByIdAsc();
}
