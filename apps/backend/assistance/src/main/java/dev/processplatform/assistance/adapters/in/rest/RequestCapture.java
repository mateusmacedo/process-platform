package dev.processplatform.assistance.adapters.in.rest;

import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.core.HttpHeaders;

import org.jboss.resteasy.reactive.server.ServerRequestFilter;
import org.jboss.resteasy.reactive.server.ServerResponseFilter;

import dev.processplatform.outbox.LogContext;
import dev.processplatform.rest.errors.ErrorReplies;

/** Leva a rota e o identificador do pedido às linhas de log. */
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
