package dev.processplatform.board.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import dev.processplatform.board.core.domain.model.Color;
import dev.processplatform.board.core.domain.model.Label;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** A etiqueta nova do catálogo: o nome e a cor (os nomes do painel). */
public record BoardLabelRequest(
    @NotBlank @Size(max = Label.NAME_MAX_LENGTH) String name,
    @NotBlank @Schema(enumeration = {
        "danger", "warning", "success", "info",
        "primary", "secondary"}) String color) {

  Color toColor() {
    return Color.of(color);
  }
}
