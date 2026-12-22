package dev.processplatform.integration.core.application.service;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;

import dev.processplatform.integration.core.domain.model.DeliveryAttempt;
import dev.processplatform.integration.core.domain.model.RetryPolicy;
import dev.processplatform.integration.core.domain.model.WebhookDelivery;
import dev.processplatform.integration.core.domain.port.out.DeliveryQueue;
import dev.processplatform.integration.core.domain.port.out.WebhookDeliveries;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;

/**
 * Republica as tentativas vencidas. Cada entrega vencida é reservada antes de
 * sair para a fila: a reserva empurra a próxima tentativa para o fim do
 * arrendamento, e a varredura seguinte não a pega de novo.
 *
 * <p>
 * WHY: a reserva é uma escrita condicional sobre a data vencida. Duas
 * varreduras
 * que leem a mesma entrega não republicam as duas; e se a mensagem se perder
 * depois da reserva, o arrendamento expira e a entrega volta a vencer, sem
 * perda.
 */
public final class SweepDueDeliveries {

  public static final int DEFAULT_LIMIT = 50;

  private final WebhookDeliveries deliveries;
  private final DeliveryQueue queue;
  private final Clock clock;
  private final int limit;

  public SweepDueDeliveries(WebhookDeliveries deliveries, DeliveryQueue queue,
      Clock clock, int limit) {
    this.deliveries = Objects.requireNonNull(deliveries, "deliveries");
    this.queue = Objects.requireNonNull(queue, "queue");
    this.clock = Objects.requireNonNull(clock, "clock");
    if (limit < 1) {
      throw new IllegalArgumentException("o limite da varredura é positivo");
    }
    this.limit = limit;
  }

  /** Quantas entregas vencidas foram republicadas nesta varredura. */
  public Uni<Integer> execute() {
    Instant now = clock.instant();
    return deliveries.due(now, limit)
        .flatMap(due -> Multi.createFrom().iterable(List.copyOf(due))
            .onItem()
            .transformToUniAndConcatenate(delivery -> reserve(delivery, now))
            .collect().asList()
            .map(reserved -> (int) reserved.stream()
                .filter(Boolean::booleanValue).count()));
  }

  private Uni<Boolean> reserve(WebhookDelivery due, Instant now) {
    WebhookDelivery reserved = due.reserved(
        now.plus(RetryPolicy.LEASE).truncatedTo(ChronoUnit.MILLIS));
    return deliveries.replace(due, reserved)
        .flatMap(written -> Boolean.TRUE.equals(written)
            ? queue.publish(DeliveryAttempt.of(reserved))
                .replaceWith(Boolean.TRUE)
            : Uni.createFrom().item(Boolean.FALSE));
  }
}
