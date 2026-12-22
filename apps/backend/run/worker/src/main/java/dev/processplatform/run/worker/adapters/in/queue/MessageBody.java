package dev.processplatform.run.worker.adapters.in.queue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Leitura dos campos do corpo de uma mensagem da fila, no formato do esquema
 * em {@code packages/contracts}, que o publicador já validou; o campo que
 * falta ou vem no tipo errado recusa com {@link MalformedMessage}, e a
 * mensagem fica na fila até a DLQ.
 */
final class MessageBody {

  private final JsonNode body;

  MessageBody(JsonNode body) {
    this.body = body;
  }

  String text(String field) {
    JsonNode node = body.path(field);
    if (!node.isTextual() || node.asText().isBlank()) {
      throw new MalformedMessage("Falta o texto " + field + " no corpo");
    }
    return node.asText();
  }

  Optional<String> optionalText(String field) {
    JsonNode node = body.path(field);
    if (node.isMissingNode() || node.isNull()) {
      return Optional.empty();
    }
    return Optional.of(text(field));
  }

  /** O objeto aninhado do campo, ou vazio sem ele. */
  Optional<MessageBody> object(String field) {
    JsonNode node = body.path(field);
    if (node.isMissingNode() || node.isNull()) {
      return Optional.empty();
    }
    if (!node.isObject()) {
      throw new MalformedMessage("O campo " + field + " não é um objeto");
    }
    return Optional.of(new MessageBody(node));
  }

  int integer(String field) {
    JsonNode node = body.path(field);
    if (!node.isInt()) {
      throw new MalformedMessage("Falta o inteiro " + field + " no corpo");
    }
    return node.asInt();
  }

  List<String> texts(String field) {
    JsonNode node = body.path(field);
    if (node.isMissingNode()) {
      return List.of();
    }
    if (!node.isArray()) {
      throw new MalformedMessage("O campo " + field + " não é uma lista");
    }
    List<String> texts = new ArrayList<>();
    for (JsonNode item : node) {
      if (!item.isTextual()) {
        throw new MalformedMessage("O campo " + field + " tem item sem texto");
      }
      texts.add(item.asText());
    }
    return texts;
  }

  /**
   * Os valores pelo id do campo: texto, número, verdadeiro ou falso, nulo (o
   * valor que o campo recusa) ou, no campo de lista, a lista de textos e
   * números, como o interpretador os lê.
   */
  Map<String, Object> values(String field) {
    JsonNode node = body.path(field);
    Map<String, Object> values = new LinkedHashMap<>();
    if (node.isMissingNode()) {
      return values;
    }
    if (!node.isObject()) {
      throw new MalformedMessage("O campo " + field + " não é um objeto");
    }
    node.properties().forEach(entry -> values.put(entry.getKey(),
        valueOf(entry.getKey(), entry.getValue())));
    return values;
  }

  private static Object valueOf(String field, JsonNode value) {
    if (value.isNull()) {
      return null;
    }
    if (value.isBoolean()) {
      return value.asBoolean();
    }
    if (value.isArray()) {
      return itemsOf(field, value);
    }
    return itemOf(field, value);
  }

  private static List<Object> itemsOf(String field, JsonNode items) {
    List<Object> read = new ArrayList<>();
    for (JsonNode item : items) {
      read.add(itemOf(field, item));
    }
    return read;
  }

  private static Object itemOf(String field, JsonNode value) {
    if (value.isTextual()) {
      return value.asText();
    }
    if (value.isNumber()) {
      return value.asDouble();
    }
    throw new MalformedMessage("O valor do campo " + field
        + " não é texto, número, verdadeiro ou falso nem lista de textos"
        + " e números");
  }
}
