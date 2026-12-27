package dev.processplatform.run.core.application.service;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.run.core.domain.model.CausalChain;
import dev.processplatform.run.core.domain.model.RecordedStart;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.SignalBroadcast;
import dev.processplatform.run.core.domain.model.StartFiring;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.SignalDelivery;
import dev.processplatform.run.core.domain.port.out.SignalSubscribers;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;

/**
 * Difunde um sinal às execuções do workspace que o escutam e a cada Início
 * inscrito no nome dele ({@code run.signal-thrown.v1} e
 * {@code run.signal-publication-requested.v1}). Sem ninguém à escuta, o sinal
 * se perde, como no BPMN.
 *
 * <p>
 * NOTE: a execução que lançou fica de fora, porque o interpretador dela já
 * entregou o sinal às próprias capturas; e também a que este mesmo sinal abriu
 * numa entrega anterior, que já o recebeu no Início.
 *
 * <p>
 * NOTE: a falha de uma entrega falha o comando inteiro, e a mensagem é
 * reentregue; quem já recebeu ignora a repetição pelo {@code deliveryId}, e o
 * Início que já ocorreu não ocorre de novo.
 */
public final class BroadcastSignal {

  static final int CONCURRENCY = 8;

  public record Command(WorkspaceId workspace, Optional<RunId> source,
      String signalName, Map<String, Object> values, String deliveryId,
      CausalChain chain, String correlationId) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(source, "source");
      Objects.requireNonNull(signalName, "signalName");
      Objects.requireNonNull(deliveryId, "deliveryId");
      Objects.requireNonNull(chain, "chain");
      Objects.requireNonNull(correlationId, "correlationId");
    }

    private EventStarts.Event event() {
      return new EventStarts.Event(workspace, EventDefinition.Type.SIGNAL,
          signalName, deliveryId, values, source.isPresent(), chain,
          correlationId);
    }
  }

  /**
   * As execuções à escuta do sinal: as que o receberam e as que já tinham
   * terminado, para quem difunde dizer a quem o sinal não chegou; e o que deu
   * cada Início inscrito nele.
   */
  public record Reach(List<RunId> received, List<RunId> closed,
      List<StartFiring> starts) {

    public Reach {
      received = List.copyOf(received);
      closed = List.copyOf(closed);
      starts = List.copyOf(starts);
    }

    public int subscribed() {
      return received.size() + closed.size();
    }

    /** Quantos Inícios abriram uma execução com o sinal. */
    public int started() {
      return (int) starts.stream().filter(StartFiring::started).count();
    }
  }

  private record Outcome(RunId run, boolean received) {
  }

  private final SignalSubscribers subscribers;
  private final SignalDelivery delivery;
  private final EventStarts starts;

  public BroadcastSignal(SignalSubscribers subscribers,
      SignalDelivery delivery, EventStarts starts) {
    this.subscribers = Objects.requireNonNull(subscribers, "subscribers");
    this.delivery = Objects.requireNonNull(delivery, "delivery");
    this.starts = Objects.requireNonNull(starts, "starts");
  }

  public Uni<Reach> execute(Command command) {
    Objects.requireNonNull(command, "command");
    SignalBroadcast broadcast = new SignalBroadcast(command.deliveryId(),
        command.signalName(), command.values());
    return listeners(command).flatMap(runs -> deliverTo(runs, broadcast))
        .flatMap(outcomes -> starts.fireEach(command.event())
            .map(firings -> reachOf(outcomes, firings)));
  }

  private Uni<List<RunId>> listeners(Command command) {
    return starts.firedBefore(command.workspace(), command.deliveryId())
        .map(started -> left(command.source(), started))
        .flatMap(left -> subscribers
            .hearing(command.workspace(), command.signalName())
            .map(runs -> runs.stream().filter(run -> !left.contains(run))
                .toList()));
  }

  private static Set<RunId> left(Optional<RunId> source,
      List<RecordedStart> started) {
    return Stream
        .concat(source.stream(), started.stream().map(RecordedStart::run))
        .collect(Collectors.toSet());
  }

  private Uni<List<Outcome>> deliverTo(List<RunId> runs,
      SignalBroadcast broadcast) {
    return Multi.createFrom().iterable(runs).onItem()
        .transformToUni(run -> delivery.deliver(run, broadcast)
            .map(received -> new Outcome(run, received)))
        .merge(CONCURRENCY).collect().asList();
  }

  private static Reach reachOf(List<Outcome> outcomes,
      List<StartFiring> starts) {
    Map<Boolean, List<RunId>> runs = outcomes.stream()
        .collect(Collectors.partitioningBy(Outcome::received,
            Collectors.mapping(Outcome::run, Collectors.toList())));
    return new Reach(runs.get(true), runs.get(false), starts);
  }
}
