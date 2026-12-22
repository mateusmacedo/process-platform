package dev.processplatform.process.adapters.in.rest;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;

import dev.processplatform.process.core.domain.model.ActivityType;

/**
 * O catálogo das atividades automáticas, com os campos de cada entrada de
 * {@code packages/contracts/activities} (ADR 0044): uma entrada por versão.
 *
 * <p>
 * NOTE: {@code input} e {@code output} são os esquemas do recorte do ADR 0035,
 * como estão no catálogo.
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record ActivityTypesResponse(List<Item> items) {

  public record Item(String name, int version, String title,
      String description, String category, String connectionType,
      String profile, boolean safeToRepeat, int timeoutSeconds,
      int heartbeatSeconds, Retry retry, Map<String, Object> input,
      Map<String, Object> output) {
  }

  public record Retry(int initialIntervalSeconds, double backoffCoefficient,
      int maximumIntervalSeconds, int maximumAttempts) {
  }

  static ActivityTypesResponse of(List<ActivityType> types) {
    return new ActivityTypesResponse(
        types.stream().map(ActivityTypesResponse::item).toList());
  }

  private static Item item(ActivityType type) {
    ActivityType.Retry retry = type.retry();
    return new Item(type.name(), type.version(), type.title(),
        type.description(), type.category().value(),
        type.connectionType().value(), type.profile(), type.safeToRepeat(),
        type.timeoutSeconds(), type.heartbeatSeconds(),
        new Retry(retry.initialIntervalSeconds(), retry.backoffCoefficient(),
            retry.maximumIntervalSeconds(), retry.maximumAttempts()),
        type.input(), type.output());
  }
}
