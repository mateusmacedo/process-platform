package dev.processplatform.task.adapters.in.rest;

import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * O objeto JSON que o serviço guarda e devolve sem ler: o corpo dos fatos no
 * histórico da tarefa, devolvido com os mesmos campos e valores gravados.
 *
 * <p>
 * WHY: o número com casas decimais é lido como {@code BigDecimal}, para o
 * valor da decisão voltar com os dígitos gravados, e não arredondado num
 * {@code double}.
 */
final class RawJson {

  private static final ObjectMapper JSON = new ObjectMapper()
      .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
  private static final TypeReference<Map<String, Object>> OBJECT = new TypeReference<>() {
  };

  private RawJson() {
  }

  static Map<String, Object> object(String text) {
    try {
      return JSON.readValue(text, OBJECT);
    } catch (JsonProcessingException unreadable) {
      throw new IllegalStateException("JSON gravado ilegível", unreadable);
    }
  }
}
