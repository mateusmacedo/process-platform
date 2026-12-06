package dev.playground.board.adapters.in.rest;

import dev.playground.board.core.domain.model.CardId;
import jakarta.validation.constraints.NotBlank;

/** O cartão do mesmo quadro que passa a ser o pai. */
public record CardParentRequest(@NotBlank String parentId) {

  CardId parent() {
    return new CardId(parentId);
  }
}
