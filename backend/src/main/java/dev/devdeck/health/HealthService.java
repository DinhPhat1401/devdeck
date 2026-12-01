package dev.devdeck.health;

import org.springframework.stereotype.Service;

@Service
public class HealthService {
    public record Health(String status) {}

    public Health health() {
        return new Health("UP");
    }
}
