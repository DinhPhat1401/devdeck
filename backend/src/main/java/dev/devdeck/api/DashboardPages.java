package dev.devdeck.api;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
@ConditionalOnProperty(name = "devdeck.web.enabled", havingValue = "true")
class DashboardPages {
    @GetMapping({"/", "/apps", "/monitor", "/control", "/workspace", "/media", "/settings", "/connection", "/macros", "/dashboard", "/diagnostics"})
    String dashboard() { return "forward:/index.html"; }
}
