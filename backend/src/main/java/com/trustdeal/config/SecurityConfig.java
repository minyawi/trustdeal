package com.trustdeal.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;

/**
 * Sécurité configurable.
 *
 * - mode=none   : aucun auth (démo/dev local). Par défaut.
 * - mode=oauth2 : API protégée par JWT (OAuth2 Resource Server). 
 *                 Configurez spring.security.oauth2.resourceserver.jwt.issuer-uri
 *                 (ou jwk-set-uri) et envoyez Authorization: Bearer <token>.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Value("${trustdeal.security.mode:none}")
    private String mode;

    /**
     * Décodeur JWT par secret partagé (HS256) — utile pour Supabase (JWT secret).
     * Si non défini, Spring utilise issuer-uri / jwk-set-uri.
     */
    @Bean
    @ConditionalOnExpression("T(org.springframework.util.StringUtils).hasText('${trustdeal.security.jwt-secret:}')")
    public JwtDecoder jwtDecoder(@Value("${trustdeal.security.jwt-secret}") String secret) {
        SecretKeySpec key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        return NimbusJwtDecoder.withSecretKey(key).build();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http.csrf(csrf -> csrf.disable());
        http.cors(Customizer.withDefaults());
        http.headers(headers -> headers.frameOptions(frame -> frame.sameOrigin()));
        http.sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS));

        if ("oauth2".equalsIgnoreCase(mode)) {
            http.authorizeHttpRequests(auth -> auth
                    .requestMatchers("/actuator/health", "/actuator/info").permitAll()
                    .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                    .requestMatchers("/h2-console/**").denyAll()
                    .requestMatchers("/api/**").authenticated()
                    .anyRequest().permitAll()
            );
            http.oauth2ResourceServer(oauth2 -> oauth2.jwt(Customizer.withDefaults()));
        } else {
            http.authorizeHttpRequests(auth -> auth.anyRequest().permitAll());
        }

        return http.build();
    }
}
