package dev.processplatform.board.adapters.in.rest;

import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.ColumnId;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.util.Optional;

/**
 * A coluna de destino e o cartão dela que fica logo depois do movido; sem
 * {@code beforeCardId}, o cartão vai para o fim da coluna.
 */
public record CardMoveRequest(@NotBlank String columnId,
    @Pattern(regexp = "\\S+") String beforeCardId) {

  ColumnId target() {
    return new ColumnId(columnId);
  }

  Optional<CardId> before() {
    return Optional.ofNullable(beforeCardId).map(CardId::new);
  }
}
