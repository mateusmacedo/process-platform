package dev.processplatform.rest.errors;

import jakarta.enterprise.inject.Instance;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.Response;

import org.eclipse.microprofile.config.ConfigProvider;
import org.jboss.logging.Logger;
import org.jboss.resteasy.reactive.server.ServerExceptionMapper;

/**
 * Responde a {@link AccessRefused}. A indisponibilidade é registrada e contada
 * aqui, uma vez por resposta; a recusa da sessão ou da pessoa segue a das
 * outras recusas, na linha do pedido e na medida delas
 * ({@link RefusedRequests}).
 */
public class AccessRefusedMapper {

  private static final Logger LOG = Logger.getLogger(AccessRefusedMapper.class);
  private static final int UNAVAILABLE = 503;

  private final Instance<AccessFailureCounter> counters;

  AccessRefusedMapper(Instance<AccessFailureCounter> counters) {
    this.counters = counters;
  }

  @ServerExceptionMapper
  public Response refused(AccessRefused refused, HttpHeaders headers) {
    if (refused.status() == UNAVAILABLE) {
      report(refused.reason(), ErrorReplies.requestId(headers));
    }
    return ErrorReplies.reply(refused.status(), refused.code(),
        refused.getMessage(), headers);
  }

  // WHY: a linha leva o motivo, e não a exceção, porque a mensagem de uma falha
  // de leitura pode citar o corpo que o access respondeu.
  private void report(String reason, String requestId) {
    String service = ConfigProvider.getConfig()
        .getOptionalValue("quarkus.application.name", String.class)
        .orElse("unknown");
    LOG.warnf("Access unavailable service=%s reason=%s requestId=%s", service,
        reason, requestId);
    counters.forEach(counter -> counter.countUnavailable(reason));
  }
}
