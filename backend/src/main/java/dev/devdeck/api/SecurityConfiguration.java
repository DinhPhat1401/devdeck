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
    SecurityFilterChain security(HttpSecurity http, ObjectMapper mapper,
            @org.springframework.beans.factory.annotation.Value("${devdeck.web.enabled:false}") boolean web,
            @org.springframework.beans.factory.annotation.Value("${server.port:8080}") int port) throws Exception {
        var origins = new CorsConfiguration();
        origins.setAllowedOrigins(List.of("http://127.0.0.1:5173", "http://localhost:5173"));
        origins.setAllowedMethods(List.of("GET"));
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/v1/health", origins);
        return http.cors(cors -> cors.configurationSource(source))
                .csrf(csrf -> csrf.ignoringRequestMatchers(request ->
                        !HttpMethod.GET.matches(request.getMethod())
                                && (java.util.List.of("/api/v1/pairing/exchange", "/api/v1/pairing/claim", "/api/v1/pairing/refresh").contains(request.getRequestURI())
                                || request.getRequestURI().startsWith("/api/v1/local/"))))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/v1/local/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/health", "/actuator/health", "/api/v1/local/monitor").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/pairing/exchange", "/api/v1/pairing/claim", "/api/v1/pairing/refresh", "/api/v1/local/pair",
                                "/api/v1/local/shutdown", "/api/v1/local/monitor").permitAll()
                        .requestMatchers(request -> web && HttpMethod.GET.matches(request.getMethod())
                                && "127.0.0.1".equals(request.getLocalAddr()) && request.getLocalPort() == port
                                && (List.of("/", "/apps", "/monitor", "/control", "/workspace", "/media", "/settings",
                                        "/connection", "/macros", "/dashboard", "/diagnostics", "/index.html", "/favicon.ico")
                                        .contains(request.getRequestURI()) || request.getRequestURI().startsWith("/assets/"))).permitAll()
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
