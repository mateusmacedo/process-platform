package dev.processplatform.outbox;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.time.Duration;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import org.jboss.logging.Logger;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestStreamHandler;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import jakarta.inject.Inject;
import jakarta.inject.Named;

/**
 * A função {@code sweep} (ADR 0040), acionada pela agenda do
 * {@code serverless.yml} e escolhida por {@code QUARKUS_LAMBDA_HANDLER}: roda
 * a varredura da outbox e responde o resumo. O evento da agenda não traz
 * nada que ela use.
 *
 * <p>
 * WHY: a falha (do barramento ou da tabela) para a varredura e fica no log,
 * uma vez; a execução seguinte, um minuto depois, tenta de novo o que ficou
 * pendente, então a invocação não falha para a Lambda repetir.
 *
 * <p>
 * NOTE: cada execução abre o span dela, {@code process sweep}, sem link,
 * porque nenhum fato a causa (ADR 0055); a mensagem republicada leva o
 * contexto que o item guardou, e não o da varredura.
 *
 * <p>
 * NOTE: descoberto só pela aplicação que indexa a lib, como o
 * {@link PublisherHandler}.
 */
@Named(SweepHandler.FUNCTION)
public class SweepHandler implements RequestStreamHandler {

  static final String FUNCTION = "sweep";
  static final Duration RUN_TIMEOUT = Duration.ofSeconds(50);
  private static final Messages FUNCTIONS = Messages
      .withSchemasAndCommands(Set.of(FUNCTION));
  private static final Logger LOG = Logger.getLogger(SweepHandler.class);

  private final ObjectMapper json;
  private final OutboxSweep outboxSweep;
  private final MetricLines metrics;

  @Inject
  public SweepHandler(ObjectMapper json, OutboxSweep outboxSweep) {
    this(json, outboxSweep, MetricLines.ofThisApplication());
  }

  SweepHandler(ObjectMapper json, OutboxSweep outboxSweep,
      MetricLines metrics) {
    this.json = Objects.requireNonNull(json, "json");
    this.outboxSweep = Objects.requireNonNull(outboxSweep, "outboxSweep");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
  }

  @Override
  public void handleRequest(InputStream input, OutputStream output,
      Context context) throws IOException {
    ObjectNode response = json.createObjectNode();
    try (MessageSpan span = MessageSpan.process(FUNCTION, Optional.empty(),
        FUNCTIONS)) {
      swept(response, span);
    }
    json.writeValue(output, response);
  }

  private void swept(ObjectNode response, MessageSpan span) {
    try {
      OutboxSweep.Report report = outboxSweep.run().await()
          .atMost(RUN_TIMEOUT);
      LOG.infof("Outbox sweep done found=%d published=%d rejected=%d",
          report.found(), report.published(), report.rejected());
      metrics.count(MetricLines.OUTBOX_PENDING, report.found(), Map.of());
      response.put("found", report.found())
          .put("published", report.published())
          .put("rejected", report.rejected()).put("stopped", false);
    } catch (RuntimeException failure) {
      span.failed(failure);
      LOG.warnf(failure, "Outbox sweep stopped; the next run retries what"
          + " is still pending");
      response.put("stopped", true);
    }
  }
}
