package dev.processplatform.board.adapters.in.rest;

import dev.processplatform.board.core.domain.model.WipLimit;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * O limite de cartões da coluna, nos mesmos campos da resposta: rígido recusa
 * a entrada no limite, flexível só avisa.
 */
public record WipLimitRequest(@NotNull @Min(1) Integer limit,
    boolean strict) {

  WipLimit toLimit() {
    return new WipLimit(limit, strict);
  }
}
