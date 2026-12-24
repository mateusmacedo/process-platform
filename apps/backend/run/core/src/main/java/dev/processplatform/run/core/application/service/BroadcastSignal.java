package dev.processplatform.run.core.application.service;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.SignalBroadcast;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.SignalDelivery;
import dev.processplatform.run.core.domain.port.out.SignalSubscribers;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;

/**
 * Difunde um sinal às execuções do workspace que o escutam
 * ({@code run.signal-thrown.v1} e
 * {@code run.signal-publication-requested.v1}). Sem ninguém à escuta, o sinal
 * se perde, como no BPMN.
 *
 * <p>
 * NOTE: a execução que lançou fica de fora, porque o interpretador dela já
 * entregou o sinal às próprias capturas.
 *
 * <p>
 * NOTE: a falha de uma entrega falha o comando inteiro, e a mensagem é
 * reentregue; quem já recebeu ignora a repetição pelo {@code deliveryId}.
 */
public final class BroadcastSignal {

  static final int CONCURRENCY = 8;

  public record Command(WorkspaceId workspace, Optional<RunId> source,
      String signalName, Map<String, Object> values, String deliveryId) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(source, "source");
      Objects.requireNonNull(signalName, "signalName");
      Objects.requireNonNull(deliveryId, "deliveryId");
    }
  }

  /**
   * As execuções à escuta do sinal: as que o receberam e as que já tinham
   * terminado, para quem difunde dizer a quem o sinal não chegou.
   */
  public record Reach(List<RunId> received, List<RunId> closed) {

    public Reach {
      received = List.copyOf(received);
      closed = List.copyOf(closed);
    }

    public int subscribed() {
      return received.size() + closed.size();
    }
  }

  private record Outcome(RunId run, boolean received) {
  }

  private final SignalSubscribers subscribers;
  private final SignalDelivery delivery;

  public BroadcastSignal(SignalSubscribers subscribers,
      SignalDelivery delivery) {
    this.subscribers = Objects.requireNonNull(subscribers, "subscribers");
    this.delivery = Objects.requireNonNull(delivery, "delivery");
  }

  public Uni<Reach> execute(Command command) {
    Objects.requireNonNull(command, "command");
    SignalBroadcast broadcast = new SignalBroadcast(command.deliveryId(),
        command.signalName(), command.values());
    return subscribers.hearing(command.workspace(), command.signalName())
        .map(runs -> runs.stream()
            .filter(run -> !command.source().equals(Optional.of(run)))
            .toList())
        .flatMap(runs -> deliverTo(runs, broadcast));
  }

  private Uni<Reach> deliverTo(List<RunId> runs, SignalBroadcast broadcast) {
    return Multi.createFrom().iterable(runs).onItem()
        .transformToUni(run -> delivery.deliver(run, broadcast)
            .map(received -> new Outcome(run, received)))
        .merge(CONCURRENCY).collect().asList()
        .map(BroadcastSignal::reachOf);
  }

  private static Reach reachOf(List<Outcome> outcomes) {
    Map<Boolean, List<RunId>> runs = outcomes.stream()
        .collect(Collectors.partitioningBy(Outcome::received,
            Collectors.mapping(Outcome::run, Collectors.toList())));
    return new Reach(runs.get(true), runs.get(false));
  }
}
