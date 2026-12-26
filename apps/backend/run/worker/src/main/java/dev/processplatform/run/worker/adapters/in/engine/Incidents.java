package dev.processplatform.run.worker.adapters.in.engine;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

import org.slf4j.Logger;

import dev.processplatform.outbox.LogContext;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunEvent;
import dev.processplatform.process.graph.domain.model.RunOpenStep;
import dev.processplatform.process.graph.domain.model.RunState;
import dev.processplatform.process.graph.domain.model.RunStep;
import dev.processplatform.process.graph.domain.model.RunToken;
import dev.processplatform.process.graph.domain.model.StepAssignee;
import dev.processplatform.process.graph.domain.model.StepRepetition;
import dev.processplatform.run.core.domain.model.Incident;
import dev.processplatform.run.core.domain.model.ResolutionKind;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.AssigneeView;

/**
 * Os incidentes abertos da execução (ADR 0043), na ordem em que abriram, as
 * resoluções a caminho, o responsável escolhido para a etapa que o
 * vencimento ou a resolução {@code reassign} reabre como ativação nova e a
 * tentativa da atividade que a resolução {@code retry} reabre (ADR 0044).
 * Registra o que abre pelo vencimento da tarefa, pelo da vaga, pela filha, pelo
 * script e pela repetição; o da atividade, o do erro sem captura e o do relógio
 * da borda têm a linha onde a causa é conhecida.
 *
 * <p>
 * WHY: as linhas saem pelo logger do workflow, que cala no replay.
 *
 * <p>
 * INVARIANT: roda na thread do {@link InterpreterWorkflow}, sem relógio,
 * número aleatório nem I/O; o replay refaz o mesmo estado.
 */
final class Incidents {

  private static final String INCIDENT_PREFIX = "incident-";
  private static final String CLOCK_PREFIX = "boundary-";

  private final Map<String, OpenIncident> open = new LinkedHashMap<>();
  private final Set<String> resolving = new HashSet<>();
  private final Map<String, AssigneeView> reassigned = new HashMap<>();
  private final Map<String, Integer> attempts = new HashMap<>();
  private final Logger log;
  private int count;
  private String runId;
  private String operation;

  Incidents(Logger log) {
    this.log = log;
  }

  /** Diz de qual execução são as linhas. */
  void identify(RunInput input) {
    runId = input.runId();
    operation = input.correlationId();
  }

  /**
   * Um incidente aberto: a origem e, na tarefa vencida e na filha que falhou,
   * a etapa aberta (com a ficha, que segue no interpretador) ou, na espera
   * por vaga vencida, a espera estacionada do marco. No do relógio da borda, a
   * etapa é a atividade, que segue aberta.
   */
  private record OpenIncident(String id, Incident.Cause cause,
      RunOpenStep step, Parked parked, boolean acceptsFailure) {

    /** Fica no relógio de uma borda, e não na etapa. */
    boolean isOnClock() {
      return cause.comesFromBoundaryClock();
    }

    /** A ativação do incidente; a do relógio da borda é só dele. */
    String activation() {
      return isOnClock() ? CLOCK_PREFIX + id : step.token();
    }

    /**
     * Se a etapa do incidente segue aberta. WHY: o do relógio da borda vale
     * para a atividade, que pode ter reaberto em outra ficha.
     */
    boolean isAlive(RunState state) {
      for (RunToken token : state.tokens()) {
        boolean same = isOnClock()
            ? token.ref().equals(step.step())
            : token.id().equals(step.token());
        if (same) {
          return true;
        }
      }
      return false;
    }
  }

  /** Abre o incidente na etapa aberta e devolve o id dele. */
  String openOnStep(Incident.Cause cause, RunOpenStep step) {
    return add(cause, step, null, false);
  }

  /** Como o anterior, com a resolução {@code fail} quando ela é oferecida. */
  String openOnStep(Incident.Cause cause, RunOpenStep step,
      boolean acceptsFailure) {
    return add(cause, step, null, acceptsFailure);
  }

  /** Abre e registra o incidente da tarefa vencida; devolve o id dele. */
  String openOnExpiredTask(RunOpenStep step) {
    String id = openOnStep(Incident.Cause.TASK_EXPIRED, step);
    String origin = Incident.Cause.TASK_EXPIRED.value();
    about(id, step.token(),
        () -> log.warn("Tarefa vencida; a etapa para num incidente run={}"
            + " ativação={} origem={} operação={}", runId, step.token(),
            origin, operation));
    return id;
  }

  /**
   * Abre e registra o incidente da execução filha que falhou ou foi cancelada,
   * como {@code closing} diz; devolve o id dele.
   */
  String openOnFailedChild(RunOpenStep step, String childRunId,
      String closing) {
    String id = openOnStep(Incident.Cause.CHILD_FAILED, step);
    String origin = Incident.Cause.CHILD_FAILED.value();
    LogContext.adding(Map.of(LogContext.INCIDENT_ID, id,
        LogContext.ACTIVATION_ID, step.token(), LogContext.CHILD_RUN_ID,
        childRunId),
        () -> log.warn("Execução filha não concluída; a etapa para num"
            + " incidente run={} ativação={} origem={} filha={} fim={}"
            + " operação={}", runId, step.token(), origin, childRunId,
            closing, operation));
    return id;
  }

  /**
   * Abre e registra o incidente da espera por vaga vencida; devolve o id
   * dele.
   */
  String openOnMilestone(Parked stopped) {
    String id = add(Incident.Cause.CAPACITY_EXPIRED, null, stopped, false);
    String origin = Incident.Cause.CAPACITY_EXPIRED.value();
    about(id, stopped.activation(),
        () -> log.warn("Vaga vencida; o marco para num incidente run={}"
            + " ativação={} origem={} marco={} operação={}", runId,
            stopped.activation(), origin, stopped.milestone(),
            operation));
    return id;
  }

  /**
   * Abre e registra o incidente do script que falhou sem borda que capture. O
   * motivo não leva valor de dado nenhum, e por isso vai na linha.
   */
  EffectView openOnStoppedScript(RunOpenStep step,
      RunEffect.ScriptStopped script) {
    Incident.Cause cause = Incident.Cause.ACTIVITY_FAILED;
    String id = openOnStep(cause, step);
    about(id, step.token(),
        () -> log.warn("Script parou num incidente run={} ativação={}"
            + " origem={} código={} motivo={} operação={}", runId,
            step.token(), cause.value(), script.errorCode(),
            script.reason(), operation));
    return EffectViews.activityIncident(step, id, cause,
        new Incident.Detail(Optional.of(script.errorCode()),
            script.reason()),
        false);
  }

  /**
   * Abre e registra o incidente da repetição que não começou; a origem falta
   * ({@code null}) na que está incompleta no desenho. Devolve o id dele.
   */
  String openOnStoppedRepetition(RunOpenStep step,
      StepRepetition.Origin source) {
    String id = openOnStep(Incident.Cause.REPETITION_INPUT, step);
    String origin = Incident.Cause.REPETITION_INPUT.value();
    String sourceKind = source == null ? null : source.value();
    about(id, step.token(),
        () -> log.warn("Repetição parou num incidente run={} ativação={}"
            + " etapa={} origem={} fonte={} código={} operação={}", runId,
            step.token(), step.step(), origin, sourceKind,
            RepetitionViews.INPUT_ERROR, operation));
    return id;
  }

  /**
   * Abre o incidente do relógio de uma borda da atividade, com o motivo, numa
   * ativação própria, e devolve o que a projeção mostra.
   */
  EffectView.IncidentOpened openOnClock(Incident.Cause cause,
      RunOpenStep activity, String message) {
    String id = add(cause, activity, null, false);
    return new EffectView.IncidentOpened(open.get(id).activation(), id,
        activity.step(),
        EffectViews.nameOr(activity.name(), activity.step()), cause.value(),
        null, null, new EffectView.DetailView(cause.value(), message));
  }

  /** O incidente aberto é do relógio de uma borda, e não de uma etapa. */
  boolean isOnClock(String id) {
    OpenIncident incident = open.get(id);
    return incident != null && incident.isOnClock();
  }

  /**
   * O incidente aberto da repetição que parou no limite do histórico; falta
   * ({@code null}) quando não há.
   */
  String onHistoryLimit() {
    for (OpenIncident incident : open.values()) {
      if (incident.cause() == Incident.Cause.HISTORY_LIMIT) {
        return incident.id();
      }
    }
    return null;
  }

  /** Fecha o incidente do relógio e devolve o que a projeção mostra. */
  EffectView.IncidentResolved settle(String id, String kind) {
    OpenIncident incident = open.remove(id);
    return new EffectView.IncidentResolved(incident.activation(), id, kind);
  }

  /** A linha de um incidente, com o id dele e a ativação entre as chaves. */
  static void about(String id, String activation, Runnable line) {
    LogContext.adding(Map.of(LogContext.INCIDENT_ID, id,
        LogContext.ACTIVATION_ID, activation), line);
  }

  private String add(Incident.Cause cause, RunOpenStep step, Parked parked,
      boolean acceptsFailure) {
    String id = INCIDENT_PREFIX + (++count);
    open.put(id, new OpenIncident(id, cause, step, parked, acceptsFailure));
    return id;
  }

  /** O marco estacionado está parado num incidente. */
  boolean holds(Parked waiting) {
    for (OpenIncident incident : open.values()) {
      if (waiting.equals(incident.parked())) {
        return true;
      }
    }
    return false;
  }

  /** O incidente está aberto e ainda não tem resolução a caminho. */
  boolean awaitsResolution(String id) {
    return open.containsKey(id) && !resolving.contains(id);
  }

  /** A origem do incidente aberto aceita o tipo da resolução (ADR 0043). */
  boolean allows(String id, String kind) {
    OpenIncident incident = open.get(id);
    if (ResolutionInput.FAIL.equals(kind)) {
      return incident.acceptsFailure();
    }
    for (ResolutionKind allowed : incident.cause().allowed()) {
      if (allowed.value().equals(kind)) {
        return true;
      }
    }
    return false;
  }

  /** A origem do incidente aberto. */
  Incident.Cause causeOf(String id) {
    return open.get(id).cause();
  }

  /**
   * A etapa que o incidente aberto parou; falta ({@code null}) no da espera
   * por vaga, no do relógio da borda, que não para a atividade, e no que não
   * está aberto.
   */
  RunOpenStep stepOf(String id) {
    OpenIncident incident = open.get(id);
    return incident == null || incident.isOnClock() ? null : incident.step();
  }

  /**
   * A espera estacionada do incidente da vaga vencida; falta ({@code null})
   * nos outros e no que não está aberto.
   */
  Parked parkedOf(String id) {
    OpenIncident incident = open.get(id);
    return incident == null ? null : incident.parked();
  }

  /** A resolução aceita pelo validador entrou na fila. */
  void resolutionQueued(String id) {
    resolving.add(id);
  }

  /** A resolução saiu da fila para ser aplicada. */
  void resolutionArrived(String id) {
    resolving.remove(id);
  }

  void close(String id) {
    open.remove(id);
  }

  /**
   * A resolução que o interpretador recusou deixa o incidente aberto, agora
   * no fim da ordem, como o incidente que volta a abrir.
   */
  void reopen(String id) {
    OpenIncident incident = open.remove(id);
    open.put(id, incident);
  }

  /**
   * Os incidentes de etapa cuja ficha o passo tirou, sem resolução: saem e,
   * a não ser no passo que encerra a execução (em que o
   * {@code run.closed.v1} já os fecha), viram retirados com o motivo que
   * {@code withdrawal} dá para a etapa.
   */
  List<EffectView> withdrawn(RunState state, boolean ending,
      Function<RunOpenStep, String> withdrawal) {
    List<EffectView> withdrawn = new ArrayList<>();
    for (OpenIncident incident : List.copyOf(open.values())) {
      if (incident.step() == null || incident.isAlive(state)) {
        continue;
      }
      open.remove(incident.id());
      if (!ending) {
        withdrawn.add(new EffectView.IncidentWithdrawn(incident.activation(),
            incident.id(), withdrawal.apply(incident.step())));
      }
    }
    return withdrawn;
  }

  /**
   * A etapa reaberta pela política de vencimento fica com o responsável da
   * política ou, sem um válido, com o da etapa. A que usa candidatos reabre
   * para eles quando a política não dá em ninguém, como no responsável do
   * cartão que não tem um.
   */
  void reassignByPolicy(String token, RunOpenStep step, StepAssignee policy,
      String cardAssignee) {
    if (step.candidates() != null
        && EffectViews.assigneeOf(policy, cardAssignee) == null) {
      return;
    }
    reassigned.put(token, EffectViews
        .assigneeOf(policy == null ? step.assignee() : policy, cardAssignee));
  }

  /**
   * A etapa reaberta pela resolução fica com o responsável escolhido; sem
   * ele, vira tarefa de qualquer membro.
   */
  void reassignByResolution(String token, ResolutionInput resolution) {
    reassigned.put(token, assigneeOf(resolution));
  }

  boolean isReassigned(String token) {
    return reassigned.containsKey(token);
  }

  AssigneeView takeAssignee(String token) {
    return reassigned.remove(token);
  }

  private static AssigneeView assigneeOf(ResolutionInput resolution) {
    if (resolution.assigneeKind() == null) {
      return null;
    }
    return new AssigneeView(resolution.assigneeKind(),
        resolution.assigneeId());
  }

  /**
   * Repetir a etapa conta uma tentativa nova, que vai na chave do efeito. O
   * script não tem efeito fora da execução e roda no passo que o repete.
   */
  boolean countsAttempts(String id) {
    OpenIncident incident = open.get(id);
    return incident.cause().comesFromActivity()
        && incident.step().kind() != NodeKind.SCRIPT_TASK;
  }

  /**
   * A tentativa da atividade da ativação: 1 na primeira, e a seguinte a cada
   * {@code retry} da mesma etapa (a chave do efeito leva o número).
   */
  int attemptOf(String token) {
    return attempts.getOrDefault(token, 1);
  }

  /**
   * A resolução {@code retry} do incidente da atividade reabriu a etapa na
   * ficha nova, que leva a tentativa seguinte; nas outras origens, nada muda.
   */
  void retried(String id, String reopened) {
    OpenIncident incident = open.get(id);
    if (incident == null || !incident.cause().comesFromActivity()) {
      return;
    }
    String token = incident.step().token();
    attempts.put(reopened, attemptOf(token) + 1);
    attempts.remove(token);
  }

  /**
   * O que atravessa o recomeço do histórico: a contagem, os abertos, na ordem,
   * e a tentativa das atividades.
   *
   * <p>
   * NOTE: o marco parado e a resolução a caminho impedem o recomeço, e o
   * responsável escolhido só espera o despacho do mesmo passo; por isso não
   * vão.
   */
  RunContinuation.Incidents carried() {
    List<RunContinuation.OpenIncident> carried = new ArrayList<>();
    for (OpenIncident incident : open.values()) {
      carried.add(new RunContinuation.OpenIncident(incident.id(),
          incident.cause(), incident.step().token(),
          incident.step().step(), incident.acceptsFailure()));
    }
    return new RunContinuation.Incidents(count, carried,
        Map.copyOf(attempts));
  }

  /** Repõe o que veio do histórico anterior, com as etapas abertas de agora. */
  void restore(RunContinuation.Incidents carried, List<RunOpenStep> steps) {
    count = carried.count();
    attempts.putAll(carried.attempts());
    for (RunContinuation.OpenIncident incident : carried.open()) {
      steps.stream().filter(step -> isOf(incident, step)).findFirst()
          .ifPresent(step -> open.put(incident.id(),
              new OpenIncident(incident.id(), incident.cause(), step, null,
                  incident.acceptsFailure())));
    }
  }

  private static boolean isOf(RunContinuation.OpenIncident incident,
      RunOpenStep step) {
    return incident.cause().comesFromBoundaryClock()
        ? step.step().equals(incident.step())
        : step.token().equals(incident.token());
  }

  /** A resolução da etapa do incidente como acontecimento. */
  static RunEvent eventOf(RunOpenStep step, ResolutionInput resolution) {
    List<String> exits = resolution.exit() == null
        ? List.of()
        : List.of(resolution.exit());
    Map<String, Object> values = resolution.values();
    return switch (resolution.kind()) {
      case ResolutionInput.SKIP -> new RunEvent.Skip(step.step(),
          step.token(), exits, resolution.note());
      case ResolutionInput.CONFIRM -> step
          .resolution() == RunStep.Resolution.CHOOSE
              ? new RunEvent.Choose(step.step(), step.token(), exits, values,
                  resolution.note())
              : new RunEvent.Complete(step.step(), step.token(), values,
                  resolution.note());
      case ResolutionInput.FAIL -> failureOf(step);
      default -> new RunEvent.Reopen(step.step(), step.token());
    };
  }

  private static RunEvent failureOf(RunOpenStep step) {
    Incident.Detail detail = ActivityFailures.registeredAsFailure();
    return new RunEvent.ActivityFailed(step.step(), step.token(),
        ActivityFailures.errorCodeOf(detail),
        ActivityFailures.errorValues(detail));
  }
}
