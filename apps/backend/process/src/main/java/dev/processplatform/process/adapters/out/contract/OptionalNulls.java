package dev.processplatform.process.adapters.out.contract;

import java.util.Iterator;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * O {@code nullable: true} do OpenAPI 3.0, que não existe no JSON Schema: o
 * campo que aceita nulo deixa de ser obrigatório, e a marca sai do documento.
 */
final class OptionalNulls {

  private static final String NULLABLE = "nullable";
  private static final int MAX_HOPS = 20;

  private final JsonNode document;

  private OptionalNulls(JsonNode document) {
    this.document = document;
  }

  /** Muda o próprio documento. */
  static void applyTo(JsonNode document) {
    OptionalNulls nulls = new OptionalNulls(document);
    nulls.relax(document);
    dropMarks(document);
  }

  private void relax(JsonNode node) {
    if (node.path(SchemaParts.REQUIRED) instanceof ArrayNode names) {
      relax(names, node.path(SchemaParts.PROPERTIES));
    }
    node.forEach(this::relax);
  }

  private void relax(ArrayNode required, JsonNode properties) {
    Iterator<JsonNode> names = required.elements();
    while (names.hasNext()) {
      if (acceptsNull(properties.path(names.next().asText()))) {
        names.remove();
      }
    }
  }

  private boolean acceptsNull(JsonNode schema) {
    JsonNode found = schema;
    for (int hop = 0; hop < MAX_HOPS; hop++) {
      if (found.path(NULLABLE).asBoolean()) {
        return true;
      }
      String reference = found.path(SchemaParts.REF).asText();
      if (!SchemaParts.isLocal(reference)) {
        return false;
      }
      found = document.at(SchemaParts.pointerOf(reference));
    }
    return false;
  }

  /** NOTE: a propriedade chamada {@code nullable} é um esquema, e fica. */
  private static void dropMarks(JsonNode node) {
    if (node instanceof ObjectNode members
        && members.path(NULLABLE).isBoolean()) {
      members.remove(NULLABLE);
    }
    node.forEach(OptionalNulls::dropMarks);
  }
}
