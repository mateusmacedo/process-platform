package dev.processplatform.process.adapters.out.persistence;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.process.graph.domain.model.ActivityCategory;
import dev.processplatform.process.graph.domain.model.ActivityField;
import dev.processplatform.process.graph.domain.model.ActivityRef;
import dev.processplatform.process.graph.domain.model.ActivityType;
import dev.processplatform.process.graph.domain.model.ItemField;

/**
 * Uma entrada do catálogo como a porta {@code ActivityTypes} da lib a lê: os
 * campos da entrada e da saída saem do esquema no recorte do ADR 0035 (texto,
 * data, lista fechada, número e verdadeiro ou falso), com título e exigência, e
 * os códigos de falha, da lista dela.
 */
final class ActivityShapes {

  private static final String TEXT = "string";
  private static final String DATE = "date";

  private ActivityShapes() {
  }

  static ActivityType of(JsonNode entry) {
    ActivityRef ref = new ActivityRef(entry.path("name").asText(),
        entry.path("version").asInt());
    ActivityCategory category = ActivityCategory
        .fromValue(entry.path("category").asText())
        .orElseThrow(() -> new IllegalStateException(
            "valor desconhecido em category na atividade " + ref.text()));
    return new ActivityType(ref, entry.path("title").asText(), category,
        entry.path("connectionType").asText(),
        fieldsOf(ref, entry.path("input")),
        fieldsOf(ref, entry.path("output")),
        textsOf(entry.path("failureCodes")), isGuidedByOperation(entry));
  }

  /**
   * WHY: um valor desconhecido em {@code contract} impede a partida, porque
   * tratá-lo como ausente faria a atividade perder os campos em silêncio.
   */
  static boolean isGuidedByOperation(JsonNode entry) {
    JsonNode contract = entry.path("contract");
    if (contract.isMissingNode()) {
      return false;
    }
    if (ActivityType.OPERATION_CONTRACT.equals(contract.asText())) {
      return true;
    }
    throw new IllegalStateException(
        "valor desconhecido em contract na atividade "
            + entry.path("name").asText());
  }

  private static List<ItemField> fieldsOf(ActivityRef ref,
      JsonNode schema) {
    Set<String> required = new HashSet<>();
    for (JsonNode name : schema.path("required")) {
      required.add(name.asText());
    }
    List<ItemField> fields = new ArrayList<>();
    for (Map.Entry<String, JsonNode> property : schema.path("properties")
        .properties()) {
      fields.add(fieldOf(ref, property.getKey(), property.getValue(),
          required.contains(property.getKey())));
    }
    return fields;
  }

  private static ActivityField fieldOf(ActivityRef ref, String name,
      JsonNode property, boolean required) {
    String title = property.path("title").asText();
    String type = property.path("type").asText();
    if (TEXT.equals(type) && property.has("enum")) {
      return ActivityField.choice(name, title, required,
          textsOf(property.path("enum")));
    }
    return ActivityField.of(name, title, typeOf(ref, name, type, property),
        required);
  }

  /** Os textos da lista, nenhum quando a entrada não a traz. */
  static List<String> textsOf(JsonNode values) {
    List<String> texts = new ArrayList<>();
    for (JsonNode value : values) {
      texts.add(value.asText());
    }
    return texts;
  }

  private static ActivityField.Type typeOf(ActivityRef ref, String name,
      String type, JsonNode property) {
    return switch (type) {
      case "number" -> ActivityField.Type.NUMBER;
      case "boolean" -> ActivityField.Type.BOOLEAN;
      case TEXT -> DATE.equals(property.path("format").asText())
          ? ActivityField.Type.DATE
          : ActivityField.Type.TEXT;
      default -> throw new IllegalStateException("o campo " + name
          + " da atividade " + ref.text()
          + " tem um tipo fora do recorte do catálogo: " + type);
    };
  }
}
