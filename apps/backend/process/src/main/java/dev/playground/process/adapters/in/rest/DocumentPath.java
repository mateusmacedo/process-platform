package dev.playground.process.adapters.in.rest;

import com.fasterxml.jackson.databind.JsonNode;
import dev.playground.process.core.ProcessError;

/**
 * Onde se está no documento do painel enquanto ele é lido, para a recusa
 * dizer o trecho que não tem o formato esperado ({@code graph.nodes[2].data}).
 */
record DocumentPath(String value) {

  static final DocumentPath ROOT = new DocumentPath("documento");

  DocumentPath member(String name) {
    return new DocumentPath(this == ROOT ? name : value + "." + name);
  }

  DocumentPath item(int index) {
    return new DocumentPath(value + "[" + index + "]");
  }

  ProcessError refusal() {
    return ProcessError.invalidInput(
        "O documento do processo não tem o formato esperado em " + value
            + ".");
  }

  JsonNode object(JsonNode node) {
    if (node == null || !node.isObject()) {
      throw refusal();
    }
    return node;
  }

  JsonNode array(JsonNode node) {
    if (node == null || !node.isArray()) {
      throw refusal();
    }
    return node;
  }

  String text(JsonNode node) {
    if (node == null || !node.isTextual()) {
      throw refusal();
    }
    return node.textValue();
  }

  /** Texto que pode faltar: ausente ou {@code null} vira {@code null}. */
  String optionalText(JsonNode node) {
    return isAbsent(node) ? null : text(node);
  }

  double number(JsonNode node) {
    if (node == null || !node.isNumber()) {
      throw refusal();
    }
    return node.doubleValue();
  }

  Double optionalNumber(JsonNode node) {
    return isAbsent(node) ? null : number(node);
  }

  boolean bool(JsonNode node) {
    if (node == null || !node.isBoolean()) {
      throw refusal();
    }
    return node.booleanValue();
  }

  int integer(JsonNode node) {
    if (node == null || !node.canConvertToInt() || !node.isIntegralNumber()) {
      throw refusal();
    }
    return node.intValue();
  }

  static boolean isAbsent(JsonNode node) {
    return node == null || node.isNull() || node.isMissingNode();
  }
}
