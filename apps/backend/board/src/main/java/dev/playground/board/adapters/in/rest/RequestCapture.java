package dev.playground.board.adapters.in.rest;

import dev.playground.rest.errors.ErrorReplies;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.core.HttpHeaders;
import org.jboss.resteasy.reactive.server.ServerRequestFilter;

/** Guarda o método, o caminho e o {@code requestId} do pedido em curso. */
public class RequestCapture {

  private final IncomingRequest incoming;

  RequestCapture(IncomingRequest incoming) {
    this.incoming = incoming;
  }

  @ServerRequestFilter
  public void capture(ContainerRequestContext request, HttpHeaders headers) {
    incoming.start(request.getMethod(), request.getUriInfo().getPath(),
        ErrorReplies.requestId(headers));
  }
}
