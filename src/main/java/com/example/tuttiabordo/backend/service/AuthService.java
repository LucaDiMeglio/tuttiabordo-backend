package com.example.tuttiabordo.backend.service;

import com.example.tuttiabordo.backend.dto.LoginRequest;
import com.example.tuttiabordo.backend.dto.LoginResponse;
import com.example.tuttiabordo.backend.exception.InvalidCredentialsException;
import com.example.tuttiabordo.backend.model.DriverEntity;
import com.example.tuttiabordo.backend.repository.DriverRepository;
import com.example.tuttiabordo.backend.security.JwtService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Servizio di autenticazione autisti con verifica BCrypt ed emissione JWT.
 */
@Service
public class AuthService {

    private final DriverRepository driverRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(DriverRepository driverRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService) {
        this.driverRepository = driverRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @Transactional(readOnly = true)
    public LoginResponse loginDriver(LoginRequest request) {
        String normalizedUsername = request.username().trim();
        DriverEntity driver = driverRepository.findByUsernameIgnoreCase(normalizedUsername)
                .filter(DriverEntity::isActive)
                .orElseThrow(() -> new InvalidCredentialsException("Credenziali autista non valide"));

        if (!passwordEncoder.matches(request.password(), driver.getPasswordHash())) {
            throw new InvalidCredentialsException("Credenziali autista non valide");
        }

        JwtService.IssuedToken issued = jwtService.issueDriverToken(driver.getId(), driver.getUsername());
        return new LoginResponse(
                issued.token(),
                "DRIVER",
                driver.getId(),
                driver.getFullName(),
                issued.expiresAtMillis());
    }
}
