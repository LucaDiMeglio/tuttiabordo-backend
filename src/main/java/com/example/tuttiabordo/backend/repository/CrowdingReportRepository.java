package com.example.tuttiabordo.backend.repository;

import com.example.tuttiabordo.backend.model.CrowdingReportEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CrowdingReportRepository extends JpaRepository<CrowdingReportEntity, String> {
    List<CrowdingReportEntity> findAllByOrderByCreatedAtMillisAsc();
}
