package dev.processplatform.board.core.domain.model;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Os campos que os cartões de um tipo preenchem, na ordem da tela: o recorte
 * de JSON Schema 2020-12 do ADR 0035, com {@code properties} e
 * {@code required}.
 */
public record CardFields(List<CardField> fields) {

  public static final int MAX_FIELDS = 30;

  public CardFields {
    fields = List.copyOf(fields);
    if (fields.size() > MAX_FIELDS) {
      throw new IllegalArgumentException(
          "campos demais no tipo de cartão: " + fields.size());
    }
    Set<String> names = new HashSet<>();
    for (CardField field : fields) {
      if (!names.add(field.name())) {
        throw new IllegalArgumentException(
            "campo repetido no tipo de cartão: " + field.name());
      }
    }
  }

  public static CardFields none() {
    return new CardFields(List.of());
  }

  /**
   * Lê o esquema dos campos; recusa com {@code invalid_input}, listando cada
   * ponto fora do recorte pelo caminho dele no esquema
   * ({@code properties.valor.type}), o que o recorte não aceita.
   */
  public static CardFields fromSchema(Map<String, Object> schema) {
    return CardFieldsSchema.read(schema);
  }

  /** O esquema dos campos, no formato em que o recorte o aceita de volta. */
  public Map<String, Object> toSchema() {
    return CardFieldsSchema.write(this);
  }

  public boolean isEmpty() {
    return fields.isEmpty();
  }

  public List<String> names() {
    List<String> names = new ArrayList<>();
    for (CardField field : fields) {
      names.add(field.name());
    }
    return names;
  }

  public Optional<CardField> find(String name) {
    for (CardField field : fields) {
      if (field.name().equals(name)) {
        return Optional.of(field);
      }
    }
    return Optional.empty();
  }
}
