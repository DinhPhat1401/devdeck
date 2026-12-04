package dev.devdeck.connection;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.servlet.ViewResolver;
import org.springframework.web.servlet.view.xslt.XsltView;
import org.springframework.web.servlet.view.xslt.XsltViewResolver;

@SpringBootTest
class AdvisoryViewConfigurationTests {
    @Autowired ApplicationContext context;
    @Autowired List<ViewResolver> resolvers;
    @MockitoBean dev.devdeck.control.WindowsAgentClient agent;

    @DynamicPropertySource static void files(DynamicPropertyRegistry registry) throws Exception {
        Path root = Files.createTempDirectory("devdeck-view-advisory-");
        for (String key : List.of("devices", "server-id", "pairing-state", "apps", "macro-state", "dashboard", "workspaces", "processes", "process-ownership", "lan-policy"))
            registry.add("devdeck." + key + "-file", () -> root.resolve(key + (key.equals("server-id") ? "" : ".json")).toString());
    }

    @Test void defaultApplicationDoesNotEnableXsltViewsOrResolvers() {
        assertTrue(context.getBeansOfType(XsltView.class).isEmpty());
        assertTrue(resolvers.stream().noneMatch(XsltViewResolver.class::isInstance));
    }
}
