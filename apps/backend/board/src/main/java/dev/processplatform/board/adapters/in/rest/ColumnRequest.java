package dev.processplatform.board.adapters.in.rest;

import dev.processplatform.board.core.domain.model.Column;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** A coluna nova, que entra no fim do quadro. */
public record ColumnRequest(
    @NotBlank @Size(max = Column.NAME_MAX_LENGTH) String name) {
}
