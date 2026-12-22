package dev.processplatform.process.adapters.in.rest;

import java.lang.reflect.Method;

import org.eclipse.microprofile.jwt.JsonWebToken;
import org.jboss.resteasy.reactive.server.ServerRequestFilter;

import dev.processplatform.rest.errors.ErrorReplies;
import jakarta.ws.rs.container.ResourceInfo;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.Response;

/**
 * Deixa o client de máquina do {@code run} chamar só as rotas marcadas com
 * {@link OpenToMachine}; nas outras, o token dele recusa com 403, antes de a
 * rota rodar. O token da pessoa passa como antes.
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

  private static boolean isOpen(Method method) {
    return method != null && method.isAnnotationPresent(OpenToMachine.class);
  }
}
