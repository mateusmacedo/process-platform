package dev.playground.board.adapters.in.rest;

import dev.playground.board.core.domain.model.Card;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** O cartão novo, que entra no fim da coluna; a descrição é opcional. */
public record CardRequest(@NotBlank String columnId,
    @NotBlank @Size(max = Card.TITLE_MAX_LENGTH) String title,
    @Size(max = Card.DESCRIPTION_MAX_LENGTH) String description) {
}
