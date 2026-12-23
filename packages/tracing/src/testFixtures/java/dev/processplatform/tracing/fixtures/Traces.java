package dev.processplatform.tracing.fixtures;

import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Map;

/** O contexto de trace que o teste de uma API envia, como o BFF envia. */
public final class Traces {

  public static final String PARENT_ID = "b7ad6b7169203331";

  private static final SecureRandom RANDOM = new SecureRandom();

  private Traces() {
  }

  public static String newTraceId() {
    byte[] bytes = new byte[16];
    RANDOM.nextBytes(bytes);
    return HexFormat.of().formatHex(bytes);
  }

  public static String traceparent(String traceId, String flags) {
    return "00-" + traceId + "-" + PARENT_ID + "-" + flags;
  }

  /** O trace ligado, com o envio ao Collector do endereço dado. */
  public static Map<String, String> sentTo(String collectorUrl) {
    return Map.of("OTEL_EXPORTER_OTLP_ENDPOINT", collectorUrl,
        "quarkus.otel.bsp.schedule.delay", "100ms");
  }
}
