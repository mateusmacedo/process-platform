package dev.playground.task.adapters.in.rest;

import com.fasterxml.jackson.databind.JsonNode;
import dev.playground.task.core.TaskError;
import dev.playground.task.core.domain.model.TaskDecision;
import dev.playground.task.core.domain.model.TaskDecision.Action;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/**
 * A decisão da pessoa na etapa: concluir ({@code complete}), escolher as
 * saídas ({@code choose}) ou acionar uma exceção presa à etapa
 * ({@code raise}), com os valores pelo id do campo e a nota.
 *
 * <p>
 * NOTE: cada valor é texto, número, booleano ou nulo (o nulo é um valor
 * recusado pelo campo, e não a falta dele); o número vira {@code BigDecimal},
 * como no {@code FieldsBody} do {@code board}. As regras que dependem da etapa
 * (a saída que existe, o campo obrigatório) são do núcleo.
 */
public record DecisionRequest(
    @NotNull @Pattern(regexp = "complete|choose|raise") @Schema(
        enumeration = {
            "complete", "choose", "raise"}) String action,
    @Schema(nullable = true) List<@NotBlank String> exits,
    @Schema(nullable = true) Map<String, JsonNode> values,
    @Schema(nullable = true) String note,
    @Schema(nullable = true) String exception) {

  TaskDecision toDecision() {
    return new TaskDecision(actionOf(action), exitsOrNone(),
        valuesOf(values), Optional.ofNullable(note),
        Optional.ofNullable(exception));
  }

  private List<String> exitsOrNone() {
    if (exits == null) {
      return List.of();
    }
    return exits;
  }

  private static Action actionOf(String action) {
    for (Action candidate : Action.values()) {
      if (candidate.value().equals(action)) {
        return candidate;
      }
    }
    throw TaskError.invalidInput("Ação de decisão desconhecida: " + action);
  }

  private static Map<String, Object> valuesOf(Map<String, JsonNode> values) {
    Map<String, Object> read = new LinkedHashMap<>();
    if (values == null) {
      return read;
    }
    for (Map.Entry<String, JsonNode> entry : values.entrySet()) {
      read.put(entry.getKey(), valueOf(entry.getKey(), entry.getValue()));
    }
    return read;
  }

  private static Object valueOf(String field, JsonNode value) {
    if (value == null || value.isNull()) {
      return null;
    }
    if (value.isTextual()) {
      return value.textValue();
    }
    if (value.isNumber()) {
      return value.decimalValue();
    }
    if (value.isBoolean()) {
      return value.booleanValue();
    }
    throw TaskError.invalidInput("O valor do campo " + field
        + " precisa ser texto, número, booleano ou nulo.");
  }
}
