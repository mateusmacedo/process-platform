package dev.processplatform.board.adapters.in.rest;

import java.util.Optional;

import dev.processplatform.board.core.domain.model.Column;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * O texto que muda na coluna; o nome ausente fica como está. Lugar, limite,
 * trava e visibilidade mudam pelas rotas de comando deles (ADR 0037).
 */
public record ColumnChangesRequest(
    @Pattern(regexp = TextInputs.NOT_BLANK) @Size(
        max = Column.NAME_MAX_LENGTH) String name) {

  Optional<String> newName() {
    return Optional.ofNullable(name);
  }
}
