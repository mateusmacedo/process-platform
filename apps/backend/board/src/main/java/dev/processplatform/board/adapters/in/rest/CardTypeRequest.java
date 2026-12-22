package dev.processplatform.board.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.board.core.domain.model.CardFields;
import dev.processplatform.board.core.domain.model.CardType;
import dev.processplatform.board.core.domain.model.Color;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * O tipo de cartão novo: o nome, a cor (os nomes do painel) e, opcional, os
 * campos, no recorte de JSON Schema 2020-12 (ADR 0035).
 */
public record CardTypeRequest(
    @NotBlank @Size(max = CardType.NAME_MAX_LENGTH) String name,
    @NotBlank @Schema(enumeration = {
        "danger", "warning", "success", "info",
        "primary", "secondary"}) String color,
    @Schema(type = SchemaType.OBJECT,
        description = "O recorte de JSON Schema 2020-12 dos campos") JsonNode fields) {

  Color toColor() {
    return Color.of(color);
  }

  CardFields toFields() {
    return FieldsBody.schemaOf(fields);
  }
}
