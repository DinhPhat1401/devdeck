package dev.devdeck.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import dev.devdeck.connection.DeviceCredentialStore;
import org.springframework.context.annotation.*;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.web.cors.*;
import org.springframework.web.filter.OncePerRequestFilter;

@Configuration
class DeviceSecurity {
    @Bean
    @Order(1)
    SecurityFilterChain deviceApi(HttpSecurity http, ObjectMapper mapper, DeviceCredentialStore credentials,
                                 @Value("${devdeck.device-token:}") String token) throws Exception {
        if (!token.isEmpty() && (token.isBlank() || token.length() < 32))
            throw new IllegalArgumentException("Device credential must contain at least 32 characters");
        var filter = new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                    FilterChain chain) throws IOException, ServletException {
                String header = request.getHeader("Authorization");
                String deviceId = credentials.authenticate(header);
                if (deviceId == null) {
                    response.setHeader("WWW-Authenticate", "Bearer");
                    response.setStatus(401);
                    response.setContentType("application/json");
                    mapper.writeValue(response.getOutputStream(), ApiResponse.failure(401, "Device credential required", List.of()));
                    return;
                }
                var context = SecurityContextHolder.createEmptyContext();
                context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(deviceId, null, List.of()));
                SecurityContextHolder.setContext(context);
                chain.doFilter(request, response);
            }
        };
        var origins = new CorsConfiguration();
        origins.setAllowedOrigins(List.of("http://127.0.0.1:5173", "http://localhost:5173"));
        origins.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE"));
        origins.setAllowedHeaders(List.of("Authorization", "Content-Type", "Idempotency-Key"));
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", origins);
        return http.securityMatcher("/api/v1/apps", "/api/v1/apps/**", "/api/v1/system/**",
                        "/api/v1/audio", "/api/v1/audio/**", "/api/v1/displays", "/api/v1/displays/**",
                        "/api/v1/microphone", "/api/v1/microphone/**", "/api/v1/performance", "/api/v1/performance/**",
                        "/api/v1/media", "/api/v1/media/**", "/api/v1/controls/**", "/api/v1/connection/**",
                        "/api/v1/pairing/devices", "/api/v1/pairing/devices/**", "/api/v1/commands/**",
                        "/api/v1/macros", "/api/v1/macros/**", "/api/v1/executions", "/api/v1/executions/**",
                        "/api/v1/workspaces", "/api/v1/workspaces/**", "/api/v1/processes", "/api/v1/processes/**", "/api/v1/dashboard")
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(csrf -> csrf.disable())
                .cors(cors -> cors.configurationSource(source))
                .addFilterBefore(filter, AnonymousAuthenticationFilter.class)
                .authorizeHttpRequests(auth -> auth.anyRequest().authenticated()).build();
    }
}

