package dev.devdeck.system;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class CapabilityRegistryTests {
 @Test void zeroIsRealWhileMissingRemainsUnavailable() {
  assertEquals("SUPPORTED",CapabilityRegistryService.metric("cpu",new Telemetry.Metric<Double>("available",0.0),Instant.now()).status());
  assertEquals("TEMPORARILY_UNAVAILABLE",CapabilityRegistryService.metric("cpu",new Telemetry.Metric<Double>("unavailable",null),Instant.now()).status());
 }
}
