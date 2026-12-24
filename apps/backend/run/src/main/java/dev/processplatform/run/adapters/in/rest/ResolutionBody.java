package dev.processplatform.run.adapters.in.rest;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.process.graph.domain.model.StepField;
import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.ResolutionKind;
import dev.processplatform.run.core.domain.model.ResolutionRequest;
import dev.processplatform.run.core.domain.model.TaskForm;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * A resolução que a pessoa pede para um incidente (ADR 0043): repetir a etapa
 * ({@code retry}), seguir sem os valores ({@code skip}), concluir com os
 * valores ({@code confirm}), reabrir com outro responsável
 * ({@code reassign}) ou registrar o efeito incerto como falha
 * ({@code fail}); a saída escolhida ({@code exit}, uma das
 * {@code choices} do incidente), os valores pelo id do campo, o responsável
 * da reatribuição e a observação.
 *
 * <p>
 * NOTE: cada valor é texto, número, booleano, nulo, uma lista de até
 * {@link TaskForm#MAX_LIST_ITEMS} textos e números ou, no grupo, até
 * {@link StepField#MAX_ROWS} linhas, cada uma um objeto com texto, número ou
 * booleano pelo id do subcampo (ADR 0041), como na decisão do {@code task};
 * o que depende da etapa (o campo obrigatório, o tipo de cada valor) é do
 * interpretador, no worker.
 */
public record ResolutionBody(
    @NotNull @Pattern(regexp = "retry|skip|confirm|reassign|fail") @Schema(
        enumeration = {
            "retry", "skip", "confirm",
            "reassign", "fail"}) String kind,
    @Schema(nullable = true) @Size(min = 1, max = 200) String exit,
    @Schema(nullable = true) Map<String, FieldValue> values,
    @Schema(nullable = true) @Valid ResolutionAssignee assignee,
    @Schema(nullable = true) @Size(max = 500) String note) {

  ResolutionRequest toRequest() {
    ResolutionKind resolution = ResolutionKind.fromValue(kind).orElseThrow();
    return new ResolutionRequest(resolution, Optional.ofNullable(exit),
        valuesOf(values),
        assignee == null ? Optional.empty() : assignee.toAssignee(),
        Optional.ofNullable(note));
  }

  private static Map<String, Object> valuesOf(
      Map<String, FieldValue> values) {
    Map<String, Object> read = new LinkedHashMap<>();
    if (values == null) {
      return read;
    }
    for (Map.Entry<String, FieldValue> entry : values.entrySet()) {
      FieldValue written = entry.getValue();
      JsonNode value = written == null ? null : written.json();
      read.put(entry.getKey(), valueOf(entry.getKey(), value));
    }
    return read;
  }

  private static Object valueOf(String field, JsonNode value) {
    if (value == null || value.isNull()) {
      return null;
    }
    if (value.isBoolean()) {
      return value.booleanValue();
    }
    if (value.isArray()) {
      return value.path(0).isObject()
          ? rowsOf(field, value)
          : itemsOf(field, value);
    }
    Object item = itemOf(value);
    if (item == null) {
      throw RunError.invalidInput("O valor do campo " + field
          + " precisa ser texto, número, booleano, nulo ou lista.");
    }
    return item;
  }

  private static List<Object> itemsOf(String field, JsonNode items) {
    if (items.size() > TaskForm.MAX_LIST_ITEMS) {
      throw RunError.invalidInput("A lista do campo " + field + " aceita até "
          + TaskForm.MAX_LIST_ITEMS + " itens.");
    }
    List<Object> read = new ArrayList<>();
    for (JsonNode item : items) {
      Object text = itemOf(item);
      if (text == null) {
        throw RunError.invalidInput("Cada item da lista do campo " + field
            + " precisa ser texto ou número.");
      }
      read.add(text);
    }
    return read;
  }

  private static List<Object> rowsOf(String field, JsonNode rows) {
    if (rows.size() > StepField.MAX_ROWS) {
      throw RunError.invalidInput("O grupo do campo " + field
          + " aceita até " + StepField.MAX_ROWS + " linhas.");
    }
    List<Object> read = new ArrayList<>();
    for (JsonNode row : rows) {
      if (!row.isObject() || row.isEmpty()
          || row.size() > StepField.MAX_GROUP_FIELDS) {
        throw RunError.invalidInput("Cada linha do campo " + field
            + " precisa ser um objeto de 1 a " + StepField.MAX_GROUP_FIELDS
            + " valores.");
      }
      read.add(rowOf(field, row));
    }
    return read;
  }

  private static Map<String, Object> rowOf(String field, JsonNode row) {
    Map<String, Object> read = new LinkedHashMap<>();
    for (Map.Entry<String, JsonNode> cell : row.properties()) {
      Object value = cell.getValue().isBoolean()
          ? cell.getValue().booleanValue()
          : itemOf(cell.getValue());
      if (value == null) {
        throw RunError.invalidInput("Cada valor das linhas do campo " + field
            + " precisa ser texto, número ou booleano.");
      }
      read.put(cell.getKey(), value);
    }
    return read;
  }

  /** O texto ou o número, ou {@code null} para outro tipo de valor. */
  private static Object itemOf(JsonNode value) {
    if (value.isTextual()) {
      return value.textValue();
    }
    if (value.isNumber()) {
      return value.doubleValue();
    }
    return null;
  }
}
