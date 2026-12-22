package dev.processplatform.board.core.domain.model;

import dev.processplatform.board.core.BoardError;

/**
 * Limite de cartões em andamento numa coluna. Rígido recusa o cartão que
 * passaria do limite; flexível aceita e avisa.
 */
public record WipLimit(int max, boolean strict) {

  public WipLimit {
    if (max < 1) {
      throw BoardError.invalidInput(
          "O limite de cartões da coluna precisa ser maior que zero");
    }
  }

  public boolean isFull(int occupancy) {
    return occupancy >= max;
  }
}
