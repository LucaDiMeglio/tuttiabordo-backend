package com.example.tuttiabordo.backend.config;

import com.example.tuttiabordo.backend.security.JwtAuthenticationFilter;
import jakarta.servlet.DispatcherType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * Configurazione Spring Security completamente stateless (senza sessione HTTP né cookie).
 * <p>
 * Scelte di sicurezza principali:
 * <ul>
 *     <li>Gli endpoint Passeggero ({@code GET /api/v1/transit/**}) e il login ({@code /api/v1/auth/**})
 *         sono pubblici per consentire l'accesso immediato senza registrazione.</li>
 *     <li>Gli endpoint operativi Autista ({@code /api/v1/driver/**}) richiedono un JWT valido con
 *         ruolo {@code DRIVER}, verificato prima del filtro standard tramite {@link JwtAuthenticationFilter}.</li>
 *     <li>I dispatcher {@code ASYNC} ed {@code ERROR} restano aperti per non interrompere gli stream SSE
 *         e per permettere a Spring di restituire i veri codici 400/404 invece di mascherarli in 401.</li>
 * </ul>
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
                // CSRF non necessario: l'autenticazione usa header Authorization Bearer, non cookie browser
                .csrf(AbstractHttpConfigurer::disable)
                // Nessuna HttpSession lato server: ogni richiesta autenticata porta il proprio JWT
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // Consente il rendering in iframe sulla stessa origine (necessario per la console H2 in dev)
                .headers(headers -> headers.frameOptions(HeadersConfigurer.FrameOptionsConfig::sameOrigin))
                // Risponde con 401 puro invece del redirect HTML a una pagina di login
                .exceptionHandling(ex -> ex.authenticationEntryPoint(
                        new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .authorizeHttpRequests(auth -> auth
                        // Necessario per il ciclo di vita asincrono di SseEmitter e il forwarding verso /error
                        .dispatcherTypeMatchers(DispatcherType.ASYNC, DispatcherType.ERROR).permitAll()
                        .requestMatchers("/error", "/favicon.ico").permitAll()
                        .requestMatchers("/api/v1/auth/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/transit/**").permitAll()
                        // Include /actuator/health/** per eventuali probe Kubernetes/Azure (liveness/readiness)
                        .requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info").permitAll()
                        .requestMatchers("/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**").permitAll()
                        .requestMatchers("/h2-console/**").permitAll()
                        .requestMatchers("/api/v1/driver/**").hasRole("DRIVER")
                        // Deny-by-default su qualsiasi rotta non esplicitamente dichiarata pubblica
                        .anyRequest().authenticated())
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .build();
    }

    /** Codificatore BCrypt con salt casuale per verificare e generare gli hash delle password autista. */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
