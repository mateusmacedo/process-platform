package dev.processplatform.access.adapters.in.rest;

import java.util.Map;
import java.util.function.Function;

import jakarta.enterprise.context.RequestScoped;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.application.service.CommandKey;
import dev.processplatform.access.core.application.service.Replayable;
import dev.processplatform.access.core.domain.port.out.ReceiptContended;
import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.outbox.LogContext;
import dev.processplatform.outbox.MetricLines;
import io.smallrye.mutiny.Uni;
import org.jboss.logging.Logger;

/**
 * Por onde passa cada gravação: exige a chave de repetição e registra a
 * repetição reconhecida e o pedido que ainda está em andamento, sem a chave e
 * sem o corpo. A recusa da chave usada em outro pedido é contada com as demais
 * recusas.
 */
@RequestScoped
public class KeyedRequests {

  static final String HEADER = "Idempotency-Key";
  private static final String OPERATION = "operation";
  private static final String MISSING = "O cabeçalho " + HEADER
      + " é obrigatório";
  private static final Logger LOG = Logger.getLogger(KeyedRequests.class);
  private static final MetricLines METRICS = MetricLines.ofThisApplication();

  private final IncomingRequest incoming;

  KeyedRequests(IncomingRequest incoming) {
    this.incoming = incoming;
  }

  <T> Uni<Replayable<T>> run(String operation, String key,
      Function<CommandKey, Uni<Replayable<T>>> command) {
    Map<String, String> route = incoming.route();
    String hash = incoming.hash();
    return Uni.createFrom().deferred(() -> command.apply(keyOf(key, hash)))
        .invoke(answer -> {
          if (answer.replayed()) {
            record(route, "Request replayed operation=%s",
                MetricLines.REPLAYED_REQUESTS, operation);
          }
        }).onFailure(ReceiptContended.class)
        .invoke(() -> record(route, "Request in progress operation=%s",
            MetricLines.REQUESTS_IN_PROGRESS, operation));
  }

  /**
   * A linha da repetição que respondeu sem refazer os passos fora do serviço,
   * com o motivo. O contexto da rota é lido na chamada, e a linha sai quando o
   * devolvido é executado.
   */
  Runnable skippedSteps(String operation, String reason) {
    Map<String, String> route = incoming.route();
    return () -> LogContext.during(route,
        () -> LOG.infof("Provider steps skipped operation=%s reason=%s",
            operation, reason));
  }

  private static CommandKey keyOf(String key, String requestHash) {
    if (key == null) {
      throw AccessError.invalidInput(MISSING);
    }
    return new CommandKey(new IdempotencyKey(key), requestHash);
  }

  private static void record(Map<String, String> route, String line,
      String measure, String operation) {
    LogContext.during(route, () -> LOG.infof(line, operation));
    METRICS.count(measure, 1, Map.of(OPERATION, operation));
  }
}
