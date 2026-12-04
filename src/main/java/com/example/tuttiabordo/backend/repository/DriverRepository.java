package com.example.tuttiabordo.backend.repository;

import com.example.tuttiabordo.backend.model.DriverEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface DriverRepository extends JpaRepository<DriverEntity, String> {
    Optional<DriverEntity> findByUsernameIgnoreCase(String username);
}
