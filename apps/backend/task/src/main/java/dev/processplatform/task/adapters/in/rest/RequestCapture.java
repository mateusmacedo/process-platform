package dev.processplatform.task.adapters.in.rest;

import java.util.Map;
import org.jboss.resteasy.reactive.server.ServerRequestFilter;
import org.jboss.resteasy.reactive.server.ServerResponseFilter;

import dev.processplatform.outbox.LogContext;
import dev.processplatform.rest.errors.ErrorReplies;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.core.HttpHeaders;

/**
 * Guarda o método, o caminho e o {@code requestId} do pedido em curso, e põe
 * no MDC as chaves de correlação da rota (o workspace, o cartão e a execução
 * do caminho, e o {@code requestId} como {@code operationId}, a correlação
 * dos fatos que o pedido grava), e as tira do MDC na resposta.
 */
public class RequestCapture {

  private final IncomingRequest incoming;

  RequestCapture(IncomingRequest incoming) {
    this.incoming = incoming;
  }

  @ServerRequestFilter
  public void capture(ContainerRequestContext request, HttpHeaders headers) {
    String requestId = ErrorReplies.requestId(headers);
    incoming.start(request.getMethod(), request.getUriInfo().getPath(),
        requestId);
    Map<String, String> route = LogContext.ofRoute(
        request.getUriInfo().getPathParameters()::getFirst, requestId);
    incoming.route(route);
    LogContext.fill(route);
  }

  @ServerResponseFilter
  public void release() {
    LogContext.clear();
  }
}
