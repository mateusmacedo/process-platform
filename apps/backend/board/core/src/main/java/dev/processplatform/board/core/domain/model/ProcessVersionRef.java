package dev.processplatform.board.core.domain.model;

import dev.processplatform.board.core.BoardError;

/**
 * Uma versão publicada de um processo do serviço {@code process}: o id do
 * processo e o número da versão, a partir de 1.
 */
public record ProcessVersionRef(String processId, int number) {

  public ProcessVersionRef {
    processId = Text.required(processId, "O processo do vínculo é obrigatório");
    if (number < 1) {
      throw BoardError.invalidInput("A versão do processo começa em 1");
    }
  }
}
