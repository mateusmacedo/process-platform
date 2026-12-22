package dev.processplatform.board.core.domain.model;

import java.util.Objects;

import dev.processplatform.board.core.BoardError;

/**
 * O marco do processo que move o cartão e a coluna de destino dele, pelo ID
 * estável da coluna. O marco é o nome que o processo dá a uma etapa
 * ({@code data.milestone} no desenho), até {@value #MAX_LENGTH} caracteres.
 */
public record MilestoneColumn(String milestone, ColumnId column) {

  public static final int MAX_LENGTH = 200;

  public MilestoneColumn {
    Objects.requireNonNull(column, "column");
    milestone = Text.required(milestone, "O marco do vínculo é obrigatório");
    if (milestone.length() > MAX_LENGTH) {
      throw BoardError.invalidInput(
          "O marco do vínculo tem no máximo " + MAX_LENGTH + " caracteres");
    }
  }
}
