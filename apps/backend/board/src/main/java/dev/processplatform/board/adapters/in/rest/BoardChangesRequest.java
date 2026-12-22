package dev.processplatform.board.adapters.in.rest;

import java.util.Optional;

import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.CodePrefix;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * O texto que muda no quadro; o campo ausente fica como está. Regras e coluna
 * de conclusão mudam pelas rotas de comando delas (ADR 0037).
 */
public record BoardChangesRequest(
    @Pattern(regexp = TextInputs.NOT_BLANK) @Size(
        max = Board.NAME_MAX_LENGTH) String name,
    String codePrefix) {

  Optional<String> newName() {
    return Optional.ofNullable(name);
  }

  Optional<CodePrefix> newCodePrefix() {
    return Optional.ofNullable(codePrefix).map(CodePrefix::new);
  }
}
