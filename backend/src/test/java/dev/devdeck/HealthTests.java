package dev.devdeck;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "devdeck.apps-file=${java.io.tmpdir}/devdeck-health-${random.uuid}/apps.json",
        "devdeck.devices-file=${java.io.tmpdir}/devdeck-health-${random.uuid}/paired-devices.json",
        "devdeck.server-id-file=${java.io.tmpdir}/devdeck-health-${random.uuid}/server-id"
})
@AutoConfigureMockMvc
class HealthTests {
    @Autowired MockMvc mvc;

    @Test void healthHasStandardEnvelope() throws Exception {
        mvc.perform(get("/api/v1/health")).andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true)).andExpect(jsonPath("$.data.status").value("UP"))
                .andExpect(jsonPath("$.message").isString()).andExpect(jsonPath("$.errors").isEmpty())
                .andExpect(jsonPath("$.httpStatus").value(200));
    }

    @Test void otherEndpointsAreClosed() throws Exception {
        mvc.perform(get("/actuator/env")).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false)).andExpect(jsonPath("$.httpStatus").value(403));
    }

    @Test void disallowsUntrustedBrowserOrigins() throws Exception {
        mvc.perform(get("/api/v1/health").header("Origin", "https://example.invalid"))
                .andExpect(status().isForbidden());
    }
}
