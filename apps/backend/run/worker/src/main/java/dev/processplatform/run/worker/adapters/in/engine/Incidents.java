package dev.processplatform.run.worker.adapters.in.engine;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;

import dev.processplatform.outbox.LogContext;
import dev.processplatform.process.graph.domain.model.RunEvent;
import dev.processplatform.process.graph.domain.model.RunOpenStep;
import dev.processplatform.process.graph.domain.model.RunStep;
import dev.processplatform.process.graph.domain.model.StepAssignee;
import dev.processplatform.run.core.domain.model.Incident;
import dev.processplatform.run.core.domain.model.ResolutionKind;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.AssigneeView;

/**
 * Os incidentes abertos da execução (ADR 0043), na ordem em que abriram, as
 * resoluções a caminho, o responsável escolhido para a etapa que o
 * vencimento ou a resolução {@code reassign} reabre como ativação nova e a
 * tentativa da atividade que a resolução {@code retry} reabre (ADR 0044).
 * Registra o que abre pelo vencimento da tarefa, pelo da vaga e pela filha; o
 * da atividade e o do erro sem captura têm a linha onde a causa é conhecida.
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
   * por vaga vencida, a espera estacionada do marco.
   */
  private record OpenIncident(String id, Incident.Cause cause,
      RunOpenStep step, Parked parked, boolean acceptsFailure) {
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
   * A etapa aberta do incidente; falta ({@code null}) no da espera por vaga
   * e no que não está aberto.
   */
  RunOpenStep stepOf(String id) {
    OpenIncident incident = open.get(id);
    return incident == null ? null : incident.step();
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
   * {@code run.closed.v1} já os fecha), viram retirados com o motivo.
   */
  List<EffectView> withdrawn(Set<String> alive, boolean ending,
      String withdrawal) {
    List<EffectView> withdrawn = new ArrayList<>();
    for (OpenIncident incident : List.copyOf(open.values())) {
      if (incident.step() == null
          || alive.contains(incident.step().token())) {
        continue;
      }
      open.remove(incident.id());
      if (!ending) {
        withdrawn.add(new EffectView.IncidentWithdrawn(
            incident.step().token(), incident.id(), withdrawal));
      }
    }
    return withdrawn;
  }

  /**
   * A etapa reaberta pela política de vencimento fica com o responsável da
   * política ou, sem um válido, com o da etapa.
   */
  void reassignByPolicy(String token, RunOpenStep step, StepAssignee policy,
      String cardAssignee) {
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
