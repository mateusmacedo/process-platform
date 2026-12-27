package dev.processplatform.run.worker.adapters.in.queue;

import java.util.List;
import java.util.Map;

import org.jboss.logging.Logger;

import dev.processplatform.outbox.LogContext;
import dev.processplatform.outbox.MetricLines;
import dev.processplatform.process.graph.domain.model.CorrelationResult;
import dev.processplatform.process.graph.domain.model.MessageCorrelation.Choice;
import dev.processplatform.process.graph.domain.model.MessageCorrelation.Recipients;
import dev.processplatform.run.core.application.service.PublishMessage.Outcome;
import dev.processplatform.run.core.domain.model.MessageStart;
import dev.processplatform.run.core.domain.model.MessageTarget;
import dev.processplatform.run.core.domain.model.RunId;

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
 * NOTE: a mensagem que várias esperas receberam escreve uma linha só, com a
 * contagem e as primeiras delas em {@code destinos}; a que os dados do processo
 * destinaram diz por quais chaves, em {@code predicados}. Se ela também servia
 * a mais de uma espera pela mesma chave, a linha é o aviso, com o motivo e as
 * candidatas que ficaram sem ela.
 *
 * <p>
 * NOTE: a mensagem que um Início recebeu diz a execução que ela abre, e o que
 * deu o Início sai na linha do {@link StartReport}.
 *
 * <p>
 * NOTE: a linha e a medida levam nomes, ids e contagens; os valores da carga e
 * os das chaves de correlação nunca.
 */
final class MessageReport {

  private static final Logger LOG = Logger.getLogger(MessageReport.class);

  /** Quantas execuções a linha cita em cada lista; a contagem é de todas. */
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
  private final StartReport starts;

  MessageReport(MetricLines metrics) {
    this.metrics = metrics;
    this.starts = new StartReport(metrics);
  }

  void register(InboxMessage message, Entry entry) {
    Outcome outcome = entry.outcome();
    String run = runOf(outcome);
    String activation = outcome.target()
        .map(target -> target.activation().value()).orElse(null);
    LogContext.during(message.logFields(),
        () -> LOG.logf(levelOf(outcome), "Mensagem do processo consumida:"
            + " tipo=%s mensagem=%s messageId=%s resultado=%s esperas=%d"
            + " receberam=%d execução=%s ativação=%s origem=%s remetente=%s"
            + " eventId=%s%s",
            message.type(), entry.messageName(), entry.messageId(),
            outcome.result().value(), outcome.waits(), outcome.received(), run,
            activation, entry.origin().value, entry.sender(),
            message.eventId(), detailsOf(outcome)));
    metrics.count(MetricLines.MESSAGE_DELIVERIES, outcome.received(),
        Map.of("workspaceId", message.workspaceId(), "messageType",
            message.type(), "messageName", entry.messageName(), "result",
            outcome.result().value()));
    outcome.start().ifPresent(
        start -> starts.register(message, entry.messageName(), start));
  }

  /** A execução que recebeu a mensagem ou a que ela abriu. */
  private static String runOf(Outcome outcome) {
    return outcome.target().map(MessageTarget::run)
        .or(() -> outcome.start().flatMap(MessageStart::run))
        .map(RunId::value).orElse(null);
  }

  private static Logger.Level levelOf(Outcome outcome) {
    boolean undecided = outcome.result().needsAttention()
        && outcome.targets().isEmpty();
    boolean ambiguous = outcome.choice().map(Choice::result)
        .filter(CorrelationResult.AMBIGUOUS::equals).isPresent();
    return undecided || ambiguous ? Logger.Level.WARN : Logger.Level.INFO;
  }

  private static String detailsOf(Outcome outcome) {
    return expiryOf(outcome) + targetsOf(outcome) + predicatesOf(outcome)
        + explanationOf(outcome);
  }

  /** As esperas da mensagem que foi a mais de uma. */
  private static String targetsOf(Outcome outcome) {
    if (outcome.targets().size() < 2) {
      return "";
    }
    return " destinos=" + outcome.targets().stream().limit(LISTED_RUNS)
        .map(target -> target.run().value() + "/"
            + target.activation().value())
        .toList();
  }

  /** As chaves calculadas pelos dados do processo que casaram. */
  private static String predicatesOf(Outcome outcome) {
    return outcome.recipients().map(Recipients::predicateKeys)
        .filter(keys -> !keys.isEmpty()).map(keys -> " predicados=" + keys)
        .orElse("");
  }

  /** Até quando a mensagem sem espera fica guardada. */
  private static String expiryOf(Outcome outcome) {
    return outcome.retainedUntil().map(until -> " vence=" + until).orElse("");
  }

  /** Por que as esperas com o mesmo valor das chaves ficaram sem ela. */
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
