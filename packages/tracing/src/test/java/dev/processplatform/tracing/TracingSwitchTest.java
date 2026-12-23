package dev.processplatform.tracing;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.smallrye.config.PropertiesConfigSource;
import io.smallrye.config.SmallRyeConfigBuilder;
import java.util.Map;
import org.junit.jupiter.api.Test;

class TracingSwitchTest {

  private static final String DISABLED = "quarkus.otel.sdk.disabled";

  @Test
  void turnsTheSdkOffWithoutTheCollectorAddress() {
    assertEquals(true, disabled(Map.of()));
  }

  @Test
  void turnsTheSdkOffWhenTheCollectorAddressIsEmpty() {
    assertEquals(true, disabled(Map.of("OTEL_EXPORTER_OTLP_ENDPOINT", "")));
  }

  @Test
  void turnsTheSdkOnWithTheCollectorAddress() {
    assertEquals(false, disabled(
        Map.of("OTEL_EXPORTER_OTLP_ENDPOINT", "http://collector:4318")));
  }

  @Test
  void letsTheEnvironmentTurnTheSdkOff() {
    assertEquals(true, disabled(
        Map.of("OTEL_EXPORTER_OTLP_ENDPOINT", "http://collector:4318",
            DISABLED, "true")));
  }

  private static boolean disabled(Map<String, String> environment) {
    return new SmallRyeConfigBuilder().addDefaultInterceptors()
        .withSources(new PropertiesConfigSource(
            Map.of("quarkus.otel.exporter.otlp.endpoint",
                "${OTEL_EXPORTER_OTLP_ENDPOINT:}"),
            "lib", 100))
        .withSources(
            new PropertiesConfigSource(environment, "environment", 300))
        .withSources(new TracingSwitch()).build()
        .getValue(DISABLED, Boolean.class);
  }
}
