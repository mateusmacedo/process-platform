package dev.processplatform.run.core.application.service;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.run.core.domain.model.BindingRef;
import dev.processplatform.run.core.domain.model.BoardId;
import dev.processplatform.run.core.domain.model.LastStart;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.StartBinding;
import dev.processplatform.run.core.domain.model.StartSubscription;
import dev.processplatform.run.core.domain.model.StartableProcess;
import dev.processplatform.run.core.domain.model.TimerEnd;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.StartSubscriptions;
import dev.processplatform.run.core.domain.port.out.StartSubscriptions.Stored;
import dev.processplatform.run.core.domain.port.out.StartTimers;
import dev.processplatform.run.core.domain.port.out.StartableProcesses;
import io.smallrye.mutiny.Uni;

/**
 * Inscreve os Inícios por evento da versão que um vínculo ativou
 * ({@code binding.activated.v1}) no lugar dos que a versão anterior dele tinha,
 * e arma os de tempo. O vínculo por coluna não inscreve nada, e fecha o que
 * tinha se antes era por evento.
 *
 * <p>
 * WHY: os tempos que saem fecham antes da gravação, e os que ficam são armados
 * depois dela: a entrega que parou no meio, ao voltar, ainda acha na gravação o
 * que faltava fechar ou armar.
 *
 * <p>
 * NOTE: a ativação mais antiga que a gravada chegou fora de ordem e não muda
 * nada.
 */
public final class ActivateStartSubscriptions {

  /** {@code byEvent} separa o vínculo por evento do que é por coluna. */
  public record Command(WorkspaceId workspace, BoardId board,
      BindingRef binding, ProcessRef process, boolean byEvent,
      Instant activatedAt, String correlationId) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(board, "board");
      Objects.requireNonNull(binding, "binding");
      Objects.requireNonNull(process, "process");
      Objects.requireNonNull(activatedAt, "activatedAt");
      Objects.requireNonNull(correlationId, "correlationId");
    }
  }

  /** O que a ativação fez com o vínculo. */
  public enum Effect {
    /** Os Inícios por evento da versão ficaram inscritos. */
    SUBSCRIBED("subscribed"),
    /** O vínculo é por coluna: nada a inscrever. */
    BY_COLUMN("by-column"),
    /** A versão do processo não existe: nada a inscrever. */
    VERSION_NOT_FOUND("version-not-found"),
    /** Já havia uma versão mais nova do vínculo. */
    OUTDATED("outdated");

    private final String value;

    Effect(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }
  }

  /** Os Inícios que ficaram inscritos e quantos tempos foram encerrados. */
  public record Activation(Effect effect, List<StartSubscription> starts,
      int closedTimers) {

    public Activation {
      Objects.requireNonNull(effect, "effect");
      starts = List.copyOf(starts);
    }

    private static Activation outdated() {
      return new Activation(Effect.OUTDATED, List.of(), 0);
    }

    public int countOf(EventDefinition.Type trigger) {
      return (int) starts.stream().filter(start -> start.trigger() == trigger)
          .count();
    }

    /** Os Inícios que não disparam, cada um com o motivo. */
    public List<StartSubscription> withProblem() {
      return starts.stream().filter(start -> start.problem().isPresent())
          .toList();
    }

    /** Os Inícios cuja data já tinha passado no instante dado. */
    public List<StartSubscription> pastAt(Instant activatedAt) {
      return starts.stream()
          .filter(start -> start.clock()
              .filter(clock -> clock.isPastDate(activatedAt)).isPresent())
          .toList();
    }
  }

  private final StartSubscriptions subscriptions;
  private final StartableProcesses processes;
  private final StartTimers timers;
  private final ExpressionEngine expressions;
  private final DeletedWorkspaces deletedWorkspaces;

  public ActivateStartSubscriptions(StartSubscriptions subscriptions,
      StartableProcesses processes, StartTimers timers,
      ExpressionEngine expressions) {
    this(subscriptions, processes, timers, expressions,
        DeletedWorkspaces.none());
  }

  public ActivateStartSubscriptions(StartSubscriptions subscriptions,
      StartableProcesses processes, StartTimers timers,
      ExpressionEngine expressions,
      DeletedWorkspaces deletedWorkspaces) {
    this.deletedWorkspaces = Objects.requireNonNull(deletedWorkspaces,
        "deletedWorkspaces");
    this.subscriptions = Objects.requireNonNull(subscriptions,
        "subscriptions");
    this.processes = Objects.requireNonNull(processes, "processes");
    this.timers = Objects.requireNonNull(timers, "timers");
    this.expressions = Objects.requireNonNull(expressions, "expressions");
  }

  public Uni<Activation> execute(Command command) {
    Objects.requireNonNull(command, "command");
    return subscriptions
        .of(command.workspace(), command.board(), command.binding().key())
        .flatMap(stored -> isOutdated(stored, command)
            ? Uni.createFrom().item(Activation.outdated())
            : replace(stored.active(), command));
  }

  private static boolean isOutdated(Stored stored, Command command) {
    return stored.version() > command.binding().version();
  }

  private Uni<Activation> replace(Optional<StartBinding> earlier,
      Command command) {
    if (!command.byEvent()) {
      return leave(earlier, command, Effect.BY_COLUMN);
    }
    return processes
        .find(command.workspace(), command.process(), command.correlationId())
        .flatMap(found -> found.isPresent()
            ? subscribe(earlier, found.get(), command)
            : leave(earlier, command, Effect.VERSION_NOT_FOUND));
  }

  private Uni<Activation> leave(Optional<StartBinding> earlier,
      Command command, Effect effect) {
    List<StartSubscription> open = earlier.map(StartBinding::timers)
        .orElse(List.of());
    return close(open, command)
        .flatMap(closed -> subscriptions.retire(command.workspace(),
            command.board(), command.binding()))
        .map(retired -> Boolean.TRUE.equals(retired)
            ? new Activation(effect, List.of(), open.size())
            : Activation.outdated());
  }

  private Uni<Activation> subscribe(Optional<StartBinding> earlier,
      StartableProcess published, Command command) {
    return deletedWorkspaces.refuseDeleted(command.workspace())
        .chain(() -> subscribeLive(earlier, published, command));
  }

  private Uni<Activation> subscribeLive(Optional<StartBinding> earlier,
      StartableProcess published, Command command) {
    StartBinding fresh = StartBinding.activated(command.workspace(),
        command.board(), command.binding(), command.process(), published,
        expressions, command.activatedAt());
    StartBinding binding = earlier.map(fresh::keepingCountOf).orElse(fresh);
    List<StartSubscription> gone = earlier.map(binding::timersGoneSince)
        .orElse(List.of());
    return close(gone, command)
        .flatMap(closed -> subscriptions.activate(binding))
        .flatMap(activated -> Boolean.TRUE.equals(activated)
            ? arm(binding, command).replaceWith(new Activation(
                Effect.SUBSCRIBED, binding.starts(), gone.size()))
            : Uni.createFrom().item(Activation.outdated()));
  }

  private Uni<Void> close(List<StartSubscription> gone, Command command) {
    return StartTimerCalls.each(gone,
        timer -> timers.close(command.workspace(), command.board(),
            command.binding(), timer.node(), TimerEnd.REPLACED));
  }

  /**
   * NOTE: a contagem vem da última ocorrência gravada, para a data que já
   * ocorreu e o ciclo que já acabou não voltarem com a versão nova do vínculo.
   */
  private Uni<Void> arm(StartBinding binding, Command command) {
    if (binding.timers().isEmpty()) {
      return Uni.createFrom().voidItem();
    }
    return subscriptions.lastIn(command.workspace(), command.board())
        .flatMap(last -> StartTimerCalls.each(binding.timers(),
            timer -> arm(binding, timer, last, command)));
  }

  private Uni<Void> arm(StartBinding binding, StartSubscription timer,
      List<LastStart> last, Command command) {
    int occurrences = binding.occurrencesOf(timer, last);
    return timer.nextAfter(occurrences).isPresent()
        ? timers.arm(binding, timer, occurrences, command.correlationId())
        : Uni.createFrom().voidItem();
  }
}
