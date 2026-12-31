package dev.processplatform.assistance.core.domain.model;

import java.util.Objects;
import java.util.Optional;

/** O cartão explicado, como o {@code board} o devolve a quem pede. */
public record PathExplanationCard(String cardId, String boardId,
    String columnId, Optional<String> typeId) {

  public PathExplanationCard {
    Objects.requireNonNull(cardId, "cardId");
    Objects.requireNonNull(boardId, "boardId");
    Objects.requireNonNull(columnId, "columnId");
    Objects.requireNonNull(typeId, "typeId");
  }
}
