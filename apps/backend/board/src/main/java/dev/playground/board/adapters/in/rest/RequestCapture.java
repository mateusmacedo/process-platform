package dev.playground.board.adapters.in.rest;

import dev.playground.outbox.LogContext;
import dev.playground.rest.errors.ErrorReplies;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MultivaluedMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jboss.resteasy.reactive.server.ServerRequestFilter;
import org.jboss.resteasy.reactive.server.ServerResponseFilter;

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
    LogContext.fill(logFieldsOf(request.getUriInfo().getPathParameters(),
        requestId));
  }

  @ServerResponseFilter
  public void release() {
    LogContext.clear();
  }

  static Map<String, String> logFieldsOf(
      MultivaluedMap<String, String> pathParameters, String requestId) {
    Map<String, String> fields = new HashMap<>();
    for (String key : List.of(LogContext.WORKSPACE_ID, LogContext.CARD_ID,
        LogContext.RUN_ID)) {
      fields.put(key, pathParameters.getFirst(key));
    }
    fields.put(LogContext.OPERATION_ID, requestId);
    return fields;
  }
}
