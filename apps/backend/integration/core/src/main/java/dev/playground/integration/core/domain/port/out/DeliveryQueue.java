package dev.playground.integration.core.domain.port.out;

import dev.playground.integration.core.domain.model.DeliveryAttempt;
import io.smallrye.mutiny.Uni;

/**
 * A fila das tentativas de envio. Quem publica é o fan-out e a varredura; quem
 * consome é a função de entrega.
 */
public interface DeliveryQueue {

  Uni<Void> publish(DeliveryAttempt attempt);
}
