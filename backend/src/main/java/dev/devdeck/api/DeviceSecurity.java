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
    static final class RequestBudgets {
        private final java.util.Map<String, Integer> counts = new java.util.HashMap<>();
        private long minute;
        synchronized boolean accept(String device, boolean write) {
            long current = System.nanoTime() / java.util.concurrent.TimeUnit.MINUTES.toNanos(1);
            if (current != minute) { counts.clear(); minute = current; }
            String key = device + (write ? ":write" : ":read");
            if (counts.size() >= 2048 && !counts.containsKey(key)) return false;
            int requests = counts.getOrDefault(key, 0);
            if (requests >= (write ? 120 : 900)) return false;
            counts.put(key, requests + 1);
            return true;
        }
    }

    @Bean
    @Order(1)
    SecurityFilterChain deviceApi(HttpSecurity http, ObjectMapper mapper, DeviceCredentialStore credentials,
                                 @Value("${devdeck.device-token:}") String token, @Value("${devdeck.production:false}") boolean production) throws Exception {
        if (!token.isEmpty() && (token.isBlank() || token.length() < 32))
            throw new IllegalArgumentException("Device credential must contain at least 32 characters");
        var limits = new RequestBudgets();
        var filter = new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                    FilterChain chain) throws IOException, ServletException {
                if ("cross-site".equals(request.getHeader("Sec-Fetch-Site"))) {
                    response.setStatus(403);
                    response.setContentType("application/json");
                    mapper.writeValue(response.getOutputStream(), ApiResponse.failure(403, "Origin denied", List.of()));
                    return;
                }
                String header = request.getHeader("Authorization");
                String deviceId = credentials.authenticate(header);
                if (deviceId == null) {
                    response.setHeader("WWW-Authenticate", "Bearer");
                    response.setStatus(401);
                    response.setContentType("application/json");
                    mapper.writeValue(response.getOutputStream(), ApiResponse.failure(401, "Device credential required", List.of()));
                    return;
                }
                boolean write = !"GET".equals(request.getMethod());
                if (!limits.accept(deviceId, write)) {
                    response.setStatus(429);
                    response.setHeader("Retry-After", "60");
                    response.setContentType("application/json");
                    mapper.writeValue(response.getOutputStream(), ApiResponse.failure(429, "Request rate exceeded", List.of()));
                    return;
                }
                                var profile = credentials.profile(deviceId);
                boolean legacyOnWrongListener = credentials.localOnly(deviceId) && (!"127.0.0.1".equals(request.getRemoteAddr()) || request.isSecure());
                if (production && !credentials.localOnly(deviceId) && !request.isSecure() || legacyOnWrongListener || profile == null || !profile.permits(request.getMethod(), request.getRequestURI())) {
                    response.setStatus(403); response.setContentType("application/json");
                    mapper.writeValue(response.getOutputStream(), ApiResponse.failure(403, "Permission denied", List.of())); return;
                }
                response.setHeader("Cache-Control", "no-store");
                request.setAttribute("devdeck.accessExpiry", credentials.accessExpiry(header));
                var context = SecurityContextHolder.createEmptyContext();
                context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(deviceId, null, List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_" + profile.name()))));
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
                        "/api/v1/pairing/self/revoke", "/api/v1/pairing/devices", "/api/v1/pairing/devices/**", "/api/v1/commands/**",
                        "/api/v1/macros", "/api/v1/macros/**", "/api/v1/executions", "/api/v1/executions/**",
                        "/api/v1/workspaces", "/api/v1/workspaces/**", "/api/v1/processes", "/api/v1/processes/**", "/api/v1/dashboard")
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(csrf -> csrf.disable())
                .cors(cors -> cors.configurationSource(source))
                .addFilterBefore(filter, AnonymousAuthenticationFilter.class)
                .authorizeHttpRequests(auth -> auth
                        // Only the container's completion dispatch for a previously authenticated SSE request.
                        .requestMatchers(request -> request.getDispatcherType() == DispatcherType.ASYNC
                                && "GET".equals(request.getMethod())
                                && "/api/v1/system/events".equals(request.getRequestURI())
                                && Boolean.TRUE.equals(request.getAttribute(
                                    dev.devdeck.system.TelemetryEvents.AUTHENTICATED_STREAM_ATTRIBUTE))).permitAll()
                        .anyRequest().authenticated()).build();
    }
}
