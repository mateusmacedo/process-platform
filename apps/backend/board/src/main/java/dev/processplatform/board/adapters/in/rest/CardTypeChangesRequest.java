package dev.processplatform.board.adapters.in.rest;

import java.util.Optional;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import dev.processplatform.board.core.domain.model.CardType;
import dev.processplatform.board.core.domain.model.Color;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * O que muda no tipo de cartão; o campo ausente fica como está. Os campos do
 * tipo mudam pela rota de comando deles (ADR 0037).
 */
public record CardTypeChangesRequest(
    @Pattern(regexp = TextInputs.NOT_BLANK) @Size(
        max = CardType.NAME_MAX_LENGTH) String name,
    @Schema(enumeration = {
        "danger", "warning", "success", "info", "primary",
        "secondary"}) String color) {

  Optional<String> newName() {
    return Optional.ofNullable(name);
  }

  Optional<Color> newColor() {
    return Optional.ofNullable(color).map(Color::of);
  }
}
