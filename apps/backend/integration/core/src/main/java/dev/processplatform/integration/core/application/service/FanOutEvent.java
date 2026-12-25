package dev.processplatform.integration.core.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.integration.core.domain.model.DeliveryAttempt;
import dev.processplatform.integration.core.domain.model.DeliveryId;
import dev.processplatform.integration.core.domain.model.WebhookDelivery;
import dev.processplatform.integration.core.domain.model.WebhookEvent;
import dev.processplatform.integration.core.domain.model.WebhookSubscription;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.integration.core.domain.port.out.DeliveryQueue;
import dev.processplatform.integration.core.domain.port.out.WebhookDeliveries;
import dev.processplatform.integration.core.domain.port.out.WebhookSubscriptions;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;

/**
 * Leva um evento do barramento às inscrições que o assinam: uma entrega por
 * inscrição ligada, e uma tentativa na fila para cada uma. Um evento de tipo
 * que
 * o serviço não assina, ou um workspace sem inscrição, não faz nada.
 *
 * <p>
 * WHY: a entrega repetida da fila não duplica nada, porque o id da entrega sai
 * do par (inscrição, evento) e a criação só grava se a chave estiver livre. A
 * tentativa vai para a fila mesmo quando a entrega já existia: a primeira
 * tentativa pode ter morrido antes de sair, e a repetição a recupera.
 */
public final class FanOutEvent {

  public record InboundEvent(String eventId, String type, WorkspaceId workspace,
      Instant occurredAt, String data) {

    public InboundEvent {
      Objects.requireNonNull(eventId, "eventId");
      Objects.requireNonNull(type, "type");
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(occurredAt, "occurredAt");
      Objects.requireNonNull(data, "data");
    }
  }

  private final WebhookSubscriptions subscriptions;
  private final WebhookDeliveries deliveries;
  private final DeliveryQueue queue;
  private final Clock clock;

  public FanOutEvent(WebhookSubscriptions subscriptions,
      WebhookDeliveries deliveries, DeliveryQueue queue, Clock clock) {
    this.subscriptions = Objects.requireNonNull(subscriptions, "subscriptions");
    this.deliveries = Objects.requireNonNull(deliveries, "deliveries");
    this.queue = Objects.requireNonNull(queue, "queue");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  /** Quantas inscrições receberam o evento. */
  public Uni<Integer> execute(InboundEvent event) {
    Optional<WebhookEvent> eventType = WebhookEvent
        .ofBusType(event.type());
    if (eventType.isEmpty()) {
      return Uni.createFrom().item(0);
    }
    Instant now = clock.instant();
    return subscriptions.listIn(event.workspace())
        .map(all -> matching(all, eventType.get()))
        .flatMap(matching -> Multi.createFrom().iterable(matching)
            .onItem().transformToUniAndConcatenate(
                subscription -> deliver(event, eventType.get(), subscription,
                    now))
            .collect().asList()
            .map(List::size));
  }

  private static List<WebhookSubscription> matching(
      List<WebhookSubscription> all, WebhookEvent eventType) {
    return all.stream()
        .filter(subscription -> subscription.definition().enabled())
        .filter(subscription -> !subscription.removalPending())
        .filter(subscription -> subscription.definition().events()
            .contains(eventType))
        .toList();
  }

  private Uni<Boolean> deliver(InboundEvent event, WebhookEvent eventType,
      WebhookSubscription subscription, Instant now) {
    DeliveryId id = DeliveryId.forEvent(event.occurredAt(), subscription.id(),
        event.eventId());
    WebhookDelivery delivery = WebhookDelivery.pending(id, event.workspace(),
        subscription.id(), event.eventId(), eventType, event.occurredAt(),
        event.data(), now);
    return deliveries.createIfAbsent(delivery)
        .flatMap(ignored -> queue.publish(DeliveryAttempt.of(delivery)))
        .replaceWith(Boolean.TRUE);
  }
}
