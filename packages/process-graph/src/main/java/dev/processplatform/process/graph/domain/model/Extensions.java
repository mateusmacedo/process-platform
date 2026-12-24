package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Cópia imutável das extensões de um elemento.
 *
 * <p>
 * NOTE: {@code Map.copyOf} não serve: perde a ordem e recusa o valor nulo, que
 * o documento pode trazer.
 */
final class Extensions {

  private Extensions() {
  }

  static Map<String, Object> copy(Map<String, Object> extensions) {
    if (extensions == null) {
      return Map.of();
    }
    Map<String, Object> copy = new LinkedHashMap<>();
    extensions.forEach((name, value) -> copy.put(name, value(value)));
    return Collections.unmodifiableMap(copy);
  }

  private static Object value(Object value) {
    if (value instanceof Map<?, ?> members) {
      Map<String, Object> copy = new LinkedHashMap<>();
      members.forEach((name, item) -> copy.put((String) name, value(item)));
      return Collections.unmodifiableMap(copy);
    }
    if (value instanceof List<?> items) {
      List<Object> copy = new ArrayList<>();
      for (Object item : items) {
        copy.add(value(item));
      }
      return Collections.unmodifiableList(copy);
    }
    return value;
  }
}
