package dev.processplatform.process.adapters.in.rest;

import java.lang.annotation.Annotation;
import java.lang.reflect.Method;

import org.eclipse.microprofile.jwt.JsonWebToken;
import org.jboss.resteasy.reactive.server.ServerRequestFilter;

import dev.processplatform.rest.errors.ErrorReplies;
import jakarta.ws.rs.container.ResourceInfo;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.Response;

/**
 * Deixa cada client de máquina chamar só as rotas dele, o do {@code run} as
 * marcadas com {@link OpenToMachine} e o do {@code activity-worker} as marcadas
 * com {@link OpenToActivityWorker}; nas outras, o token recusa com 403, antes de
 * a rota rodar. O token da pessoa passa como antes.
 */
public class MachineCallers {

  private static final int FORBIDDEN = 403;
  private static final String CLOSED = "Esta rota não aceita o client de"
      + " máquina.";

  private final TokenClients clients;
  private final JsonWebToken token;

  MachineCallers(TokenClients clients, JsonWebToken token) {
    this.clients = clients;
    this.token = token;
  }

  @ServerRequestFilter
  public Response onlyOpenRoutes(ResourceInfo resource, HttpHeaders headers) {
    if (!clients.isMachine(token) || isOpen(resource.getResourceMethod())) {
      return null;
    }
    return ErrorReplies.reply(FORBIDDEN, "forbidden", CLOSED, headers);
  }

  private boolean isOpen(Method method) {
    Class<? extends Annotation> opening = clients.isActivityWorker(token)
        ? OpenToActivityWorker.class
        : OpenToMachine.class;
    return method != null && method.isAnnotationPresent(opening);
  }
}
