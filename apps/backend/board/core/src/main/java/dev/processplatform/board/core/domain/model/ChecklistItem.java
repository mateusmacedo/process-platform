package dev.processplatform.board.core.domain.model;

import java.util.Objects;

import dev.processplatform.board.core.BoardError;

/**
 * Item do checklist de um cartão.
 *
 * <p>
 * NOTE: o texto tem o teto do título do cartão, porque o item pode virar um
 * cartão filho, com o texto como título.
 */
public record ChecklistItem(ChecklistItemId id, String text, boolean done) {

  public static final int TEXT_MAX_LENGTH = Card.TITLE_MAX_LENGTH;

  public ChecklistItem {
    Objects.requireNonNull(id, "id");
    text = Text.required(text, "O texto do item do checklist é obrigatório");
    if (text.length() > TEXT_MAX_LENGTH) {
      throw BoardError.invalidInput("O item do checklist tem no máximo "
          + TEXT_MAX_LENGTH + " caracteres");
    }
  }
}
