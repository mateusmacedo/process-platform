package dev.processplatform.run.adapters.in.rest;

import java.util.Map;
import jakarta.enterprise.context.RequestScoped;
import org.jboss.logging.Logger;
import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.outbox.LogContext;
import dev.processplatform.outbox.MetricLines;
import dev.processplatform.run.core.application.service.MigrationKey;

/**
 * Por onde passa a chave de cada gravação de migração: junta a ela o resumo do
 * pedido e registra a repetição respondida pelo recibo, sem a chave e sem o
 * corpo.
 *
 * <p>
 * NOTE: o cabeçalho ausente ou fora do formato é recusado antes, pela validação
 * da rota.
 */
@RequestScoped
public class KeyedRequests {

  private static final String OPERATION = "operation";

  private static final Logger LOG = Logger.getLogger(KeyedRequests.class);
  private static final MetricLines METRICS = MetricLines.ofThisApplication();

  private final IncomingRequest incoming;

  KeyedRequests(IncomingRequest incoming) {
    this.incoming = incoming;
  }

  /**
   * NOTE: lido na thread do pedido; o aviso de repetição roda fora dela, com as
   * chaves de log da rota já guardadas.
   */
  MigrationKey keyFor(String operation, String key) {
    Map<String, String> route = incoming.route();
    return new MigrationKey(new IdempotencyKey(key), incoming.hash(),
        () -> recordReplay(route, operation));
  }

  private static void recordReplay(Map<String, String> route,
      String operation) {
    LogContext.during(route,
        () -> LOG.infof("Request replayed operation=%s", operation));
    METRICS.count(MetricLines.REPLAYED_REQUESTS, 1,
        Map.of(OPERATION, operation));
  }
}
