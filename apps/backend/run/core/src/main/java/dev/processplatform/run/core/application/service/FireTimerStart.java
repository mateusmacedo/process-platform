package dev.processplatform.run.core.application.service;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.run.core.domain.model.BoardId;
import dev.processplatform.run.core.domain.model.CausalChain;
import dev.processplatform.run.core.domain.model.LastStart;
import dev.processplatform.run.core.domain.model.StartBinding;
import dev.processplatform.run.core.domain.model.StartClock;
import dev.processplatform.run.core.domain.model.StartFiring;
import dev.processplatform.run.core.domain.model.StartOccurrence;
import dev.processplatform.run.core.domain.model.StartSubscription;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.StartSubscriptions;
import io.smallrye.mutiny.Uni;

/**
 * Faz ocorrer um Início por tempo no instante que o agendamento marcou. Emite
 * vazio quando o vínculo não tem mais este Início com este agendamento, para
 * quem agenda parar.
 */
public final class FireTimerStart {

  /**
   * {@code previous} é quantas ocorrências houve antes desta, e {@code at}, o
   * instante marcado para ela, que não é o do disparo quando ele atrasa.
   */
  public record Command(WorkspaceId workspace, BoardId board,
      String bindingKey, String node, StartClock clock, int previous,
      Instant at) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(board, "board");
      Objects.requireNonNull(bindingKey, "bindingKey");
      Objects.requireNonNull(node, "node");
      Objects.requireNonNull(clock, "clock");
      Objects.requireNonNull(at, "at");
    }

    private LastStart.Count count() {
      return new LastStart.Count(clock.since(), previous + 1);
    }
  }

  private final StartSubscriptions subscriptions;
  private final FireStartOccurrence fire;

  public FireTimerStart(StartSubscriptions subscriptions,
      FireStartOccurrence fire) {
    this.subscriptions = Objects.requireNonNull(subscriptions,
        "subscriptions");
    this.fire = Objects.requireNonNull(fire, "fire");
  }

  public Uni<Optional<StartFiring>> execute(Command command) {
    Objects.requireNonNull(command, "command");
    return subscriptions
        .of(command.workspace(), command.board(), command.bindingKey())
        .flatMap(stored -> stored.active()
            .flatMap(binding -> occurrenceOf(binding, command))
            .map(occurrence -> fire(occurrence, command))
            .orElseGet(() -> Uni.createFrom().item(Optional.empty())));
  }

  private static Optional<StartOccurrence> occurrenceOf(StartBinding binding,
      Command command) {
    Optional<StartSubscription> timer = binding.timer(command.node(),
        command.clock());
    return timer.map(start -> new StartOccurrence(binding, start,
        command.at().toString(), command.at(), Map.of(),
        CausalChain.person()));
  }

  /** NOTE: nada pede a ocorrência do tempo; ela mesma é a correlação. */
  private Uni<Optional<StartFiring>> fire(StartOccurrence occurrence,
      Command command) {
    return fire.execute(new FireStartOccurrence.Command(occurrence,
        occurrence.id(), Optional.of(command.count()))).map(Optional::of);
  }
}
