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
 * Servizio di autenticazione riservato agli autisti: verifica esistenza, stato attivo
 * e password BCrypt su database, quindi delega a {@link JwtService} l'emissione del JWT.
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

    /**
     * Autentica un autista e genera un token Bearer valido per gli endpoint {@code /api/v1/driver/**}.
     * <p>
     * Sicurezza: utente inesistente, disabilitato o password errata producono lo stesso errore
     * generico ({@link InvalidCredentialsException} → HTTP 401) per prevenire user enumeration.
     */
    @Transactional(readOnly = true)
    public LoginResponse loginDriver(LoginRequest request) {
        String normalizedUsername = request.username().trim();
        // Ricerca case-insensitive filtrando gli account eventualmente disattivati (active = false)
        DriverEntity driver = driverRepository.findByUsernameIgnoreCase(normalizedUsername)
                .filter(DriverEntity::isActive)
                .orElseThrow(() -> new InvalidCredentialsException("Credenziali autista non valide"));

        // Confronto in tempo costante dell'hash BCrypt (con salt incorporato)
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
