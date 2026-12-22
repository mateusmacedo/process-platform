package dev.processplatform.board.adapters.in.rest;

import java.util.Optional;

import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardFieldChanges;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * O que muda no cartão; o campo ausente fica como está. {@code description}
 * com {@code null} ou em branco deixa o cartão sem descrição. {@code fields}
 * traz os valores dos campos do tipo que mudam, pelo nome, e o campo com
 * {@code null} fica sem valor.
 *
 * <p>
 * WHY: classe com setters, e não {@code record}, porque o Jackson só chama o
 * setter quando o campo vem no corpo, inclusive com {@code null}; no
 * {@code record}, o campo ausente e o enviado como {@code null} chegam iguais.
 */
public class CardChangesRequest {

  @Pattern(regexp = TextInputs.NOT_BLANK)
  @Size(max = Card.TITLE_MAX_LENGTH)
  private String title;

  @Size(max = Card.DESCRIPTION_MAX_LENGTH)
  private String description;

  @Schema(hidden = true)
  private boolean descriptionSent;

  @Schema(type = SchemaType.OBJECT,
      description = "Os valores dos campos do tipo que mudam, pelo nome;"
          + " null tira o valor")
  private JsonNode fields;

  public void setTitle(String title) {
    this.title = title;
  }

  public void setDescription(String description) {
    this.description = description;
    this.descriptionSent = true;
  }

  public void setFields(JsonNode fields) {
    this.fields = fields;
  }

  Optional<String> newTitle() {
    return Optional.ofNullable(title);
  }

  Optional<String> newDescription() {
    if (!descriptionSent) {
      return Optional.empty();
    }
    return Optional.of(description == null ? "" : description);
  }

  Optional<CardFieldChanges> newFields() {
    if (fields == null || fields.isNull()) {
      return Optional.empty();
    }
    return Optional.of(FieldsBody.changesOf(fields));
  }
}
