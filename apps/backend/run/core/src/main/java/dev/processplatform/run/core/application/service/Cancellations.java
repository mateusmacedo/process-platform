package dev.processplatform.run.core.application.service;

import java.time.Clock;
import java.util.Optional;

import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.Change;
import dev.processplatform.run.core.domain.model.Closing;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.EngineState;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.Intervention;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.port.out.ExecutionEngine;
import dev.processplatform.run.core.domain.port.out.Runs;
import io.smallrye.mutiny.Uni;

/**
 * O cancelamento que a execução espera: o motor cancela o workflow, e o
 * encerramento volta por ele; se o motor não conhece a execução (o início
 * ficou na fila ou na DLQ), não há workflow para encerrá-la, e a projeção fecha
 * como cancelada aqui, em nome de quem pediu.
 */
final class Cancellations {

  static final String KEY_SUFFIX = "/cancelled-unstarted";

  private static final EngineState.Closed CANCELLED = new EngineState.Closed(
      Closing.Cause.CANCELLED, Optional.empty(), Optional.empty());

  private Cancellations() {
  }

  static Uni<Void> forward(Runs runs, ExecutionEngine engine, Clock clock,
      ProcessRun run, CommandContext context) {
    return engine.cancel(run, context).flatMap(known -> {
      if (Boolean.FALSE.equals(known)) {
        return closedWithoutEngine(runs, clock, run, context);
      }
      return Uni.createFrom().voidItem();
    });
  }

  /**
   * NOTE: a chave é da execução, e não da mensagem: o início e o cancelamento
   * que chegam aqui pela mesma execução gravam uma vez só, e a chave da
   * mensagem de início já tem o recibo da criação.
   */
  private static Uni<Void> closedWithoutEngine(Runs runs, Clock clock,
      ProcessRun run, CommandContext cause) {
    CommandContext context = new CommandContext(cause.actor(),
        new IdempotencyKey(run.id().value() + KEY_SUFFIX),
        "cancelled-unstarted", cause.correlationId());
    return RunWrites.retrying(() -> RunLookup
        .require(runs, run.workspace(), run.id())
        .flatMap(current -> RunWrites.save(runs, run.workspace(),
            closing(current, authorship(clock, run, context)), context)))
        .replaceWithVoid();
  }

  /** Só fecha a execução que ainda espera o cancelamento. */
  private static Change<ProcessRun> closing(ProcessRun run, Authorship by) {
    if (!run.awaits(Intervention.Kind.CANCEL)) {
      return Change.none(run);
    }
    return run.reconcile(CANCELLED, by);
  }

  private static Authorship authorship(Clock clock, ProcessRun run,
      CommandContext context) {
    return new Authorship(run.workspace(), context.actor(), context.key(),
        clock.instant());
  }
}
