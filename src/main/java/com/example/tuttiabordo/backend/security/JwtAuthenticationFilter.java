package com.example.tuttiabordo.backend.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * Filtro servlet stateless eseguito una volta per richiesta ({@link OncePerRequestFilter}):
 * intercetta l'header {@code Authorization: Bearer <jwt>}, valida il token via {@link JwtService}
 * e popola il {@link SecurityContextHolder} con il principal {@code AuthenticatedDriver}
 * e l'authority {@code ROLE_DRIVER}.
 * <p>
 * Nota di flusso: il filtro non respinge mai direttamente le richieste senza token o con token
 * non valido, ma delega la decisione finale alle regole di {@code SecurityConfig}; in questo modo
 * gli endpoint pubblici continuano a funzionare anche se il client invia un token scaduto.
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtService jwtService;

    public JwtAuthenticationFilter(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.startsWith(BEARER_PREFIX)) {
            String token = header.substring(BEARER_PREFIX.length()).trim();
            jwtService.parseToken(token).ifPresent(driver -> {
                // Il prefisso "ROLE_" è richiesto da Spring Security per combaciare con hasRole("DRIVER")
                UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                        driver,
                        null,
                        List.of(new SimpleGrantedAuthority("ROLE_" + driver.role())));
                SecurityContextHolder.getContext().setAuthentication(auth);
            });
        }
        // Prosegue sempre la catena dei filtri: sarà SecurityConfig a consentire o rispondere 401
        filterChain.doFilter(request, response);
    }
}
