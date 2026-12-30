package dev.processplatform.integration.adapters.in.rest;

import dev.processplatform.tracing.fixtures.FakeCollector;
import dev.processplatform.tracing.fixtures.Traces;
import io.opentelemetry.api.OpenTelemetry;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;
import java.util.Map;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.junit.jupiter.api.Test;

/** O que esta aplicação envia ao Collector pela rede sai limpo. */
@QuarkusTest
@TestProfile(TraceCleaningWiringTest.CollectedProfile.class)
class TraceCleaningWiringTest {

  @Inject
  OpenTelemetry telemetry;

  @ConfigProperty(name = "OTEL_EXPORTER_OTLP_ENDPOINT")
  String collectorUrl;

  @Test
  void sendsTheCollectorOnlyCleanSpans() {
    FakeCollector.assertReceivesOnlyCleanSpans(telemetry, collectorUrl);
  }

  /** Liga o tracing e aponta o envio para um Collector de mentira. */
  public static final class CollectedProfile implements QuarkusTestProfile {

    @Override
    public Map<String, String> getConfigOverrides() {
      return Traces.sentTo(FakeCollector.serve());
    }
  }
}
