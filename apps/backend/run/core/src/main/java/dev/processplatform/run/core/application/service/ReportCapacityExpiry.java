package dev.processplatform.run.core.application.service;

import java.util.Objects;

import dev.processplatform.run.core.domain.model.CapacityExpiry;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.ExecutionEngine;
import dev.processplatform.run.core.domain.port.out.Runs;
import io.smallrye.mutiny.Uni;

/**
 * Leva ao motor o vencimento da espera por vaga que o {@code board} publicou
 * ({@code card.capacity-wait-expired.v1}, ADR 0043), consumido pelo worker:
 * o workflow abre um incidente no marco que esperava. Emite verdadeiro
 * quando o vencimento foi entregue.
 *
 * <p>
 * NOTE: só entrega o vencimento de um marco que uma etapa em curso ainda
 * espera; o atrasado, depois que o marco foi respondido ou virou incidente,
 * não vai. A chave do contexto é o {@code eventId} do vencimento, que o
 * motor usa para descartar o mesmo vencimento entregue de novo.
 */
public final class ReportCapacityExpiry {

  public record Command(WorkspaceId workspace, RunId run,
      CapacityExpiry expiry, CommandContext context) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(run, "run");
      Objects.requireNonNull(expiry, "expiry");
      Objects.requireNonNull(context, "context");
    }
  }

  private final Runs runs;
  private final ExecutionEngine engine;

  public ReportCapacityExpiry(Runs runs, ExecutionEngine engine) {
    this.runs = Objects.requireNonNull(runs, "runs");
    this.engine = Objects.requireNonNull(engine, "engine");
  }

  public Uni<Boolean> execute(Command command) {
    Objects.requireNonNull(command, "command");
    return RunLookup.require(runs, command.workspace(), command.run())
        .flatMap(run -> {
          if (!run.awaitsMilestone(command.expiry().milestone())) {
            return Uni.createFrom().item(false);
          }
          return engine
              .expireCapacityWait(run, command.expiry(),
                  command.context().key())
              .replaceWith(true);
        });
  }
}
