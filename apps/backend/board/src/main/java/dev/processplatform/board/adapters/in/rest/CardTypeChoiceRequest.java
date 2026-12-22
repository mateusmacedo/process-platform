package dev.processplatform.board.adapters.in.rest;

import java.util.Map;

import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.board.core.domain.model.CardTypeId;
import jakarta.validation.constraints.NotBlank;

/**
 * O tipo do catálogo do quadro em que o cartão entra e os valores dos campos
 * dele, pelo nome; o campo ausente ou com {@code null} fica sem valor.
 */
public record CardTypeChoiceRequest(@NotBlank String typeId,
    @Schema(type = SchemaType.OBJECT,
        description = "Os valores dos campos do tipo, pelo nome") JsonNode fields) {

  CardTypeId type() {
    return new CardTypeId(typeId);
  }

  Map<String, Object> values() {
    return FieldsBody.valuesOf(fields);
  }
}
