package dev.playground.board.core.domain.model;

import dev.playground.board.core.BoardError;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

/**
 * O valor de um campo de transição: o texto JSON que o painel mandou, que o
 * serviço guarda e devolve sem ler. Acima do teto do campo, recusa com
 * {@code legacy_field_too_large}.
 */
public record LegacyValue(LegacyField field, String json) {

  public LegacyValue {
    Objects.requireNonNull(field, "field");
    Objects.requireNonNull(json, "json");
    if (json.isBlank()) {
      throw BoardError.invalidInput(
          "O campo " + field.jsonName() + " precisa de um valor JSON");
    }
    if (json.getBytes(StandardCharsets.UTF_8).length > field.maxBytes()) {
      throw BoardError.legacyFieldTooLarge("O campo " + field.jsonName()
          + " tem no máximo " + field.maxBytes() / 1024 + " KB.");
    }
  }
}
