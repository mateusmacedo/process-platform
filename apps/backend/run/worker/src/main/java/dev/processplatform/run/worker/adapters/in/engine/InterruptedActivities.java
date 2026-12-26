package dev.processplatform.run.worker.adapters.in.engine;

import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;

import org.slf4j.Logger;

import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.model.RunOpenStep;
import io.temporal.workflow.Workflow;

/**
 * As atividades automáticas em curso que uma borda interrompe, por qualquer
 * gatilho: pede ao worker Go o cancelamento de cada uma, avisa na linha e leva
 * à linha do tempo que o efeito dela pode ter ocorrido (ADR 0044). As que um
 * Fim de término cancela são do {@link Terminations}.
 *
 * <p>
 * WHY: a mensagem já cancelava a atividade antes das outras, sem o marcador que
 * elas consultam ({@link MessageExchange#cancelled}); a que ela cancelou não
 * está mais em curso quando o passo chega aqui.
 */
final class InterruptedActivities {

  private final Logger log;
  private String operation;

  InterruptedActivities(Logger log) {
    this.log = log;
  }

  void identify(RunInput input) {
    operation = input.correlationId();
  }

  /**
   * Cancela a atividade da etapa, se ela está em curso e uma borda a
   * interrompeu; o marcador só é consultado nesse caso.
   */
  List<EffectView> cancel(RunActivityCalls calls, RunOpenStep step,
      RunLevel plan, List<RunEffect> effects, BooleanSupplier boundariesOn) {
    Optional<Interruption> by = Interruption.of(step.step(), effects);
    boolean interrupted = by.isPresent() && calls.isInCourse(step.token())
        && boundariesOn.getAsBoolean();
    if (!interrupted) {
      return List.of();
    }
    calls.cancelActivity(step.token());
    return List.of(announced(by.get(), step, plan));
  }

  private EffectView announced(Interruption by, RunOpenStep step,
      RunLevel plan) {
    Node node = plan.stepAt(step.step()).orElseThrow().node();
    String run = Workflow.getInfo().getWorkflowId();
    String activity = node.data().text(NodeField.ACTIVITY_TYPE);
    log.warn("Atividade em curso cancelada pela borda; o efeito pode ter"
        + " ocorrido run={} etapa={} ativação={} borda={} gatilho={}"
        + " atividade={} operação={}", run, step.step(), step.token(),
        by.exception(), by.trigger(), activity, operation);
    return viewOf(by, step, node);
  }

  /** O que a linha do tempo mostra da atividade que a borda cancelou. */
  static EffectView viewOf(Interruption by, RunOpenStep step, Node node) {
    return new EffectView.ActivityCancelled(step.token(), step.step(),
        EffectViews.nameOr(step.name(), step.step()),
        ActivityCatalog.titleOf(node), by.messageName(), by.exception(),
        by.exceptionName(), by.trigger());
  }
}
