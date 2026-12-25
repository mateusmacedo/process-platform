package dev.processplatform.run.worker.adapters.in.queue;

import java.util.Map;
import java.util.Optional;

import org.jboss.logging.Logger;

import dev.processplatform.outbox.LogContext;
import dev.processplatform.outbox.MetricLines;
import dev.processplatform.run.core.domain.model.MessageResult;
import dev.processplatform.run.core.domain.model.MessageTarget;

/**
 * No que deu cada mensagem do processo que o worker consumiu: a linha, com as
 * chaves da mensagem da fila, e a medida ({@code MessageDeliveries}, EMF) de
 * quantas esperas a receberam, também quando nenhuma.
 *
 * <p>
 * NOTE: a linha e a medida levam o nome, os ids e as contagens; os valores da
 * carga nunca.
 */
final class MessageReport {

  private static final Logger LOG = Logger.getLogger(MessageReport.class);

  /** Quem mandou a mensagem, para a linha dizer de onde ela veio. */
  enum Origin {
    RUN("run"),
    INTEGRATION("integration"),
    SCREEN("screen");

    private final String value;

    Origin(String value) {
      this.value = value;
    }
  }

  /**
   * O que aconteceu: a origem e o id de quem mandou (a execução ou a
   * integração), o identificador e o nome da mensagem, o resultado, quantas
   * esperas havia e a que foi escolhida, quando houve uma.
   */
  record Entry(Origin origin, String sender, String messageId,
      String messageName, MessageResult result, int waits,
      Optional<MessageTarget> target) {
  }

  private final MetricLines metrics;

  MessageReport(MetricLines metrics) {
    this.metrics = metrics;
  }

  void register(InboxMessage message, Entry entry) {
    int received = entry.result().received() ? 1 : 0;
    String run = entry.target().map(target -> target.run().value())
        .orElse(null);
    String activation = entry.target()
        .map(target -> target.activation().value()).orElse(null);
    LogContext.during(message.logFields(),
        () -> LOG.infof("Mensagem do processo consumida: tipo=%s mensagem=%s"
            + " messageId=%s resultado=%s esperas=%d receberam=%d execução=%s"
            + " ativação=%s origem=%s remetente=%s eventId=%s",
            message.type(), entry.messageName(), entry.messageId(),
            entry.result().value(), entry.waits(), received, run, activation,
            entry.origin().value, entry.sender(), message.eventId()));
    metrics.count(MetricLines.MESSAGE_DELIVERIES, received,
        Map.of("workspaceId", message.workspaceId(), "messageType",
            message.type(), "messageName", entry.messageName(), "result",
            entry.result().value()));
  }
}
