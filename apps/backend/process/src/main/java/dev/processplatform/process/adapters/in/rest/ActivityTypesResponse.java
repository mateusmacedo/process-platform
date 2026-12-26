package dev.processplatform.process.adapters.in.rest;

import static dev.processplatform.process.graph.domain.model.ActivityType.OPERATION_CONTRACT;

import java.util.List;
import java.util.Map;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import com.fasterxml.jackson.annotation.JsonInclude;

import dev.processplatform.process.core.domain.model.ActivityType;
import dev.processplatform.process.core.domain.model.EmbeddedInterface;

/**
 * O catálogo das atividades automáticas, com os campos de cada entrada de
 * {@code packages/contracts/activities} (ADR 0044): uma entrada por versão. E
 * as interfaces embutidas da plataforma, com cada atividade como operação.
 *
 * <p>
 * NOTE: {@code input} e {@code output} são os esquemas do recorte do ADR 0035,
 * como estão no catálogo. A interface das mensagens vem sem operações: as dela
 * são do processo, uma por mensagem declarada. {@code contract} é
 * {@code operation} na atividade cujos campos vêm da operação do bloco, que não
 * é operação embutida, e nulo nas demais.
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record ActivityTypesResponse(List<Item> items,
    List<ServiceInterface> interfaces) {

  public record Item(String name, int version, String title,
      String description, String category, String connectionType,
      String profile, boolean safeToRepeat, int timeoutSeconds,
      int heartbeatSeconds, Retry retry, Map<String, Object> input,
      Map<String, Object> output, @Schema(nullable = true) String contract) {
  }

  public record Retry(int initialIntervalSeconds, double backoffCoefficient,
      int maximumIntervalSeconds, int maximumAttempts) {
  }

  public record ServiceInterface(String id, String name,
      List<ServiceOperation> operations) {
  }

  /**
   * NOTE: {@code id} é o valor do {@code operationRef} e, na operação de uma
   * atividade, também o do {@code activityType}; {@code errors} são os códigos
   * de falha.
   */
  public record ServiceOperation(String id, String name,
      Map<String, Object> input, Map<String, Object> output,
      List<String> errors) {
  }

  static ActivityTypesResponse of(List<ActivityType> types) {
    return new ActivityTypesResponse(
        types.stream().map(ActivityTypesResponse::item).toList(),
        EmbeddedInterface.of(types).stream()
            .map(ActivityTypesResponse::serviceInterface).toList());
  }

  private static ServiceInterface serviceInterface(
      EmbeddedInterface embedded) {
    return new ServiceInterface(embedded.id(), embedded.name(),
        embedded.operations().stream()
            .map(operation -> new ServiceOperation(operation.id(),
                operation.name(), operation.input(), operation.output(),
                operation.errors()))
            .toList());
  }

  private static Item item(ActivityType type) {
    ActivityType.Retry retry = type.retry();
    return new Item(type.name(), type.version(), type.title(),
        type.description(), type.category().value(),
        type.connectionType().value(), type.profile(), type.safeToRepeat(),
        type.timeoutSeconds(), type.heartbeatSeconds(),
        new Retry(retry.initialIntervalSeconds(), retry.backoffCoefficient(),
            retry.maximumIntervalSeconds(), retry.maximumAttempts()),
        type.input(), type.output(), contractOf(type));
  }

  private static String contractOf(ActivityType type) {
    return type.guidedByOperation() ? OPERATION_CONTRACT : null;
  }
}
