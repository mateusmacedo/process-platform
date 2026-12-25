package dev.processplatform.rest.errors;

import org.jboss.logging.MDC;
import org.jboss.resteasy.reactive.server.ServerResponseFilter;

import jakarta.enterprise.inject.Instance;
import jakarta.ws.rs.container.ContainerResponseContext;

/**
 * Põe o código da recusa no MDC, de onde a linha {@code request_completed} do
 * pedido o leva em {@code mdc.code}, e o conta por quem o serviço tiver
 * ({@link RefusalCounter}): um {@code 409} passa a dizer qual regra recusou.
 *
 * <p>
 * NOTE: a recusa esperada continua sem linha própria; o código vai na do pedido,
 * que já existe. O {@link RequestIds} o tira no começo do pedido seguinte.
 */
public class RefusedRequests {

  static final String MDC_KEY = "code";

  private final Instance<RefusalCounter> counters;

  RefusedRequests(Instance<RefusalCounter> counters) {
    this.counters = counters;
  }

  @ServerResponseFilter
  public void register(ContainerResponseContext response) {
    if (response.getEntity() instanceof CodedReply reply) {
      MDC.put(MDC_KEY, reply.code());
      RequestRefusal refusal = new RequestRefusal(reply.code(),
          response.getStatus(), RequestRoutes.current());
      counters.forEach(counter -> counter.count(refusal));
    }
  }
}
