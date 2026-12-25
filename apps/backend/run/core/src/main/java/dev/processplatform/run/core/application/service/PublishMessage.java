package dev.processplatform.run.core.application.service;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.run.core.domain.model.AddressedMessage;
import dev.processplatform.run.core.domain.model.MessageResult;
import dev.processplatform.run.core.domain.model.MessageTarget;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.MessageDelivery;
import dev.processplatform.run.core.domain.port.out.MessageDestinations;
import dev.processplatform.run.core.domain.port.out.MessageWaits;
import io.smallrye.mutiny.Uni;

/**
 * Entrega pelo nome a mensagem que outra execução enviou
 * ({@code run.message-sent.v1}) ou que um sistema de fora publicou
 * ({@code run.message-publication-requested.v1}): só quando há exatamente uma
 * espera por ela no workspace (ADR 0057). Com nenhuma, ela não vai a ninguém;
 * com mais de uma, é ambígua, e ninguém a recebe.
 *
 * <p>
 * NOTE: as esperas da execução que enviou ficam de fora, porque a mensagem do
 * BPMN é uma comunicação entre participantes.
 */
public final class PublishMessage {

  public record Command(WorkspaceId workspace, Optional<RunId> source,
      String messageName, Map<String, Object> values, String messageId,
      String deliveryId) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(source, "source");
      Objects.requireNonNull(messageName, "messageName");
      Objects.requireNonNull(messageId, "messageId");
      Objects.requireNonNull(deliveryId, "deliveryId");
    }

    private AddressedMessage to(MessageTarget target) {
      return new AddressedMessage(messageId, deliveryId,
          target.activation().value(), messageName, values);
    }
  }

  /**
   * No que deu a mensagem: o resultado, quantas esperas havia por ela e a que
   * foi escolhida, quando havia uma só.
   */
  public record Outcome(MessageResult result, int waits,
      Optional<MessageTarget> target) {

    public Outcome {
      Objects.requireNonNull(result, "result");
      Objects.requireNonNull(target, "target");
    }

    private static Outcome withoutTarget(int waits) {
      MessageResult result = waits == 0
          ? MessageResult.NOT_WAITING
          : MessageResult.AMBIGUOUS;
      return new Outcome(result, waits, Optional.empty());
    }
  }

  private final MessageWaits waits;
  private final MessageDestinations destinations;
  private final MessageDelivery delivery;

  public PublishMessage(MessageWaits waits, MessageDestinations destinations,
      MessageDelivery delivery) {
    this.waits = Objects.requireNonNull(waits, "waits");
    this.destinations = Objects.requireNonNull(destinations, "destinations");
    this.delivery = Objects.requireNonNull(delivery, "delivery");
  }

  public Uni<Outcome> execute(Command command) {
    Objects.requireNonNull(command, "command");
    return destinations.of(command.workspace(), command.messageId())
        .flatMap(settled -> settled.isPresent()
            ? deliverTo(settled.get(), command)
            : choose(command));
  }

  /**
   * Escolhe a espera entre todas as inscritas no nome.
   *
   * <p>
   * NOTE: é aqui que as chaves de correlação entram: elas filtram as esperas
   * antes da contagem, e a mensagem sem espera passa a ser guardada pelo prazo
   * dela.
   */
  private Uni<Outcome> choose(Command command) {
    return waits.awaiting(command.workspace(), command.messageName())
        .map(found -> outside(command.source(), found))
        .flatMap(found -> found.size() == 1
            ? settle(found.getFirst(), command)
            : Uni.createFrom().item(Outcome.withoutTarget(found.size())));
  }

  private static List<MessageTarget> outside(Optional<RunId> source,
      List<MessageTarget> found) {
    return found.stream()
        .filter(target -> !source.equals(Optional.of(target.run()))).toList();
  }

  private Uni<Outcome> settle(MessageTarget chosen, Command command) {
    return destinations
        .settle(command.workspace(), command.messageId(), chosen)
        .flatMap(target -> deliverTo(target, command));
  }

  private Uni<Outcome> deliverTo(MessageTarget target, Command command) {
    return delivery.deliver(target.run(), command.to(target))
        .map(verdict -> new Outcome(MessageResult.of(verdict), 1,
            Optional.of(target)));
  }
}
