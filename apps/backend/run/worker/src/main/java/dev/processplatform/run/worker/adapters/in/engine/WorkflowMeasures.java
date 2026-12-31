package dev.processplatform.run.worker.adapters.in.engine;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import org.slf4j.Logger;

import dev.processplatform.outbox.MetricLines;
import dev.processplatform.run.core.domain.model.AppliedDelivery;
import io.temporal.workflow.Workflow;

/**
 * As medidas (EMF) do que chega ao workflow e não muda nada: o sinal difundido,
 * a mensagem, a escalação da filha, a resposta de marco e o vencimento da vaga
 * que a execução descarta, com o motivo. O que muda a execução vira fato,
 * medido onde ele é gravado. Sai também a da espera pelo {@code access}.
 *
 * <p>
 * WHY: a linha sai pelo {@code Workflow.getLogger}, que cala no replay, com a
 * hora do workflow; por outro logger, cada histórico relido contaria o mesmo
 * descarte de novo.
 */
final class WorkflowMeasures {

  /** NOTE: o {@code quarkus.application.name} do worker. */
  static final String APPLICATION = "run-worker";
  static final String REPEATED = "repeated";
  static final String RUN_CLOSED = "run_closed";
  static final String EVENTS_OFF = "events_off";
  static final String NOT_LISTENING = "not_listening";
  static final String NO_CHILD_WAITING = "no_child_waiting";
  static final String REFUSED = "refused";
  static final String MOTHER_CLOSED = "mother_closed";
  static final String DELIVERIES_ARCHIVED = "AppliedDeliveriesArchived";
  static final String REPEATED_IN_ARCHIVE = "ArchivedDeliveryRepeated";
  private static final String KIND = "kind";
  private static final String MILESTONE = "milestone";
  private static final long ONE = 1;

  private final Logger lines = Workflow.getLogger(MetricLines.CATEGORY);

  void signalDiscarded(String signalName, String reason) {
    count(MetricLines.SIGNAL_DISCARDED, "signalName", signalName, reason);
  }

  void messageDiscarded(String messageName, String reason) {
    count(MetricLines.MESSAGE_DISCARDED, "messageName", messageName, reason);
  }

  void milestoneAnswerDiscarded(String milestone, String reason) {
    count(MetricLines.MILESTONE_ANSWER_DISCARDED, MILESTONE, milestone,
        reason);
  }

  void capacityExpiryDiscarded(String milestone, String reason) {
    count(MetricLines.CAPACITY_EXPIRY_DISCARDED, MILESTONE, milestone, reason);
  }

  /** Quantas entregas de um tipo saíram da memória para o arquivo. */
  void deliveriesArchived(AppliedDelivery.Kind kind, int quantity) {
    metrics().count(DELIVERIES_ARCHIVED, quantity, Map.of(KIND, nameOf(kind)));
  }

  /** A repetição que só o arquivo reconheceu. */
  void repeatedInArchive(AppliedDelivery.Kind kind) {
    metrics().count(REPEATED_IN_ARCHIVE, ONE, Map.of(KIND, nameOf(kind)));
  }

  static String nameOf(AppliedDelivery.Kind kind) {
    return kind.name().toLowerCase(Locale.ROOT);
  }

  /** NOTE: a escalação sem código sai sem a propriedade dele. */
  void escalationDiscarded(String code, String reason) {
    count(MetricLines.ESCALATION_DISCARDED, "escalationCode", code, reason);
  }

  /** A espera que começa porque o {@code access} não respondeu. */
  void accessUnavailable(String reason) {
    metrics().count(MetricLines.ACCESS_UNAVAILABLE, ONE,
        Map.of("reason", reason));
  }

  /** A ocorrência de um Início por tempo e o quanto ela atrasou. */
  void startOccurred(String workspaceId, String trigger, String result,
      Duration delay) {
    MetricLines metrics = metrics();
    metrics.count(MetricLines.START_OCCURRENCES, ONE, Map.of("trigger",
        trigger, "result", result, "workspaceId", workspaceId));
    metrics.milliseconds(MetricLines.TIMER_FIRE_DELAY, delay,
        Map.of("timerKind", "start"));
  }

  private void count(String metric, String subject, String value,
      String reason) {
    Map<String, String> properties = new LinkedHashMap<>();
    if (value != null) {
      properties.put(subject, value);
    }
    properties.put("reason", reason);
    metrics().count(metric, ONE, properties);
  }

  private MetricLines metrics() {
    return new MetricLines(APPLICATION, workflowClock(), lines::info);
  }

  private static Clock workflowClock() {
    return Clock.fixed(Instant.ofEpochMilli(Workflow.currentTimeMillis()),
        ZoneOffset.UTC);
  }
}
