package dev.processplatform.board.adapters.in.rest;

import java.util.Map;
import java.util.Objects;

import org.jboss.resteasy.reactive.server.ServerResponseFilter;
import org.jboss.resteasy.reactive.server.SimpleResourceInfo;

import dev.processplatform.outbox.MetricLines;
import jakarta.inject.Inject;
import jakarta.ws.rs.container.ContainerResponseContext;

/**
 * Mede a duração do pedido de movimento de cartão, do começo do pedido até a
 * resposta, como a medida {@code CardMoveLatency} (EMF), com o status da
 * resposta fora das dimensões.
 */
public class MoveLatency {

  private static final String MOVE = "move";

  private final IncomingRequest incoming;
  private final MetricLines metrics;

  @Inject
  MoveLatency(IncomingRequest incoming) {
    this(incoming, MetricLines.ofThisApplication());
  }

  MoveLatency(IncomingRequest incoming, MetricLines metrics) {
    this.incoming = Objects.requireNonNull(incoming, "incoming");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
  }

  @ServerResponseFilter
  public void measure(SimpleResourceInfo resource,
      ContainerResponseContext response) {
    if (!isCardMove(resource)) {
      return;
    }
    metrics.milliseconds(MetricLines.CARD_MOVE_LATENCY, incoming.elapsed(),
        Map.of("status", Integer.toString(response.getStatus())));
  }

  private static boolean isCardMove(SimpleResourceInfo resource) {
    return resource != null
        && CardsResource.class.equals(resource.getResourceClass())
        && MOVE.equals(resource.getMethodName());
  }
}
