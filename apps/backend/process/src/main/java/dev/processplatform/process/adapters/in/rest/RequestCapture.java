package dev.processplatform.process.adapters.in.rest;

import org.jboss.resteasy.reactive.server.ServerRequestFilter;
import org.jboss.resteasy.reactive.server.ServerResponseFilter;

import dev.processplatform.outbox.LogContext;
import dev.processplatform.rest.errors.ErrorReplies;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.core.HttpHeaders;

/**
 * Põe no MDC as chaves de correlação da rota (o workspace do caminho e o
 * {@code requestId} como {@code operationId}) e as tira do MDC na resposta.
 */
public class RequestCapture {

  @ServerRequestFilter
  public void capture(ContainerRequestContext request, HttpHeaders headers) {
    LogContext.fill(LogContext.ofRoute(
        request.getUriInfo().getPathParameters()::getFirst,
        ErrorReplies.requestId(headers)));
  }

  @ServerResponseFilter
  public void release() {
    LogContext.clear();
  }
}
