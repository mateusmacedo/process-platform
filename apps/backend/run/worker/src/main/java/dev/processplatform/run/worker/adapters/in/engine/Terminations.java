package dev.processplatform.run.worker.adapters.in.engine;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.BooleanSupplier;

import org.slf4j.Logger;

import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.model.RunOpenStep;
import dev.processplatform.process.graph.domain.model.RunStep;
import dev.processplatform.run.core.domain.model.TerminatedScope;
import io.temporal.workflow.Promise;
import io.temporal.workflow.Workflow;

/**
 * O Fim de término na execução: cancela as atividades em curso do nível que ele
 * encerra, espera as filhas que encerram junto e monta o fato. Na filha,
 * recebe o pedido da mãe que chegou a um Fim de término.
 *
 * <p>
 * WHY: nada daqui atravessa o recomeço do histórico: a filha que ainda encerra
 * e o término retido no marco ou na pausa o impedem.
 */
final class Terminations {

  /** Por que a filha encerrou, quando a mãe mandou. */
  static final String BY_CALLER = "Encerrada pelo término do processo que a"
      + " chamou.";
  private static final String SEPARATOR = "/";

  private final Logger log;
  private final Set<String> cancelled = new HashSet<>();
  private final List<Promise<RunView>> ending = new ArrayList<>();
  private int awaited;
  private int released;
  private EffectView.TerminationView whole;
  private boolean requested;
  private String reason;
  private String operation;

  Terminations(Logger log) {
    this.log = log;
  }

  void identify(RunInput input) {
    operation = input.correlationId();
  }

  /**
   * O término que tirou a etapa do endereço: o primeiro do passo que encerrou o
   * nível em que ela estava. Vazio quando ela saiu por outro motivo, inclusive
   * por uma borda que a interrompeu antes dele no mesmo passo.
   */
  static Optional<RunEffect.ScopeTerminated> of(String ref,
      List<RunEffect> effects) {
    for (int index = 0; index < effects.size(); index++) {
      if (effects.get(index) instanceof RunEffect.ScopeTerminated ended
          && covers(ended, ref)) {
        return Interruption.of(ref, effects.subList(0, index)).isPresent()
            ? Optional.empty()
            : Optional.of(ended);
      }
    }
    return Optional.empty();
  }

  private static boolean covers(RunEffect.ScopeTerminated ended, String ref) {
    return ended.scope() == null
        || ref.startsWith(ended.scope() + SEPARATOR);
  }

  /**
   * Cancela a atividade da etapa, se ela está em curso e o término a tirou; o
   * marcador só é consultado nesse caso.
   */
  List<EffectView> cancel(RunActivityCalls calls, RunOpenStep step,
      RunLevel plan, List<RunEffect> effects, BooleanSupplier terminationsOn) {
    Optional<RunEffect.ScopeTerminated> by = of(step.step(), effects);
    boolean terminated = by.isPresent() && calls.isInCourse(step.token())
        && terminationsOn.getAsBoolean();
    if (!terminated) {
      return List.of();
    }
    calls.cancelActivity(step.token());
    cancelled.add(step.token());
    EffectView.TerminationView end = viewOf(by.get());
    Node node = nodeOf(step, plan);
    warnCancelled(step, node, end.step());
    return List.of(new EffectView.ActivityCancelled(step.token(), step.step(),
        EffectViews.nameOr(step.name(), step.step()),
        ActivityCatalog.titleOf(node), end));
  }

  /**
   * Cancela a atividade da etapa, se ela está em curso, na execução que a mãe
   * mandou encerrar; o {@code run.closed.v1} já a fecha na linha do tempo.
   */
  void cancel(RunActivityCalls calls, RunOpenStep step, RunLevel plan,
      String callerRunId) {
    if (calls.cancelActivity(step.token())) {
      warnCancelled(step, nodeOf(step, plan), callerRunId);
    }
  }

  private static Node nodeOf(RunOpenStep step, RunLevel plan) {
    return plan.stepAt(step.step()).orElseThrow().node();
  }

  /** NOTE: {@code end} é o Fim de término ou, na filha, a execução mãe. */
  private void warnCancelled(RunOpenStep step, Node node, String end) {
    String run = run();
    String activity = node.data().text(NodeField.ACTIVITY_TYPE);
    log.warn("Atividade em curso cancelada pelo término; o efeito pode ter"
        + " ocorrido run={} etapa={} ativação={} término={} atividade={}"
        + " operação={}", run, step.step(), step.token(), end, activity,
        operation);
  }

  /** A filha que recebeu o pedido de encerrar, esperada até o fim dela. */
  void awaits(Promise<RunView> child) {
    ending.add(child);
    awaited++;
  }

  /** A filha que segue sozinha, pela escolha do bloco. */
  void releases() {
    released++;
  }

  /** Registra, numa linha só por passo, o que o término fez com as filhas. */
  void tellChildren() {
    if (awaited + released == 0) {
      return;
    }
    String run = run();
    log.info("Término com execuções filhas; as que encerram junto são"
        + " esperadas run={} esperadas={} seguem={} operação={}", run, awaited,
        released, operation);
    awaited = 0;
    released = 0;
  }

  /** Se uma filha que o término mandou encerrar ainda não fechou. */
  boolean awaitsChildren() {
    return !ending.stream().allMatch(Promise::isCompleted);
  }

  /**
   * Espera as filhas que o término mandou encerrar.
   *
   * <p>
   * WHY: a mãe que fechasse antes pediria o cancelamento delas ao Temporal, e a
   * filha cancelada compensa. O escopo é destacado para o cancelamento que
   * chega durante a espera não trocar o desfecho que a execução já gravou.
   */
  void awaitChildren() {
    if (awaitsChildren()) {
      Workflow.newDetachedCancellationScope(
          () -> Workflow.await(() -> !awaitsChildren())).run();
    }
  }

  /**
   * O fato do nível encerrado, com as tarefas avulsas que saíram com ele. NOTE:
   * das atividades, conta só a que estava em curso e foi cancelada; a que parou
   * num incidente não teve efeito a avisar.
   */
  EffectView reached(RunEffect.ScopeTerminated ended, RunLevel plan,
      int adHocTasks) {
    EffectView.TerminationView end = viewOf(ended);
    String scope = ended.scope();
    if (scope == null) {
      whole = end;
    }
    int activities = 0;
    for (String activation : ended.cancelledActivities()) {
      if (cancelled.remove(activation)) {
        activities++;
      }
    }
    return new EffectView.ScopeTerminated(end.step(), end.name(), scope,
        scope == null ? null : nameOf(scope, plan),
        ended.cancelledSteps() + adHocTasks, ended.cancelledItems(), activities,
        ended.droppedArrivals());
  }

  private static String nameOf(String scope, RunLevel plan) {
    return plan.stepAt(scope)
        .map(step -> EffectViews.nameOr(step.name(), scope)).orElse(scope);
  }

  private static EffectView.TerminationView viewOf(
      RunEffect.ScopeTerminated ended) {
    return new EffectView.TerminationView(ended.step(),
        EffectViews.nameOr(ended.name(), ended.step()));
  }

  /** O fim da execução, com o Fim de término que a encerrou, se houve um. */
  EffectView finished(RunStep.Outcome outcome) {
    return new EffectView.Finished(outcome.kind(), outcome.label(), whole);
  }

  /**
   * Registra o término que a pausa retém: as etapas já saíram, e o fato e o fim
   * da execução esperam a retomada.
   */
  void retained(List<RunEffect> effects) {
    for (RunEffect effect : effects) {
      if (effect instanceof RunEffect.ScopeTerminated ended) {
        String run = run();
        String level = ended.scope() == null
            ? TerminatedScope.PROCESS_LEVEL
            : TerminatedScope.SUBPROCESS_LEVEL;
        log.info("Término alcançado na pausa; o registro dele espera a"
            + " retomada run={} fim={} nível={} operação={}", run, ended.step(),
            level, operation);
      }
    }
  }

  /**
   * Se o pedido da mãe vale: o primeiro, com a execução ainda aberta. O outro
   * fica registrado e não muda nada.
   */
  boolean accepts(String callerRunId, boolean open) {
    if (open && !requested) {
      requested = true;
      return true;
    }
    ignore(callerRunId);
    return false;
  }

  /**
   * O pedido repetido ou o que chega com a execução já encerrando. NOTE: ele
   * pode chegar antes de o workflow receber a entrada, como o sinal difundido.
   */
  void ignore(String callerRunId) {
    String run = run();
    log.info("Pedido de término da mãe sem efeito; ele se repetiu ou a execução"
        + " já encerrava run={} mãe={} operação={}", run, callerRunId,
        operation);
  }

  /** Registra que a execução encerra a pedido da mãe, sem compensar. */
  void endedBy(String callerRunId, boolean paused, int compensations) {
    reason = BY_CALLER;
    String run = run();
    log.info("Execução encerrada pelo término da mãe; nada é compensado run={}"
        + " mãe={} pausada={} compensações={} operação={}", run, callerRunId,
        paused, compensations, operation);
  }

  /** Por que a mãe encerrou esta execução, ou {@code null} se ela não o fez. */
  String reason() {
    return reason;
  }

  private static String run() {
    return Workflow.getInfo().getWorkflowId();
  }
}
