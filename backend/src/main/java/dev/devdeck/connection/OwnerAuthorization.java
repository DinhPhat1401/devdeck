package dev.devdeck.connection;

import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** Network location and controller credentials never confer owner authority. */
@Component
class OwnerAuthorization {
    private final String token;
    private final int port;
    OwnerAuthorization(@Value("${DEVDECK_OPERATOR_TOKEN:}") String token, @Value("${server.port:10000}") int port) {
        this.token = token; this.port = port;
    }
    void require(HttpServletRequest request) {
        String supplied = java.util.Objects.toString(request.getHeader("Authorization"), "");
        if (token.length() < 32 || request.getLocalPort() != port || !"127.0.0.1".equals(request.getLocalAddr())
                || !"127.0.0.1".equals(request.getRemoteAddr()) || request.getHeader("Origin") != null
                || !MessageDigest.isEqual(("Bearer " + token).getBytes(StandardCharsets.UTF_8), supplied.getBytes(StandardCharsets.UTF_8)))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Windows owner authorization required");
    }
}
