package dev.processplatform.rest.errors;

import java.util.UUID;
import java.util.regex.Pattern;

import org.jboss.logging.MDC;

import io.quarkus.vertx.http.runtime.filters.Filters;
import io.vertx.ext.web.RoutingContext;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;

/**
 * Dá um id a cada pedido HTTP, antes da autenticação: o {@code X-Request-Id}
 * recebido, quando o formato é aceito, ou um gerado. O id fica no cabeçalho do
 * pedido, de onde o corpo de erro, os fatos gravados e os clientes REST o leem,
 * e no MDC, que o leva a cada linha do log.
 */
@ApplicationScoped
public class RequestIds {

  static final String HEADER = "X-Request-Id";
  static final String MDC_KEY = "requestId";

  /**
   * WHY: o valor vem de fora e vai para o log e para os fatos gravados; o BFF
   * aceita o mesmo formato, para nenhum dos dois trocar o id que o outro usou.
   */
  private static final Pattern ACCEPTED = Pattern
      .compile("[A-Za-z0-9._-]{1,64}");

  /** WHY: a autenticação do Quarkus tem prioridade 200, e a maior vem antes. */
  private static final int BEFORE_AUTHENTICATION = 1000;

  void register(@Observes Filters filters) {
    filters.register(RequestIds::assign, BEFORE_AUTHENTICATION);
  }

  private static void assign(RoutingContext exchange) {
    String id = accepted(exchange.request().getHeader(HEADER));
    exchange.request().headers().set(HEADER, id);
    MDC.put(MDC_KEY, id);
    MDC.remove(RefusedRequests.MDC_KEY);
    exchange.put(RequestRoutes.KEY, RequestRoutes.UNMATCHED);
    exchange.next();
  }

  static String accepted(String received) {
    if (received != null && ACCEPTED.matcher(received).matches()) {
      return received;
    }
    return UUID.randomUUID().toString();
  }
}
