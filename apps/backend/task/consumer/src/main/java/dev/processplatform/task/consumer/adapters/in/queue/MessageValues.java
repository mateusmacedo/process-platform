package dev.processplatform.task.consumer.adapters.in.queue;

import java.util.function.Function;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Os campos de uma mensagem do {@code packages/contracts} como o consumidor os
 * lê: o campo que falta ou vem com outro tipo recusa a mensagem inteira, que
 * volta à fila e, esgotadas as entregas, vai para a DLQ.
 */
final class MessageValues {

  private MessageValues() {
  }

  static String text(JsonNode node, String field) {
    JsonNode value = node.path(field);
    if (!value.isTextual() || value.textValue().isBlank()) {
      throw new IllegalArgumentException(
          "a mensagem não traz o texto " + field);
    }
    return value.textValue();
  }

  static long whole(JsonNode node, String field) {
    JsonNode value = node.path(field);
    if (!value.canConvertToExactIntegral() || !value.canConvertToLong()) {
      throw new IllegalArgumentException(
          "a mensagem não traz o número inteiro " + field);
    }
    return value.longValue();
  }

  static JsonNode object(JsonNode node, String field) {
    JsonNode value = node.path(field);
    if (!value.isObject()) {
      throw new IllegalArgumentException(
          "a mensagem não traz o objeto " + field);
    }
    return value;
  }

  /** O valor do enum do núcleo com o nome que o esquema usa. */
  static <E extends Enum<E>> E named(E[] values, Function<E, String> nameOf,
      String name) {
    for (E value : values) {
      if (nameOf.apply(value).equals(name)) {
        return value;
      }
    }
    throw new IllegalArgumentException("valor desconhecido: " + name);
  }
}
