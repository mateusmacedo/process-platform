package dev.playground.board.adapters.in.rest;

import dev.playground.board.core.domain.model.Board;
import dev.playground.board.core.domain.model.BoardRules;
import dev.playground.board.core.domain.model.CodePrefix;
import dev.playground.board.core.domain.model.ColumnId;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Optional;

/**
 * O que muda no quadro; o campo ausente fica como está. {@code rules} é a
 * lista completa das regras ligadas, e não um acréscimo. {@code doneColumnId}
 * ausente mantém a coluna de conclusão, {@code null} deixa o quadro sem ela, e
 * o id de uma coluna do quadro a define.
 *
 * <p>
 * WHY: classe com setters, e não {@code record}, porque o Jackson só chama o
 * setter quando o campo vem no corpo, inclusive com {@code null}; no
 * {@code record}, o campo ausente e o enviado como {@code null} chegam iguais.
 */
public class BoardChangesRequest {

  @Pattern(regexp = ".*\\S.*")
  @Size(max = Board.NAME_MAX_LENGTH)
  private String name;

  private String codePrefix;

  private List<@NotBlank String> rules;

  @Pattern(regexp = ".*\\S.*")
  private String doneColumnId;

  private boolean doneColumnSent;

  public void setName(String name) {
    this.name = name;
  }

  public void setCodePrefix(String codePrefix) {
    this.codePrefix = codePrefix;
  }

  public void setRules(List<String> rules) {
    this.rules = rules;
  }

  public void setDoneColumnId(String doneColumnId) {
    this.doneColumnId = doneColumnId;
    this.doneColumnSent = true;
  }

  Optional<String> newName() {
    return Optional.ofNullable(name);
  }

  Optional<CodePrefix> newCodePrefix() {
    return Optional.ofNullable(codePrefix).map(CodePrefix::new);
  }

  Optional<BoardRules> newRules() {
    return Optional.ofNullable(rules).map(BoardRuleNames::parse);
  }

  Optional<Optional<ColumnId>> newDoneColumn() {
    if (!doneColumnSent) {
      return Optional.empty();
    }
    return Optional.of(Optional.ofNullable(doneColumnId).map(ColumnId::new));
  }
}
