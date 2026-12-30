package dev.processplatform.access.adapters.in.rest;

import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.core.HttpHeaders;

import org.jboss.resteasy.reactive.server.ServerRequestFilter;

/** Guarda o método, o caminho e a rota do pedido para a chave de repetição. */
public class RequestRecording {

  private final IncomingRequest incoming;

  RequestRecording(IncomingRequest incoming) {
    this.incoming = incoming;
  }

  @ServerRequestFilter
  public void remember(ContainerRequestContext request, HttpHeaders headers) {
    incoming.start(request.getMethod(), request.getUriInfo().getPath(),
        RequestCapture.routeOf(request, headers));
  }
}
