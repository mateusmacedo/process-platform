package dev.processplatform.board.core.application.service;

import java.util.Objects;
import java.util.function.Supplier;

import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.port.out.Bindings;

/**
 * O que a criação e o movimento do cartão usam para iniciar a execução de um
 * vínculo quando o cartão chega à coluna de gatilho: os vínculos do quadro e
 * o id da execução que o vínculo reserva.
 */
public record RunStarts(Bindings bindings, Supplier<RunId> runs) {

  public RunStarts {
    Objects.requireNonNull(bindings, "bindings");
    Objects.requireNonNull(runs, "runs");
  }
}
