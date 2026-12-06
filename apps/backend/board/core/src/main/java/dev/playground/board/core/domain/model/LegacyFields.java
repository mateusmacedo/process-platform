package dev.playground.board.core.domain.model;

import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Os campos de transição de um cartão ou de um quadro, pelo campo; o campo
 * sem valor fica fora.
 */
public record LegacyFields(Map<LegacyField, String> values) {

  private static final LegacyFields NONE = new LegacyFields(Map.of());

  public LegacyFields {
    values = Map.copyOf(values);
  }

  public static LegacyFields none() {
    return NONE;
  }

  public Optional<String> value(LegacyField field) {
    return Optional.ofNullable(values.get(field));
  }

  public LegacyFields with(LegacyValue value) {
    Objects.requireNonNull(value, "value");
    Map<LegacyField, String> changed = copy();
    changed.put(value.field(), value.json());
    return new LegacyFields(changed);
  }

  public LegacyFields without(LegacyField field) {
    Objects.requireNonNull(field, "field");
    Map<LegacyField, String> changed = copy();
    changed.remove(field);
    return new LegacyFields(changed);
  }

  private Map<LegacyField, String> copy() {
    Map<LegacyField, String> copy = new EnumMap<>(LegacyField.class);
    copy.putAll(values);
    return copy;
  }
}
