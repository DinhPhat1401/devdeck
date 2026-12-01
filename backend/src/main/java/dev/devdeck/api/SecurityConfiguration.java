package dev.devdeck.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
public class SecurityConfiguration {
    @Bean
    SecurityFilterChain security(HttpSecurity http, ObjectMapper mapper) throws Exception {
        var origins = new CorsConfiguration();
        origins.setAllowedOrigins(List.of("http://127.0.0.1:5173", "http://localhost:5173"));
        origins.setAllowedMethods(List.of("GET"));
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/v1/health", origins);
        return http.cors(cors -> cors.configurationSource(source))
                .csrf(csrf -> csrf.ignoringRequestMatchers(request ->
                        HttpMethod.POST.matches(request.getMethod())
                                && request.getRequestURI().endsWith("/api/v1/pairing/exchange")))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET, "/api/v1/health", "/actuator/health").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/pairing/exchange").permitAll()
                        .anyRequest().denyAll())
                .exceptionHandling(errors -> errors
                        .accessDeniedHandler((req, res, ex) -> forbidden(res, mapper))
                        .authenticationEntryPoint((req, res, ex) -> forbidden(res, mapper)))
                .build();
    }

    private void forbidden(HttpServletResponse response, ObjectMapper mapper) throws IOException {
        response.setStatus(403);
        response.setContentType("application/json");
        mapper.writeValue(response.getOutputStream(), ApiResponse.failure(403, "Access denied", List.of()));
    }
}
