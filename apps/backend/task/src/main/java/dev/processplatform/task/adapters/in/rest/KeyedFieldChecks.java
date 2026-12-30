package dev.processplatform.task.adapters.in.rest;

import java.util.Map;
import jakarta.enterprise.context.RequestScoped;
import org.jboss.logging.Logger;
import dev.processplatform.idempotency.ConcealedRequest;
import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.outbox.LogContext;
import dev.processplatform.outbox.MetricLines;
import dev.processplatform.task.core.application.service.CheckTaskField;

/**
 * Junta à chave da conferência o resumo do pedido e registra a repetição
 * respondida pelo recibo, sem a chave, o campo nem o valor.
 */
@RequestScoped
public class KeyedFieldChecks {

  private static final String OPERATION = "checkTaskField";

  private static final Logger LOG = Logger.getLogger(KeyedFieldChecks.class);
  private static final MetricLines METRICS = MetricLines.ofThisApplication();

  private final IncomingRequest incoming;

  KeyedFieldChecks(IncomingRequest incoming) {
    this.incoming = incoming;
  }

  /**
   * NOTE: lido na thread do pedido; o aviso de repetição roda fora dela, com as
   * chaves de log da rota já guardadas.
   */
  CheckTaskField.Key keyFor(String key) {
    Map<String, String> route = incoming.route();
    ConcealedRequest request = ConcealedRequest.of(new IdempotencyKey(key),
        incoming.hash());
    return new CheckTaskField.Key(request.key(), request.requestHash(),
        () -> recordReplay(route), failure -> recordUnkept(route, failure));
  }

  /** WHY: só o tipo da falha, para nada do pedido chegar ao log. */
  private static void recordUnkept(Map<String, String> route,
      Throwable failure) {
    LogContext.during(route,
        () -> LOG.warnf(
            "Field verdict answered without keeping it operation=%s error=%s",
            OPERATION, failure.getClass().getSimpleName()));
    METRICS.count(MetricLines.UNKEPT_VERDICTS, 1,
        Map.of("operation", OPERATION));
  }

  private static void recordReplay(Map<String, String> route) {
    LogContext.during(route,
        () -> LOG.infof("Request replayed operation=%s", OPERATION));
    METRICS.count(MetricLines.REPLAYED_REQUESTS, 1,
        Map.of("operation", OPERATION));
  }
}
