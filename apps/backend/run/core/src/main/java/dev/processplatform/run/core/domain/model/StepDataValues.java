package dev.processplatform.run.core.domain.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.FileReference;

/**
 * Os valores que uma etapa deixou, conferidos e copiados em todos os níveis:
 * texto, número, verdadeiro e falso, arquivo, objeto com campos nomeados e
 * lista.
 *
 * <p>
 * NOTE: a lista é de valores simples, com {@code null} na posição do item sem
 * valor, ou de objetos, e nunca dos dois nem de outras listas, porque a
 * publicação não deixa desenhar lista dentro de lista (ADR 0041).
 */
final class StepDataValues {

  private static final String MEMBER = ".";

  private StepDataValues() {
  }

  static Map<String, Object> copyOf(Map<String, Object> values, String name) {
    Objects.requireNonNull(values, name);
    Map<String, Object> copy = new LinkedHashMap<>();
    for (Map.Entry<String, Object> entry : values.entrySet()) {
      Texts.require(entry.getKey(), "a chave do dado");
      copy.put(entry.getKey(), valueAt(entry.getKey(), entry.getValue()));
    }
    return Collections.unmodifiableMap(copy);
  }

  private static Object valueAt(String path, Object value) {
    Optional<FileReference> file = FileReference.of(value);
    if (file.isPresent()) {
      return file.get().toValue();
    }
    return switch (value) {
      case String text -> text;
      case Number number -> number;
      case Boolean flag -> flag;
      case List<?> items -> listAt(path, items);
      case Map<?, ?> members -> objectAt(path, members);
      case null, default -> throw refused(path);
    };
  }

  private static List<Object> listAt(String path, List<?> items) {
    boolean ofObjects = items.stream().anyMatch(StepDataValues::isObject);
    List<Object> copy = new ArrayList<>();
    for (Object item : items) {
      if (item instanceof List<?> || isObject(item) != ofObjects) {
        throw refused(path);
      }
      copy.add(item == null ? null : valueAt(path, item));
    }
    return Collections.unmodifiableList(copy);
  }

  private static Map<String, Object> objectAt(String path,
      Map<?, ?> members) {
    Map<String, Object> copy = new LinkedHashMap<>();
    for (Map.Entry<?, ?> member : members.entrySet()) {
      if (!(member.getKey() instanceof String name) || name.isBlank()) {
        throw refused(path);
      }
      copy.put(name, valueAt(path + MEMBER + name, member.getValue()));
    }
    return Collections.unmodifiableMap(copy);
  }

  private static boolean isObject(Object value) {
    return value instanceof Map<?, ?> && FileReference.of(value).isEmpty();
  }

  private static IllegalArgumentException refused(String path) {
    return new IllegalArgumentException("o dado não é texto, número,"
        + " verdadeiro e falso, arquivo, objeto com campos nomeados nem lista"
        + " de um deles: " + path);
  }
}
