package com.example.tuttiabordo.backend.repository;

import com.example.tuttiabordo.backend.model.TripCancellationEntity;
import com.example.tuttiabordo.backend.model.TripCancellationId;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

/**
 * Repository JPA per le cancellazioni di corsa indicizzate per data di servizio.
 */
public interface TripCancellationRepository extends JpaRepository<TripCancellationEntity, TripCancellationId> {

    List<TripCancellationEntity> findByIdServiceDateGreaterThanEqual(LocalDate fromDate);

    List<TripCancellationEntity> findByIdTripIdAndIdServiceDateGreaterThanEqual(String tripId, LocalDate fromDate);
}
