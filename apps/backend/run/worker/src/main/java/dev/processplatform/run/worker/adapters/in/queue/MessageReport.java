package dev.processplatform.run.worker.adapters.in.queue;

import java.util.List;
import java.util.Map;

import org.jboss.logging.Logger;

import dev.processplatform.outbox.LogContext;
import dev.processplatform.outbox.MetricLines;
import dev.processplatform.process.graph.domain.model.MessageCorrelation.Choice;
import dev.processplatform.run.core.application.service.PublishMessage.Outcome;
import dev.processplatform.run.core.domain.model.MessageTarget;

/**
 * No que deu cada mensagem do processo que o worker consumiu: a linha, com as
 * chaves da mensagem da fila, e a medida ({@code MessageDeliveries}, EMF) de
 * quantas esperas a receberam, também quando nenhuma.
 *
 * <p>
 * NOTE: a linha é um aviso quando a mensagem não achou o destino certo (mais de
 * uma candidata, outro valor numa chave de correlação ou a chave que falta
 * nela). Se quem recusou foi a execução escolhida, o aviso é o dela, e a linha
 * daqui só conta a mensagem.
 *
 * <p>
 * NOTE: a linha e a medida levam nomes, ids e contagens; os valores da carga e
 * os das chaves de correlação nunca.
 */
final class MessageReport {

  private static final Logger LOG = Logger.getLogger(MessageReport.class);

  /** Quantas execuções candidatas a linha cita; a contagem é de todas. */
  private static final int LISTED_RUNS = 5;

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
   * integração), o identificador e o nome da mensagem e no que ela deu.
   */
  record Entry(Origin origin, String sender, String messageId,
      String messageName, Outcome outcome) {
  }

  private final MetricLines metrics;

  MessageReport(MetricLines metrics) {
    this.metrics = metrics;
  }

  void register(InboxMessage message, Entry entry) {
    Outcome outcome = entry.outcome();
    int received = outcome.result().received() ? 1 : 0;
    String run = outcome.target().map(target -> target.run().value())
        .orElse(null);
    String activation = outcome.target()
        .map(target -> target.activation().value()).orElse(null);
    LogContext.during(message.logFields(),
        () -> LOG.logf(levelOf(outcome), "Mensagem do processo consumida:"
            + " tipo=%s mensagem=%s messageId=%s resultado=%s esperas=%d"
            + " receberam=%d execução=%s ativação=%s origem=%s remetente=%s"
            + " eventId=%s%s",
            message.type(), entry.messageName(), entry.messageId(),
            outcome.result().value(), outcome.waits(), received, run,
            activation, entry.origin().value, entry.sender(),
            message.eventId(), expiryOf(outcome) + explanationOf(outcome)));
    metrics.count(MetricLines.MESSAGE_DELIVERIES, received,
        Map.of("workspaceId", message.workspaceId(), "messageType",
            message.type(), "messageName", entry.messageName(), "result",
            outcome.result().value()));
  }

  private static Logger.Level levelOf(Outcome outcome) {
    boolean undecided = outcome.result().needsAttention()
        && outcome.target().isEmpty();
    return undecided ? Logger.Level.WARN : Logger.Level.INFO;
  }

  /** Até quando a mensagem sem espera fica guardada. */
  private static String expiryOf(Outcome outcome) {
    return outcome.retainedUntil().map(until -> " vence=" + until).orElse("");
  }

  /** Por que nenhuma das esperas que havia recebeu a mensagem. */
  private static String explanationOf(Outcome outcome) {
    return outcome.choice()
        .filter(choice -> !choice.result().delivers()
            && !choice.targets().isEmpty())
        .map(MessageReport::explain).orElse("");
  }

  private static String explain(Choice<MessageTarget> choice) {
    List<String> runs = choice.targets().stream().limit(LISTED_RUNS)
        .map(target -> target.run().value()).toList();
    return " motivo=" + choice.result().value() + " candidatas="
        + choice.targets().size() + " execuções=" + runs + " chaves="
        + choice.keys() + " propriedades=" + choice.properties();
  }
}
