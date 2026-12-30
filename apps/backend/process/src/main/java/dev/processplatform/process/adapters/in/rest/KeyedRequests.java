package dev.processplatform.process.adapters.in.rest;

import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.outbox.LogContext;
import dev.processplatform.outbox.MetricLines;
import dev.processplatform.process.core.application.service.CommandKey;
import jakarta.enterprise.context.RequestScoped;
import org.jboss.logging.Logger;

/**
 * Por onde passa a chave de cada gravação: junta a ela os resumos do pedido e
 * registra a repetição respondida pelo recibo, sem a chave e sem o corpo. A
 * recusa da chave usada em outro pedido é contada com as demais recusas.
 *
 * <p>
 * NOTE: o cabeçalho ausente ou fora do formato é recusado antes, pela validação
 * da rota.
 */
@RequestScoped
public class KeyedRequests {

  static final String HEADER = "Idempotency-Key";
  static final String FORMAT = "[\\x21-\\x7E]{1,128}";
  static final String REFUSED = "O mesmo pedido ainda está em andamento"
      + " (conflict), ou a Idempotency-Key já foi usada em outro pedido"
      + " (idempotency_key_reused)";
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
  CommandKey keyFor(String operation, String key) {
    return tracked(operation, key).key();
  }

  /** A chave da gravação que deixa linha própria, só quando grava de fato. */
  Tracked tracked(String operation, String key) {
    Map<String, String> route = incoming.route();
    AtomicBoolean repeated = new AtomicBoolean();
    CommandKey command = new CommandKey(new IdempotencyKey(key),
        incoming.hash(), incoming.pathHash(), () -> {
          repeated.set(true);
          recordReplay(route, operation);
        });
    return new Tracked(command, route, repeated);
  }

  record Tracked(CommandKey key, Map<String, String> route,
      AtomicBoolean repeated) {

    void logUnlessReplayed(Runnable line) {
      if (!repeated.get()) {
        LogContext.during(route, line);
      }
    }
  }

  private static void recordReplay(Map<String, String> route,
      String operation) {
    LogContext.during(route,
        () -> LOG.infof("Request replayed operation=%s", operation));
    METRICS.count(MetricLines.REPLAYED_REQUESTS, 1,
        Map.of(OPERATION, operation));
  }
}
