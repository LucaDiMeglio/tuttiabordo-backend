package com.example.tuttiabordo.backend.exception;

public class TripStateConflictException extends RuntimeException {
    public TripStateConflictException(String message) {
        super(message);
    }
}
