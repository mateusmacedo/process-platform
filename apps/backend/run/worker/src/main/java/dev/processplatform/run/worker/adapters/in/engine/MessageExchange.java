package dev.processplatform.run.worker.adapters.in.engine;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BooleanSupplier;

import org.slf4j.Logger;

import dev.processplatform.process.graph.domain.model.InterpreterResult;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunEvent;
import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.model.RunMessageWait;
import dev.processplatform.process.graph.domain.model.RunMessageWaits;
import dev.processplatform.process.graph.domain.model.RunOpenStep;
import dev.processplatform.process.graph.domain.model.RunState;
import dev.processplatform.run.core.domain.model.AddressedMessage;
import dev.processplatform.run.core.domain.model.MessageVerdict;
import io.temporal.workflow.Workflow;

/**
 * As mensagens do processo que chegam à execução: diz a que espera cada uma
 * serve, reconhece a entrega repetida, guarda a resposta dada e registra, com a
 * linha e a medida, a que não muda nada, a carga que não bate com a estrutura
 * e a atividade que a borda cancela.
 *
 * <p>
 * WHY: as linhas saem pelo logger do workflow, que cala no replay; elas levam
 * o nome da mensagem, os ids e os nomes dos campos, e nunca os valores.
 */
final class MessageExchange {

  private final Logger log;
  private final WorkflowMeasures measures;
  private final Map<String, MessageVerdict.Accepted> received = new HashMap<>();
  private final Set<String> taken = new HashSet<>();
  private List<RunMessageWait> awaited = List.of();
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
   * O acontecimento da mensagem na ativação que ela endereça; vazio quando a
   * ativação não a espera, ou quando outra mensagem a caminho vai tirá-la da
   * espera.
   */
  Optional<RunEvent> eventOf(AddressedMessage message, RunLevel plan,
      RunState state) {
    if (taken.contains(message.activationId())) {
      return Optional.empty();
    }
    return arrivalOf(message, plan, state);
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
   * repetição.
   *
   * <p>
   * NOTE: a espera que o passo fecha não aceita outra mensagem enquanto esta
   * está na fila; a borda que não interrompe segue esperando.
   */
  MessageVerdict.Accepted accept(AddressedMessage message, RunLevel plan,
      InterpreterResult.Accepted step) {
    MessageVerdict.Accepted verdict = new MessageVerdict.Accepted(
        mismatchedIn(step));
    received.put(message.deliveryKey(), verdict);
    if (waitOf(message, plan, step.state()).isEmpty()) {
      taken.add(message.activationId());
    }
    return verdict;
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
    log.warn("Carga da mensagem fora da estrutura declarada; os campos ficam"
        + " de fora run={} ativação={} mensagem={} messageId={} campos={}"
        + " operação={}", run(), message.activationId(),
        message.messageName(), message.messageId(), fields, operation);
  }

  /**
   * Avisa de que a mensagem cancelou a atividade em curso da etapa e a leva à
   * linha do tempo: o efeito dela fora da plataforma pode ter ocorrido.
   */
  EffectView cancelled(AddressedMessage message, RunOpenStep step,
      RunLevel plan) {
    Node node = plan.stepAt(step.step()).orElseThrow().node();
    log.warn("Atividade em curso cancelada pela mensagem da borda; o efeito"
        + " pode ter ocorrido run={} ativação={} atividade={} mensagem={}"
        + " messageId={} operação={}", run(), step.token(),
        node.data().text(NodeField.ACTIVITY_TYPE), message.messageName(),
        message.messageId(), operation);
    return new EffectView.ActivityCancelled(step.token(), step.step(),
        EffectViews.nameOr(step.name(), step.step()),
        ActivityCatalog.titleOf(node), message.messageName());
  }

  /** Registra a mensagem que a execução não aplica, com o motivo. */
  void discard(AddressedMessage message, String reason) {
    log.info("Mensagem descartada; nada muda run={} ativação={} mensagem={}"
        + " messageId={} motivo={} operação={}", run(),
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
   * Junta aos efeitos quem espera cada mensagem no estado, quando isso mudou
   * desde a última projeção; o marcador só é consultado nesse caso.
   */
  List<EffectView> withListeners(List<EffectView> effects, RunLevel plan,
      RunState state, BooleanSupplier eventsOn) {
    List<RunMessageWait> waits = RunMessageWaits.of(plan, state);
    if (waits.equals(awaited) || !eventsOn.getAsBoolean()) {
      return effects;
    }
    awaited = waits;
    List<EffectView> views = new ArrayList<>(effects);
    views.add(new EffectView.MessageListeners(
        MessageViews.listenersOf(plan, waits)));
    return views;
  }

  private static String run() {
    return Workflow.getInfo().getWorkflowId();
  }
}
