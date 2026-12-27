package dev.processplatform.run.core.application.service;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.run.core.domain.model.LastStart;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RecordedStart;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.StartFiring;
import dev.processplatform.run.core.domain.model.StartKey;
import dev.processplatform.run.core.domain.model.StartKeyHolder;
import dev.processplatform.run.core.domain.model.StartOccurrence;
import dev.processplatform.run.core.domain.model.StartRefusal;
import dev.processplatform.run.core.domain.model.StartResult;
import dev.processplatform.run.core.domain.model.StartableProcess;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.Runs;
import dev.processplatform.run.core.domain.port.out.StartOccurrences;
import dev.processplatform.run.core.domain.port.out.StartOccurrences.Recording;
import dev.processplatform.run.core.domain.port.out.StartSubscriptions;
import dev.processplatform.run.core.domain.port.out.StartableProcesses;
import io.smallrye.mutiny.Uni;

/**
 * Faz ocorrer um Início por evento, pelo tempo, pelo sinal ou pela mensagem:
 * grava a ocorrência uma vez só e pede ao quadro o cartão e a execução dela
 * ({@code card.start-requested.v1}). O quadro não responde a este pedido: a
 * recusa dele fica no vínculo.
 *
 * <p>
 * NOTE: a ocorrência da mensagem reserva cada chave de correlação que ela
 * preenche. A chave que outra execução aberta já reservou não abre uma segunda:
 * quem publica a mensagem a guarda para essa execução. A reserva vale enquanto
 * a execução está aberta, também na sucessora de uma migração, e é solta por
 * quem precisa da chave depois disso.
 *
 * <p>
 * WHY: a execução nasce no quadro e pode nunca nascer, porque ele recusou o
 * pedido; {@code abandonedAfter} é quanto a reserva espera por ela.
 */
public final class FireStartOccurrence {

  /** {@code count} é a contagem do Início por tempo com esta ocorrência. */
  public record Command(StartOccurrence occurrence, String correlationId,
      Optional<LastStart.Count> count) {

    public Command {
      Objects.requireNonNull(occurrence, "occurrence");
      Objects.requireNonNull(correlationId, "correlationId");
      Objects.requireNonNull(count, "count");
    }

    private WorkspaceId workspace() {
      return occurrence.binding().workspace();
    }
  }

  private final StartOccurrences occurrences;
  private final StartSubscriptions subscriptions;
  private final StartableProcesses processes;
  private final Runs runs;
  private final ExpressionEngine expressions;
  private final Clock clock;
  private final Duration abandonedAfter;

  public FireStartOccurrence(StartOccurrences occurrences,
      StartSubscriptions subscriptions, StartableProcesses processes,
      Runs runs, ExpressionEngine expressions, Clock clock,
      Duration abandonedAfter) {
    this.occurrences = Objects.requireNonNull(occurrences, "occurrences");
    this.subscriptions = Objects.requireNonNull(subscriptions,
        "subscriptions");
    this.processes = Objects.requireNonNull(processes, "processes");
    this.runs = Objects.requireNonNull(runs, "runs");
    this.expressions = Objects.requireNonNull(expressions, "expressions");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.abandonedAfter = Objects.requireNonNull(abandonedAfter,
        "abandonedAfter");
  }

  public Uni<StartFiring> execute(Command command) {
    Objects.requireNonNull(command, "command");
    StartOccurrence occurrence = command.occurrence();
    return occurrences.causedBy(command.workspace(), occurrence.cause())
        .map(known -> sameAs(occurrence, known))
        .flatMap(known -> known.isPresent()
            ? Uni.createFrom()
                .item(StartFiring.repeated(occurrence, known.get()))
            : attempt(command))
        .call(firing -> noted(firing, command));
  }

  private static Optional<RecordedStart> sameAs(StartOccurrence occurrence,
      List<RecordedStart> known) {
    return known.stream()
        .filter(start -> start.occurrenceId().equals(occurrence.id()))
        .findFirst();
  }

  private Uni<StartFiring> attempt(Command command) {
    StartOccurrence occurrence = command.occurrence();
    return processes
        .find(command.workspace(), occurrence.binding().process(),
            command.correlationId())
        .map(found -> found.filter(StartableProcess::active))
        .flatMap(active -> refusalOf(occurrence, active)
            .map(refusal -> Uni.createFrom()
                .item(StartFiring.refused(occurrence, refusal)))
            .orElseGet(() -> register(command, StartKeys.of(active.get(),
                occurrence, expressions))));
  }

  private static Optional<StartRefusal> refusalOf(StartOccurrence occurrence,
      Optional<StartableProcess> active) {
    if (active.isEmpty()) {
      return Optional.of(StartRefusal.VERSION_INACTIVE);
    }
    return occurrence.chain().isTooDeep()
        ? Optional.of(StartRefusal.CHAIN_TOO_DEEP)
        : Optional.empty();
  }

  private Uni<StartFiring> register(Command command, List<StartKey> keys) {
    StartOccurrence occurrence = command.occurrence();
    return RunWrites
        .retrying(
            () -> occurrences.register(occurrence, command.correlationId(),
                keys))
        .flatMap(recording -> switch (recording) {
          case Recording.Recorded() -> Uni.createFrom()
              .item(StartFiring.fired(occurrence));
          case Recording.Known(var start) -> Uni.createFrom()
              .item(StartFiring.repeated(occurrence, start));
          case Recording.Held(var holder) -> heldBy(holder, command, keys);
        });
  }

  /** A chave de uma execução que já acabou é solta, e a ocorrência a pega. */
  private Uni<StartFiring> heldBy(StartKeyHolder holder, Command command,
      List<StartKey> keys) {
    return isStillHeld(command.workspace(), holder, holder.run())
        .flatMap(held -> Boolean.TRUE.equals(held)
            ? Uni.createFrom()
                .item(StartFiring.held(command.occurrence(), holder))
            : occurrences.release(command.workspace(), holder)
                .flatMap(released -> register(command, keys)));
  }

  private Uni<Boolean> isStillHeld(WorkspaceId workspace,
      StartKeyHolder holder, RunId run) {
    return runs.find(workspace, run).flatMap(found -> {
      if (found == null) {
        return Uni.createFrom().item(isAwaited(holder));
      }
      return successorOf(found)
          .map(successor -> isStillHeld(workspace, holder, successor))
          .orElseGet(() -> Uni.createFrom().item(!found.isClosed()));
    });
  }

  private static Optional<RunId> successorOf(ProcessRun run) {
    return run.isClosed() ? run.migratedTo() : Optional.empty();
  }

  private boolean isAwaited(StartKeyHolder holder) {
    return holder.since().plus(abandonedAfter).isAfter(clock.instant());
  }

  /** NOTE: a ocorrência da mensagem guardada ainda não aconteceu. */
  private Uni<Void> noted(StartFiring firing, Command command) {
    if (firing.result() == StartResult.HELD) {
      return Uni.createFrom().voidItem();
    }
    StartOccurrence occurrence = firing.occurrence();
    return subscriptions.occurred(command.workspace(),
        new LastStart(occurrence.binding().board(),
            occurrence.binding().binding().key(), occurrence.start().node(),
            occurrence.at(), firing.run(), firing.refusal(),
            command.count()));
  }
}
