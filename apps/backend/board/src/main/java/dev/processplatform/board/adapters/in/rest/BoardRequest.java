package dev.processplatform.board.adapters.in.rest;

import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.CodePrefix;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** O quadro novo; sem {@code codePrefix}, os cartões usam o prefixo padrão. */
public record BoardRequest(
    @NotBlank @Size(max = Board.NAME_MAX_LENGTH) String name,
    String codePrefix) {

  CodePrefix prefix() {
    if (codePrefix == null) {
      return CodePrefix.standard();
    }
    return new CodePrefix(codePrefix);
  }
}
