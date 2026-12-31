package dev.processplatform.run.worker.adapters.in.engine;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BooleanSupplier;

import org.slf4j.Logger;

import dev.processplatform.process.graph.domain.model.InterpreterResult;
import dev.processplatform.process.graph.domain.model.MessageTasks;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunEvent;
import dev.processplatform.process.graph.domain.model.RunKeyValue;
import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.model.RunMessageWait;
import dev.processplatform.process.graph.domain.model.RunMessageWaits;
import dev.processplatform.process.graph.domain.model.RunOpenStep;
import dev.processplatform.process.graph.domain.model.RunRefusal;
import dev.processplatform.process.graph.domain.model.RunState;
import dev.processplatform.process.graph.domain.model.RunStep;
import dev.processplatform.run.core.domain.model.AddressedMessage;
import dev.processplatform.run.core.domain.model.MessageVerdict;
import io.temporal.workflow.Workflow;

/**
 * As mensagens do processo que chegam à execução: diz a que espera cada uma
 * serve, reconhece a entrega repetida, guarda a resposta dada e registra, com a
 * linha e a medida, a que não muda nada, a que as chaves de correlação recusam,
 * a carga que não bate com a estrutura e a atividade que a borda cancela. Junta
 * às projeções quem espera cada mensagem e o valor das chaves da execução, e
 * pede a mensagem que chegou antes de a espera abrir.
 *
 * <p>
 * WHY: as linhas saem pelo logger do workflow, que cala no replay; elas levam
 * o nome da mensagem, os ids e os nomes dos campos, das chaves e das
 * propriedades de correlação, e nunca os valores.
 */
final class MessageExchange {

  private final Logger log;
  private final WorkflowMeasures measures;
  private final Map<String, MessageVerdict.Accepted> received = new LinkedHashMap<>();
  private final QueuedMessages queued = new QueuedMessages();
  private List<RunMessageWait> awaited = List.of();
  private List<RunMessageWait> unsearched = List.of();
  private List<RunKeyValue> projectedKeys = List.of();
  private String operation;

  MessageExchange(Logger log, WorkflowMeasures measures) {
    this.log = log;
    this.measures = measures;
  }

  void identify(RunInput input) {
    operation = input.correlationId();
  }

  /** Se a mensagem já foi recebida nesta ativação. */
  boolean knows(AddressedMessage message) {
    return received.containsKey(message.deliveryKey());
  }

  /** A resposta que a primeira entrega da mensagem recebeu. */
  MessageVerdict.Accepted repeated(AddressedMessage message) {
    discard(message, WorkflowMeasures.REPEATED);
    return received.get(message.deliveryKey());
  }

  /**
   * O passo que a mensagem dá depois das que estão na fila, sem aplicá-lo;
   * vazio quando a ativação não a espera, ou quando uma delas vai tirá-la da
   * espera.
   */
  Optional<InterpreterResult> rehearse(AddressedMessage message,
      RunLevel plan, RunState state, RunInterpreter interpreter) {
    RunState ahead = queued.ahead(plan, state, interpreter);
    return arrivalOf(message, plan, ahead)
        .map(arrival -> interpreter.apply(plan, ahead, arrival));
  }

  /** O motivo, para quem entregou, da recusa que o interpretador deu. */
  static MessageVerdict.Rejected.Reason reasonOf(RunRefusal refusal) {
    return switch (refusal.code()) {
      case RunRefusal.CORRELATION_MISMATCH ->
        MessageVerdict.Rejected.Reason.CORRELATION_MISMATCH;
      case RunRefusal.CORRELATION_NOT_EXTRACTED ->
        MessageVerdict.Rejected.Reason.KEY_NOT_EXTRACTED;
      default -> MessageVerdict.Rejected.Reason.ACTIVATION_NOT_WAITING;
    };
  }

  /** O acontecimento da mensagem já aceita, na hora de aplicá-la. */
  static Optional<RunEvent> arrivalOf(AddressedMessage message, RunLevel plan,
      RunState state) {
    return waitOf(message, plan, state)
        .map(wait -> new RunEvent.MessageReceived(wait.step(), wait.token(),
            message.messageName(), message.values()));
  }

  private static Optional<RunMessageWait> waitOf(AddressedMessage message,
      RunLevel plan, RunState state) {
    return RunMessageWaits.of(plan, state).stream()
        .filter(wait -> wait.token().equals(message.activationId())
            && wait.awaits(message.messageName()))
        .findFirst();
  }

  /**
   * Aceita a mensagem, com o passo que ela dá, e guarda a resposta para a
   * repetição; ela conta para as seguintes enquanto está na fila.
   */
  MessageVerdict.Accepted accept(AddressedMessage message,
      InterpreterResult.Accepted step) {
    MessageVerdict.Accepted verdict = new MessageVerdict.Accepted(
        mismatchedIn(step));
    received.put(message.deliveryKey(), verdict);
    queued.queue(message);
    return verdict;
  }

  /** Repõe na memória a resposta que o arquivo tem de uma entrega. */
  void remember(AddressedMessage message, MessageVerdict.Accepted verdict) {
    received.put(message.deliveryKey(), verdict);
  }

  /** As respostas já dadas, na ordem, pela entrega de cada mensagem. */
  Map<String, MessageVerdict.Accepted> answered() {
    return received;
  }

  /**
   * Repõe as respostas dadas no histórico anterior. NOTE: as esperas e as
   * chaves de agora contam como projetadas, porque a projeção delas já saiu lá,
   * e a busca das mensagens guardadas também.
   */
  void restore(Map<String, MessageVerdict.Accepted> carried, RunLevel plan,
      RunState state) {
    received.putAll(carried);
    awaited = RunMessageWaits.of(plan, state);
    projectedKeys = state.keys();
  }

  /** A mensagem aceita saiu da fila para ser aplicada. */
  void leftQueue(AddressedMessage message) {
    queued.leave(message);
  }

  private static List<String> mismatchedIn(InterpreterResult.Accepted step) {
    List<String> fields = new ArrayList<>();
    for (RunEffect effect : step.effects()) {
      if (effect instanceof RunEffect.MessageMismatched mismatched) {
        fields.addAll(mismatched.fields());
      }
    }
    return fields;
  }

  /** As atividades em curso que a borda que recebeu a mensagem tirou. */
  static List<String> cancelledIn(InterpreterResult.Accepted step) {
    List<String> activations = new ArrayList<>();
    for (RunEffect effect : step.effects()) {
      if (effect instanceof RunEffect.MessageCaught caught) {
        activations.addAll(caught.cancelledActivities());
      }
    }
    return activations;
  }

  /** Avisa dos campos da carga que o passo aplicado deixou de fora. */
  void warnMismatch(AddressedMessage message,
      InterpreterResult.Accepted step) {
    List<String> fields = mismatchedIn(step);
    if (fields.isEmpty()) {
      return;
    }
    String run = run();
    log.warn("Carga da mensagem fora da estrutura declarada; os campos ficam"
        + " de fora run={} ativação={} mensagem={} messageId={} campos={}"
        + " operação={}", run, message.activationId(),
        message.messageName(), message.messageId(), fields, operation);
  }

  /**
   * Registra que a carga recebida não entrou no processo, porque a tarefa não
   * diz onde guardá-la: sem a linha, quem procura o dado não acha o motivo.
   */
  void tellPayloadLeftOut(AddressedMessage message,
      InterpreterResult.Accepted step, RunLevel plan) {
    boolean leftOut = !message.values().isEmpty()
        && step.effects().stream().anyMatch(
            effect -> effect instanceof RunEffect.StepResolved resolved
                && resolved.by() == RunEffect.ResolvedBy.MESSAGE
                && keepsNoPayload(plan, resolved.step()));
    if (leftOut) {
      String run = run();
      log.info("Carga da mensagem fora do processo: a tarefa não tem Data"
          + " Output run={} ativação={} mensagem={} messageId={} operação={}",
          run, message.activationId(), message.messageName(),
          message.messageId(), operation);
    }
  }

  private static boolean keepsNoPayload(RunLevel plan, String step) {
    return plan.stepAt(step).map(RunStep::node)
        .filter(node -> node.kind() == NodeKind.RECEIVE_TASK)
        .filter(node -> MessageTasks.outputKeyOf(node).isEmpty())
        .isPresent();
  }

  /**
   * Avisa de que a mensagem cancelou a atividade em curso da etapa e a leva à
   * linha do tempo: o efeito dela fora da plataforma pode ter ocorrido.
   */
  EffectView cancelled(AddressedMessage message, RunOpenStep step,
      RunLevel plan, List<RunEffect> effects) {
    Interruption by = Interruption.of(step.step(), effects).orElseThrow();
    Node node = plan.stepAt(step.step()).orElseThrow().node();
    String run = run();
    String activity = node.data().text(NodeField.ACTIVITY_TYPE);
    log.warn("Atividade em curso cancelada pela mensagem da borda; o efeito"
        + " pode ter ocorrido run={} etapa={} ativação={} borda={}"
        + " atividade={} mensagem={} messageId={} operação={}", run,
        step.step(), step.token(), by.exception(), activity,
        message.messageName(), message.messageId(), operation);
    return InterruptedActivities.viewOf(by, step, node);
  }

  /**
   * Registra a mensagem que a execução recusou; a recusa pelas chaves de
   * correlação avisa, porque a mensagem pode ser de outra execução.
   *
   * <p>
   * NOTE: {@code explanation} é a frase do interpretador, com o nome das chaves
   * ou das propriedades, e nunca o valor delas.
   */
  void refuse(AddressedMessage message, MessageVerdict.Rejected.Reason reason,
      String explanation) {
    if (!reason.byCorrelation()) {
      discard(message, reason.value());
      return;
    }
    String run = run();
    log.warn("Mensagem recusada pela correlação; nada muda run={} ativação={}"
        + " mensagem={} messageId={} motivo={} recusa={} operação={}", run,
        message.activationId(), message.messageName(), message.messageId(),
        reason.value(), explanation, operation);
    measures.messageDiscarded(message.messageName(), reason.value());
  }

  /** Registra a mensagem que a execução não aplica, com o motivo. */
  void discard(AddressedMessage message, String reason) {
    String run = run();
    log.info("Mensagem descartada; nada muda run={} ativação={} mensagem={}"
        + " messageId={} motivo={} operação={}", run,
        message.activationId(), message.messageName(), message.messageId(),
        reason, operation);
    measures.messageDiscarded(message.messageName(), reason);
  }

  /** As mensagens que a própria etapa da ficha espera, na ordem do desenho. */
  static List<String> awaitedBy(RunOpenStep step, RunLevel plan,
      RunState state) {
    return RunMessageWaits.of(plan, state).stream()
        .filter(wait -> wait.exception() == null
            && wait.token().equals(step.token()))
        .map(RunMessageWait::message).toList();
  }

  /**
   * Avisa da chave de correlação que ficou sem valor, ou que divergiu na
   * mensagem enviada, e devolve o que a linha do tempo mostra: nada. O valor
   * das chaves vai no conjunto delas ({@link #withKeys}).
   */
  List<EffectView> reported(RunEffect.CorrelationEffect effect) {
    String run = run();
    if (effect instanceof RunEffect.CorrelationMismatched diverged) {
      log.warn("Mensagem enviada com outro valor numa chave de correlação que"
          + " a execução já tem; o valor dela não muda run={} etapa={}"
          + " mensagem={} chaves={} operação={}", run, diverged.step(),
          diverged.messageName(), diverged.keys(), operation);
    } else if (effect instanceof RunEffect.CorrelationNotEvaluated missing) {
      log.warn("Chave de correlação sem valor; a execução só recebe a"
          + " mensagem endereçada a ela run={} etapa={} mensagem={}"
          + " propriedades={} operação={}", run, missing.step(),
          missing.messageName(), missing.properties(), operation);
    }
    return List.of();
  }

  /**
   * Junta aos efeitos quem espera cada mensagem no estado, quando isso mudou
   * desde a última projeção; o marcador só é consultado nesse caso.
   */
  List<EffectView> withListeners(List<EffectView> effects, RunLevel plan,
      RunState state, BooleanSupplier eventsOn) {
    List<RunMessageWait> waits = RunMessageWaits.of(plan, state);
    if (waits.equals(awaited) || !eventsOn.getAsBoolean()) {
      return effects;
    }
    List<RunMessageWait> known = awaited;
    unsearched = waits.stream().filter(wait -> !known.contains(wait)).toList();
    awaited = waits;
    List<EffectView> views = new ArrayList<>(effects);
    views.add(new EffectView.MessageListeners(
        MessageViews.listenersOf(plan, waits, state.keys())));
    return views;
  }

  /**
   * Junta aos efeitos o valor das chaves de correlação da execução, quando ele
   * mudou desde a última projeção; o marcador só é consultado nesse caso.
   *
   * <p>
   * WHY: vai antes dos efeitos do passo, porque o que encerra a execução faz a
   * projeção ignorar o que vem depois dele.
   */
  List<EffectView> withKeys(List<EffectView> effects, RunState state,
      BooleanSupplier correlationOn) {
    if (state.keys().equals(projectedKeys) || !correlationOn.getAsBoolean()) {
      return effects;
    }
    projectedKeys = state.keys();
    List<EffectView> views = new ArrayList<>();
    views.add(new EffectView.CorrelationKeys(state.keys()));
    views.addAll(effects);
    return views;
  }

  /**
   * Pede, para as esperas que a última projeção abriu ou cuja chave mudou, a
   * mensagem que chegou antes delas.
   *
   * <p>
   * WHY: só depois da projeção, que grava a inscrição: a mensagem que chegar a
   * partir daí já acha a espera, e a que chegou antes está guardada.
   */
  void searchRetained(RunActivityCalls calls, RunLevel plan,
      BooleanSupplier correlationOn) {
    List<RunMessageWait> waits = unsearched;
    unsearched = List.of();
    if (waits.isEmpty() || !correlationOn.getAsBoolean()) {
      return;
    }
    calls.deliverRetained(waits.stream()
        .map(wait -> MessageViews.retainedWaitOf(plan, wait)).toList());
  }

  private static String run() {
    return Workflow.getInfo().getWorkflowId();
  }
}
