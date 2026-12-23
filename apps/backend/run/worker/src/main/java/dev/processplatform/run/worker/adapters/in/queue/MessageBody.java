package dev.processplatform.run.worker.adapters.in.queue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.process.graph.domain.model.FileReference;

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
   * valor que o campo recusa), no campo de lista, a lista de textos e números
   * ou, no grupo, a lista das linhas, cada uma com texto, número, verdadeiro
   * ou falso pelo id do subcampo (ADR 0041), ou, no de arquivo, a referência
   * que o {@code task} montou (ADR 0053), como o interpretador os lê.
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
      return value.path(0).isObject()
          ? rowsOf(field, value)
          : itemsOf(field, value);
    }
    if (value.isObject()) {
      return fileOf(field, value);
    }
    return itemOf(field, value);
  }

  private static Map<String, Object> fileOf(String field, JsonNode value) {
    Map<String, Object> members = new LinkedHashMap<>();
    value.properties().forEach(member -> members.put(member.getKey(),
        itemOf(field, member.getValue())));
    return FileReference.of(members).map(FileReference::toValue)
        .orElseThrow(() -> new MalformedMessage(
            "O campo " + field + " não traz a referência de um arquivo"));
  }

  private static List<Object> rowsOf(String field, JsonNode rows) {
    List<Object> read = new ArrayList<>();
    for (JsonNode row : rows) {
      if (!row.isObject()) {
        throw new MalformedMessage("O campo " + field
            + " mistura linhas de um grupo com outros valores");
      }
      Map<String, Object> cells = new LinkedHashMap<>();
      row.properties().forEach(cell -> cells.put(cell.getKey(),
          cellOf(field, cell.getValue())));
      read.add(cells);
    }
    return read;
  }

  private static Object cellOf(String field, JsonNode value) {
    return value.isBoolean() ? value.asBoolean() : itemOf(field, value);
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
        + " não é texto, número, verdadeiro ou falso, lista de textos e"
        + " números, linhas de um grupo nem referência de arquivo");
  }
}
