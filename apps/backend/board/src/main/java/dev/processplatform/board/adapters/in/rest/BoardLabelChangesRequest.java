package dev.processplatform.board.adapters.in.rest;

import java.util.Optional;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import dev.processplatform.board.core.domain.model.Color;
import dev.processplatform.board.core.domain.model.Label;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** O que muda na etiqueta; o campo ausente fica como está. */
public record BoardLabelChangesRequest(
    @Pattern(regexp = TextInputs.NOT_BLANK) @Size(
        max = Label.NAME_MAX_LENGTH) String name,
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
