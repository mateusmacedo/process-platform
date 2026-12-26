package dev.processplatform.run.worker.adapters.in.engine;

import dev.processplatform.run.core.domain.model.AddressedMessage;
import dev.processplatform.run.core.domain.model.MessageVerdict;
import dev.processplatform.run.core.domain.model.SignalBroadcast;
import io.temporal.workflow.QueryMethod;
import io.temporal.workflow.SignalMethod;
import io.temporal.workflow.UpdateMethod;
import io.temporal.workflow.UpdateValidatorMethod;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

/**
 * O workflow interpretador do grafo (ADR 0029): uma execução por
 * {@code runId}, presa à versão do grafo com que começou.
 *
 * <p>
 * NOTE: a decisão é o update {@code decide}, com o {@code eventId} da
 * mensagem como id, que o Temporal deduplica (ADR 0032); o validador recusa a
 * execução pausada ({@code run_paused}), a encerrada ({@code run_closed}), a
 * etapa que já saiu ({@code step_already_resolved}) e a decisão que o
 * interpretador recusa pelo conteúdo ({@code invalid_decision}). O sinal para
 * a espera por evento é o update {@code signal}, com a
 * {@code Idempotency-Key} do pedido como id (ADR 0043); o validador recusa a
 * execução encerrada ({@code run_closed}) e a ativação que já não espera
 * aquele sinal ({@code activation_not_waiting}). A resolução de um
 * incidente é o update {@code resolveIncident}, com o {@code eventId} da
 * mensagem como id; o validador recusa a execução encerrada
 * ({@code run_closed}) ou pausada ({@code run_paused}), o incidente que não
 * está aberto ({@code incident_resolved}) e a resolução que a etapa não
 * aceita ({@code invalid_resolution}). A resposta do {@code board} ao marco e
 * o vencimento da espera por vaga são sinais do Temporal; pausar e retomar
 * também. A execução filha (ADR 0043) é um workflow filho deste mesmo tipo;
 * a mãe a pausa e a retoma com os mesmos sinais, e a filha avisa a mãe,
 * pelo sinal {@code childPaused}, quando chega ao ponto seguro da pausa, e
 * pelo sinal {@code childEscalated}, a cada escalação que não captura. O sinal
 * do BPMN que outra execução lançou, ou que veio de fora, é o sinal
 * {@code signalBroadcast}. A mãe que chega a um Fim de término encerra a filha
 * pelo sinal {@code terminate}, sem as tarefas que desfazem as etapas.
 *
 * <p>
 * NOTE: a mensagem do BPMN é o update {@code message}, endereçado a uma
 * ativação, que responde com os campos da carga que ficaram de fora; o
 * validador recusa a execução encerrada ({@code run_closed}) e a ativação que
 * não a espera ({@code activation_not_waiting}).
 *
 * <p>
 * NOTE: a tarefa avulsa (ADR 0043) abre pelo update {@code openAdHocActivity}
 * e sai, sem resposta, pelo {@code cancelAdHocActivity}, com a
 * {@code Idempotency-Key} do pedido como id; os validadores recusam a execução
 * encerrada ({@code run_closed}) ou pausada ({@code run_paused}) e o
 * cancelamento da que já saiu ({@code activation_not_waiting}). A resposta
 * dela é o update {@code decide}, como a das etapas.
 *
 * <p>
 * WHY: quem reconhece a mensagem repetida é o próprio workflow, pelo
 * {@code messageId} e pela ativação (ADR 0032), e não o id do update: com o
 * mesmo id, o Temporal responderia sem o workflow ver a repetição, e ela não
 * deixaria linha nem medida.
 */
@WorkflowInterface
public interface RunWorkflow {

  String DECIDE_UPDATE = "decide";

  String SIGNAL_UPDATE = "signal";

  String RESOLVE_UPDATE = "resolveIncident";

  String MESSAGE_UPDATE = "message";

  String OPEN_AD_HOC_UPDATE = "openAdHocActivity";

  String CANCEL_AD_HOC_UPDATE = "cancelAdHocActivity";

  @WorkflowMethod
  RunView run(RunInput input);

  @UpdateMethod(name = DECIDE_UPDATE)
  void decide(DecisionInput decision);

  @UpdateValidatorMethod(updateName = DECIDE_UPDATE)
  void validateDecide(DecisionInput decision);

  @UpdateMethod(name = SIGNAL_UPDATE)
  void signal(SignalInput signal);

  @UpdateValidatorMethod(updateName = SIGNAL_UPDATE)
  void validateSignal(SignalInput signal);

  @UpdateMethod(name = RESOLVE_UPDATE)
  void resolveIncident(ResolutionInput resolution);

  @UpdateValidatorMethod(updateName = RESOLVE_UPDATE)
  void validateResolveIncident(ResolutionInput resolution);

  /** Uma mensagem do processo endereçada a uma ativação que a espera. */
  @UpdateMethod(name = MESSAGE_UPDATE)
  MessageVerdict.Accepted message(AddressedMessage message);

  @UpdateValidatorMethod(updateName = MESSAGE_UPDATE)
  void validateMessage(AddressedMessage message);

  @UpdateMethod(name = OPEN_AD_HOC_UPDATE)
  void openAdHocActivity(AdHocOpening asked);

  @UpdateValidatorMethod(updateName = OPEN_AD_HOC_UPDATE)
  void validateOpenAdHocActivity(AdHocOpening asked);

  @UpdateMethod(name = CANCEL_AD_HOC_UPDATE)
  void cancelAdHocActivity(AdHocCancellation asked);

  @UpdateValidatorMethod(updateName = CANCEL_AD_HOC_UPDATE)
  void validateCancelAdHocActivity(AdHocCancellation asked);

  /** Um sinal do processo difundido por outra execução ou de fora. */
  @SignalMethod
  void signalBroadcast(SignalBroadcast broadcast);

  @SignalMethod
  void milestoneAnswered(MilestoneAnswer answer);

  @SignalMethod
  void capacityWaitExpired(CapacityExpiryInput expiry);

  @SignalMethod
  void pause();

  @SignalMethod
  void resume();

  @SignalMethod
  void childPaused(String childRunId);

  @SignalMethod
  void childEscalated(ChildEscalation escalation);

  /** A mãe chegou a um Fim de término, e esta execução encerra sem compensar. */
  @SignalMethod
  void terminate(String callerRunId);

  @QueryMethod
  RunView view();
}
