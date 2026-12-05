package dev.playground.board.adapters.in.rest;

import dev.playground.board.core.domain.model.Card;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Optional;

/**
 * O que muda no cartão; o campo ausente fica como está. {@code description}
 * com {@code null} ou em branco deixa o cartão sem descrição.
 *
 * <p>
 * WHY: classe com setters, e não {@code record}, porque o Jackson só chama o
 * setter quando o campo vem no corpo, inclusive com {@code null}; no
 * {@code record}, o campo ausente e o enviado como {@code null} chegam iguais.
 */
public class CardChangesRequest {

  @Pattern(regexp = ".*\\S.*")
  @Size(max = Card.TITLE_MAX_LENGTH)
  private String title;

  @Size(max = Card.DESCRIPTION_MAX_LENGTH)
  private String description;

  private boolean descriptionSent;

  public void setTitle(String title) {
    this.title = title;
  }

  public void setDescription(String description) {
    this.description = description;
    this.descriptionSent = true;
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
}
