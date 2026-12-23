package dev.processplatform.tracing;

import io.smallrye.config.ConfigSourceContext;
import io.smallrye.config.ConfigSourceFactory;
import io.smallrye.config.ConfigValue;
import io.smallrye.config.PropertiesConfigSource;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.eclipse.microprofile.config.spi.ConfigSource;

/**
 * Desliga o SDK do OpenTelemetry quando não há endereço do Collector: com o
 * endereço vazio, a extensão enviaria para {@code localhost}.
 *
 * <p>
 * WHY: o valor sai nos dois sentidos, porque o Quarkus guarda como padrão o que
 * viu no build, quando não há endereço. O ordinal vence o
 * {@code application.properties} e perde para o ambiente.
 */
public class TracingSwitch implements ConfigSourceFactory {

  private static final String ENDPOINT = "quarkus.otel.exporter.otlp.endpoint";
  private static final String DISABLED = "quarkus.otel.sdk.disabled";
  private static final int BETWEEN_APPLICATION_AND_ENVIRONMENT = 275;

  @Override
  public Iterable<ConfigSource> getConfigSources(ConfigSourceContext context) {
    boolean disabled = isBlank(context.getValue(ENDPOINT));
    return List.of(new PropertiesConfigSource(
        Map.of(DISABLED, Boolean.toString(disabled)), "tracing-switch",
        BETWEEN_APPLICATION_AND_ENVIRONMENT));
  }

  private static boolean isBlank(ConfigValue endpoint) {
    return Optional.ofNullable(endpoint).map(ConfigValue::getValue)
        .filter(value -> !value.isBlank()).isEmpty();
  }
}
