package dev.processplatform.process.cel;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.process.graph.domain.model.FileReference;

/**
 * Os arquivos de {@code packages/contracts/conformance}, copiados para o
 * classpath de teste pelo {@code build.gradle}. Uma lista do arquivo vira
 * {@link List}, e cada número, {@link Double}.
 */
final class ConformanceCases {

  private ConformanceCases() {
  }

  static JsonNode read(String file) {
    try (InputStream content = ConformanceCases.class
        .getResourceAsStream("/conformance/" + file)) {
      return new ObjectMapper().readTree(content);
    } catch (IOException e) {
      throw new IllegalStateException(e);
    }
  }

  static Map<String, Object> valuesOf(JsonNode values) {
    Map<String, Object> data = new HashMap<>();
    values.properties()
        .forEach(field -> data.put(field.getKey(), valueOf(field.getValue())));
    return data;
  }

  static List<String> textsOf(JsonNode items) {
    List<String> texts = new ArrayList<>();
    items.forEach(item -> texts.add(item.asText()));
    return texts;
  }

  private static Object valueOf(JsonNode value) {
    if (value.isArray()) {
      List<Object> items = new ArrayList<>();
      value.forEach(item -> items.add(valueOf(item)));
      return items;
    }
    if (value.isNumber()) {
      return value.doubleValue();
    }
    if (value.isObject()) {
      Map<String, Object> members = valuesOf(value);
      return FileReference.of(members).map(FileReference::toValue)
          .orElse(members);
    }
    if (value.isBoolean()) {
      return value.booleanValue();
    }
    return value.textValue();
  }
}
