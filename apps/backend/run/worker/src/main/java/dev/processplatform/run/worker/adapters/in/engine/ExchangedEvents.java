package dev.processplatform.run.worker.adapters.in.engine;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;

import dev.processplatform.outbox.LogContext;
import dev.processplatform.run.core.domain.model.SignalBroadcast;
import io.temporal.api.enums.v1.SignalExternalWorkflowExecutionFailedCause;
import io.temporal.failure.ApplicationFailure;
import io.temporal.workflow.Workflow;

/**
 * Os eventos do processo que a execução troca com outras e com o {@code board}:
 * as escalações que a filha entrega à mãe, os sinais difundidos, as mensagens
 * ({@link MessageExchange}), as respostas de marco e os vencimentos de vaga.
 * Entrega as escalações desta execução e registra, com a linha e a medida, o
 * que fica sem quem o receba e o que chega repetido. Guarda também as tarefas
 * avulsas que quem conduz a execução pede ({@link AdHocTasks}), os relógios das
 * bordas ({@link BoundaryClocks}) e os das etapas que esperam o tempo
 * ({@link StepClocks}), quem cancela a atividade que uma borda
 * interrompe ({@link InterruptedActivities}), quem encerra o nível de um Fim de
 * término ({@link Terminations}), quem recomeça o histórico
 * ({@link HistoryRenewal}) e o arquivo das entregas aplicadas
 * ({@link DeliveryArchive}).
 *
 * <p>
 * WHY: as linhas saem pelo logger do workflow, que cala no replay.
 */
final class ExchangedEvents {

  /**
   * WHY: o SDK entrega a recusa do sinal como falha de aplicação com o nome da
   * causa no tipo, e não como {@code SignalExternalWorkflowException}. Só esta
   * causa diz que o workflow já encerrou ou não existe; as outras, como o
   * limite de sinais do destino, são falhas de verdade.
   */
  private static final String CLOSED_WORKFLOW = SignalExternalWorkflowExecutionFailedCause.SIGNAL_EXTERNAL_WORKFLOW_EXECUTION_FAILED_CAUSE_EXTERNAL_WORKFLOW_EXECUTION_NOT_FOUND
      .name();

  private final Logger log;
  private final ChildEscalations escalations = new ChildEscalations();
  private final WorkflowMeasures measures = new WorkflowMeasures();
  private final AdHocTasks adHoc = new AdHocTasks();
  private final MessageExchange messages;
  private final BoundaryClocks clocks;
  private final StepClocks stepClocks;
  private final InterruptedActivities interrupted;
  private final Terminations terminations;
  private final HistoryRenewal renewal;
  private final DeliveryArchive archive;
  private String runId;
  private String operation;

  ExchangedEvents(Logger log, Set<String> milestoneAnswers,
      Set<String> capacityExpiries, Set<String> broadcasts,
      Set<String> requests) {
    this.log = log;
    this.messages = new MessageExchange(log, measures);
    this.clocks = new BoundaryClocks(log);
    this.stepClocks = new StepClocks(log);
    this.interrupted = new InterruptedActivities(log);
    this.terminations = new Terminations(log);
    this.renewal = new HistoryRenewal(log, messages, clocks, escalations);
    this.archive = new DeliveryArchive(log, measures, milestoneAnswers,
        capacityExpiries, broadcasts, requests, messages.answered());
  }

  /** O arquivo das entregas que a execução já aplicou. */
  DeliveryArchive archive() {
    return archive;
  }

  /**
   * Diz de qual execução são as linhas.
   *
   * <p>
   * NOTE: o sinal difundido pode chegar antes de o workflow receber a entrada;
   * por isso ela não vem no construtor.
   */
  void identify(RunInput input) {
    runId = input.runId();
    operation = input.correlationId();
    messages.identify(input);
    clocks.identify(input);
    stepClocks.identify(input);
    interrupted.identify(input);
    terminations.identify(input);
    renewal.identify(input);
  }

  MessageExchange messages() {
    return messages;
  }

  /** As tarefas avulsas abertas e o fim que elas seguram. */
  AdHocTasks adHoc() {
    return adHoc;
  }

  /** Os relógios das bordas por tempo e as bordas armadas. */
  BoundaryClocks clocks() {
    return clocks;
  }

  /** Os relógios das etapas do fluxo que esperam o tempo. */
  StepClocks stepClocks() {
    return stepClocks;
  }

  /** As atividades em curso que uma borda cancela. */
  InterruptedActivities interrupted() {
    return interrupted;
  }

  /** O que um Fim de término encerra, nesta execução e nas filhas. */
  Terminations terminations() {
    return terminations;
  }

  /** O recomeço do histórico da execução. */
  HistoryRenewal renewal() {
    return renewal;
  }

  /** Guarda a escalação que a execução entrega à mãe. */
  void raise(RunView.EscalationView escalation) {
    escalations.raise(escalation);
  }

  List<RunView.EscalationView> thrown() {
    return escalations.thrown();
  }

  /** Se a escalação da filha é nova; a repetida não é aplicada de novo. */
  boolean accept(ChildEscalation raised) {
    return escalations.accept(raised);
  }

  /** As escalações do resultado da filha que o sinal dela não trouxe. */
  List<ChildEscalation> missing(String childRunId,
      List<RunView.EscalationView> all) {
    return escalations.missing(childRunId, all);
  }

  /** Entrega à mãe, quando há uma, as escalações que ela ainda não recebeu. */
  void tellMother() {
    List<ChildEscalation> unsent = escalations.takeUnsent(runId);
    if (unsent.isEmpty()) {
      return;
    }
    Workflow.getInfo().getParentWorkflowId()
        .ifPresent(motherId -> tell(motherId, unsent));
  }

  /**
   * Manda à mãe as escalações ainda não entregues; a mãe que já fechou recusa
   * o sinal, e as que faltavam ficam sem destino.
   */
  private void tell(String motherId, List<ChildEscalation> unsent) {
    RunWorkflow mother = Workflow.newExternalWorkflowStub(RunWorkflow.class,
        motherId);
    int sent = 0;
    for (ChildEscalation raised : unsent) {
      if (!delivered(() -> mother.childEscalated(raised))) {
        leaveWithoutMother(motherId, unsent.subList(sent, unsent.size()));
        return;
      }
      sent++;
    }
  }

  /**
   * Manda o sinal a outra execução e diz se ela o recebeu: {@code false} é a
   * recusa da que já encerrou. Qualquer outra falha do envio é relançada.
   */
  static boolean delivered(Runnable signal) {
    try {
      signal.run();
      return true;
    } catch (ApplicationFailure failure) {
      if (!CLOSED_WORKFLOW.equals(failure.getType())) {
        throw failure;
      }
      return false;
    }
  }

  private void leaveWithoutMother(String motherId,
      List<ChildEscalation> undelivered) {
    List<String> codes = new ArrayList<>();
    for (ChildEscalation raised : undelivered) {
      codes.add(raised.escalation().code());
      measures.escalationDiscarded(raised.escalation().code(),
          WorkflowMeasures.MOTHER_CLOSED);
    }
    int count = codes.size();
    log.info("Mãe já encerrada; as escalações da filha ficam sem destino"
        + " run={} mãe={} escalações={} códigos={} operação={}", runId,
        motherId, count, codes, operation);
  }

  /** NOTE: a linha leva o código da escalação, e não os valores da carga. */
  void discard(ChildEscalation raised, String reason) {
    aboutChild(raised.childRunId(),
        () -> log.info("Escalação da filha descartada; nada muda run={}"
            + " filha={} código={} motivo={} operação={}", runId,
            raised.childRunId(), raised.escalation().code(), reason,
            operation));
    measures.escalationDiscarded(raised.escalation().code(), reason);
  }

  /** NOTE: a linha leva o nome do sinal, e não os valores da carga. */
  void discard(SignalBroadcast broadcast, String reason) {
    log.info("Sinal difundido descartado; nada muda run={} sinal={} motivo={}"
        + " operação={}", Workflow.getInfo().getWorkflowId(),
        broadcast.signalName(), reason, operation);
    measures.signalDiscarded(broadcast.signalName(), reason);
  }

  /**
   * Registra a resposta de marco que não muda nada. NOTE: ela pode chegar antes
   * de o workflow receber a entrada, como o sinal difundido.
   */
  void discard(MilestoneAnswer answer, String reason) {
    log.info("Resposta de marco descartada; nada muda run={} marco={}"
        + " evento={} motivo={} operação={}",
        Workflow.getInfo().getWorkflowId(), answer.milestone(),
        answer.eventId(), reason, operation);
    measures.milestoneAnswerDiscarded(answer.milestone(), reason);
  }

  /** Registra o vencimento da espera por vaga que não muda nada. */
  void discard(CapacityExpiryInput expiry, String reason) {
    log.info("Vencimento de vaga descartado; nada muda run={} marco={}"
        + " evento={} motivo={} operação={}",
        Workflow.getInfo().getWorkflowId(), expiry.milestone(),
        expiry.eventId(), reason, operation);
    measures.capacityExpiryDiscarded(expiry.milestone(), reason);
  }

  /** A linha que cita a execução filha, com o id dela entre as chaves. */
  static void aboutChild(String childRunId, Runnable line) {
    LogContext.adding(Map.of(LogContext.CHILD_RUN_ID, childRunId), line);
  }

  /** Registra a escalação da filha que o interpretador não aceitou. */
  void refuse(ChildEscalation raised) {
    aboutChild(raised.childRunId(),
        () -> log.warn("Escalação da filha recusada pelo interpretador; nada"
            + " muda run={} filha={} código={} operação={}", runId,
            raised.childRunId(), raised.escalation().code(), operation));
    measures.escalationDiscarded(raised.escalation().code(),
        WorkflowMeasures.REFUSED);
  }
}
