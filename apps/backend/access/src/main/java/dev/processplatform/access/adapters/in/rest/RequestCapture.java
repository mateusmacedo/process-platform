package dev.processplatform.access.adapters.in.rest;

import java.util.Map;

import org.jboss.resteasy.reactive.server.ServerRequestFilter;
import org.jboss.resteasy.reactive.server.ServerResponseFilter;

import dev.processplatform.outbox.LogContext;
import dev.processplatform.rest.errors.ErrorReplies;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MultivaluedMap;

/**
 * Põe no MDC as chaves de correlação da rota (o workspace do caminho e o
 * {@code requestId} como {@code operationId}) e as tira do MDC na resposta.
 *
 * <p>
 * NOTE: toda rota deste serviço chama o workspace de {@code id} no caminho; o
 * log procura {@code workspaceId}.
 */
public class RequestCapture {

  private static final String WORKSPACE_PARAMETER = "id";

  @ServerRequestFilter
  public void capture(ContainerRequestContext request, HttpHeaders headers) {
    LogContext.fill(routeOf(request, headers));
  }

  @ServerResponseFilter
  public void release() {
    LogContext.clear();
  }

  static Map<String, String> routeOf(ContainerRequestContext request,
      HttpHeaders headers) {
    MultivaluedMap<String, String> parameters = request.getUriInfo()
        .getPathParameters();
    return LogContext.ofRoute(key -> parameterOf(parameters, key),
        ErrorReplies.requestId(headers));
  }

  private static String parameterOf(MultivaluedMap<String, String> parameters,
      String key) {
    if (LogContext.WORKSPACE_ID.equals(key)) {
      return parameters.getFirst(WORKSPACE_PARAMETER);
    }
    return parameters.getFirst(key);
  }
}
