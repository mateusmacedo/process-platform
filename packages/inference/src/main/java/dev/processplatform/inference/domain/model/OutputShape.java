package dev.processplatform.inference.domain.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * A forma da resposta que o modelo tem de devolver, montada de dentro para
 * fora.
 *
 * <p>
 * WHY: cada campo é obrigatório, e o que não se aplica vem vazio; não há
 * união, mínimo, máximo nem forma que contenha a si mesma. É o que os esquemas
 * de saída da OpenAI e da Anthropic aceitam ao mesmo tempo (ADR 0065).
 */
public sealed interface OutputShape {

  /** O que o valor representa; vai ao modelo junto da forma. */
  String description();

  /** O valor de quem não se aplica. */
  Object blank();

  /**
   * O caminho do primeiro valor que não cabe na forma, a partir de
   * {@code path}; vazio quando tudo cabe.
   */
  Optional<String> mismatch(String path, Object value);

  private static void requireDescription(String description) {
    Objects.requireNonNull(description, "description");
  }

  /** Um texto livre. */
  record Text(String description) implements OutputShape {

    public Text {
      requireDescription(description);
    }

    @Override
    public Object blank() {
      return "";
    }

    @Override
    public Optional<String> mismatch(String path, Object value) {
      return value instanceof String ? Optional.empty() : Optional.of(path);
    }
  }

  /** Um texto de uma lista fechada; o vazio só vale quando está nela. */
  record Choice(String description, List<String> options)
      implements
        OutputShape {

    public Choice {
      requireDescription(description);
      options = List.copyOf(options);
      if (options.isEmpty()) {
        throw new IllegalArgumentException("a escolha precisa de opções");
      }
    }

    @Override
    public Object blank() {
      return options.contains("") ? "" : options.get(0);
    }

    @Override
    public Optional<String> mismatch(String path, Object value) {
      return value instanceof String text && options.contains(text)
          ? Optional.empty()
          : Optional.of(path);
    }
  }

  /** Sim ou não. */
  record Flag(String description) implements OutputShape {

    public Flag {
      requireDescription(description);
    }

    @Override
    public Object blank() {
      return Boolean.FALSE;
    }

    @Override
    public Optional<String> mismatch(String path, Object value) {
      return value instanceof Boolean ? Optional.empty() : Optional.of(path);
    }
  }

  /** Uma lista de valores da mesma forma. */
  record ListOf(String description, OutputShape items)
      implements
        OutputShape {

    public ListOf {
      requireDescription(description);
      Objects.requireNonNull(items, "items");
    }

    @Override
    public Object blank() {
      return List.of();
    }

    @Override
    public Optional<String> mismatch(String path, Object value) {
      if (!(value instanceof List<?> list)) {
        return Optional.of(path);
      }
      for (int index = 0; index < list.size(); index++) {
        Optional<String> found = items.mismatch(path + "[" + index + "]",
            list.get(index));
        if (found.isPresent()) {
          return found;
        }
      }
      return Optional.empty();
    }
  }

  /** Um objeto com exatamente estes campos, na ordem em que vão ao modelo. */
  record ObjectOf(String description, Map<String, OutputShape> properties)
      implements
        OutputShape {

    public ObjectOf {
      requireDescription(description);
      properties = Collections
          .unmodifiableMap(new LinkedHashMap<>(properties));
      if (properties.isEmpty()) {
        throw new IllegalArgumentException("o objeto precisa de campos");
      }
    }

    @Override
    public Object blank() {
      Map<String, Object> blank = new LinkedHashMap<>();
      for (Map.Entry<String, OutputShape> property : properties.entrySet()) {
        blank.put(property.getKey(), property.getValue().blank());
      }
      return blank;
    }

    @Override
    public Optional<String> mismatch(String path, Object value) {
      if (!(value instanceof Map<?, ?> given)) {
        return Optional.of(path);
      }
      for (Map.Entry<String, OutputShape> property : properties.entrySet()) {
        String name = property.getKey();
        Optional<String> found = property.getValue()
            .mismatch(childOf(path, name), given.get(name));
        if (found.isPresent()) {
          return found;
        }
      }
      return unknownIn(path, given);
    }

    private Optional<String> unknownIn(String path, Map<?, ?> given) {
      List<Object> unknown = new ArrayList<>(given.keySet());
      unknown.removeAll(properties.keySet());
      return unknown.stream().findFirst()
          .map(name -> childOf(path, String.valueOf(name)));
    }

    private static String childOf(String path, String name) {
      return path.isEmpty() ? name : path + "." + name;
    }
  }
}
