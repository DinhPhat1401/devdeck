package dev.devdeck.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.*;
import java.util.List;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Order(org.springframework.core.Ordered.HIGHEST_PRECEDENCE)
class ApiPayloadLimit extends OncePerRequestFilter {
    private final ObjectMapper mapper;
    ApiPayloadLimit(ObjectMapper mapper) { this.mapper = mapper; }
    @Override protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain) throws IOException, ServletException {
        response.setHeader("Cache-Control", "no-store");
        if (!request.getRequestURI().startsWith("/api/v1/") || List.of("GET", "HEAD", "OPTIONS").contains(request.getMethod())) { chain.doFilter(request, response); return; }
        byte[] bytes = request.getContentLengthLong() > 65536 ? null : request.getInputStream().readNBytes(65537);
        if (bytes == null || bytes.length > 65536) {
            response.setStatus(413); response.setContentType("application/json");
            mapper.writeValue(response.getOutputStream(), ApiResponse.failure(413, "Request payload exceeds 64 KiB", List.of())); return;
        }
        chain.doFilter(new HttpServletRequestWrapper(request) {
            @Override public ServletInputStream getInputStream() {
                var input = new ByteArrayInputStream(bytes);
                return new ServletInputStream() {
                    @Override public int read() { return input.read(); }
                    @Override public boolean isFinished() { return input.available() == 0; }
                    @Override public boolean isReady() { return true; }
                    @Override public void setReadListener(ReadListener listener) { throw new UnsupportedOperationException("Synchronous JSON body only"); }
                };
            }
            @Override public BufferedReader getReader() { return new BufferedReader(new InputStreamReader(getInputStream(), java.nio.charset.StandardCharsets.UTF_8)); }
        }, response);
    }
}
