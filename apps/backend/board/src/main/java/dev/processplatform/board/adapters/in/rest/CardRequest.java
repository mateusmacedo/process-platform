package dev.processplatform.board.adapters.in.rest;

import java.util.Optional;

import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardId;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * O cartão novo, que entra no fim da coluna; a descrição é opcional, e
 * {@code parentId}, quando vem, faz dele filho de um cartão do mesmo quadro.
 */
public record CardRequest(@NotBlank String columnId,
    @NotBlank @Size(max = Card.TITLE_MAX_LENGTH) String title,
    @Size(max = Card.DESCRIPTION_MAX_LENGTH) String description,
    @Pattern(regexp = "\\S+") String parentId) {

  Optional<CardId> parent() {
    return Optional.ofNullable(parentId).map(CardId::new);
  }
}
