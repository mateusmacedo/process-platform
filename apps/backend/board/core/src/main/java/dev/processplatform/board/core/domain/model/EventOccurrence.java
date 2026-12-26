package dev.processplatform.board.core.domain.model;

import java.util.Objects;

import dev.processplatform.board.core.BoardError;

/**
 * Uma ocorrência do evento que inicia um processo: o id, que a repetição traz
 * igual, e o Início que ela disparou, com os dados do evento.
 */
public record EventOccurrence(String id, RunStartPoint start) {

  public EventOccurrence {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(start, "start");
    if (id.isBlank()) {
      throw BoardError.invalidInput("A ocorrência precisa de um id");
    }
  }

  /**
   * WHY: o id traz o quadro, o vínculo, o nó e o instante, e pode passar do
   * tamanho de uma chave; o resumo tem sempre 64 caracteres.
   */
  public String digest() {
    return Sha256.of(id);
  }
}
