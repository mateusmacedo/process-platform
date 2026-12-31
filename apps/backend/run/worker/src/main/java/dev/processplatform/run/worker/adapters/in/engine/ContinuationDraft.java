package dev.processplatform.run.worker.adapters.in.engine;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.process.graph.domain.model.RunState;
import dev.processplatform.run.core.domain.model.MessageVerdict;

/**
 * O rascunho da {@link RunContinuation}, que o {@link InterpreterWorkflow}
 * preenche com o que só ele guarda; o que é dos colaboradores vem deles.
 *
 * <p>
 * WHY: o que já foi aplicado vai só até as {@link #KEPT} entregas mais novas de
 * cada tipo. Sem o corte, a lista cresceria a cada histórico até não caber na
 * entrada do seguinte; as mais antigas o {@link DeliveryArchive} arquiva antes
 * do recomeço. Só o histórico aberto antes dele perde as que o corte tira.
 */
final class ContinuationDraft {

  static final int KEPT = 1_000;

  private final List<RunContinuation.Waiting> waiting = new ArrayList<>();
  private final List<String> compensable = new ArrayList<>();
  private RunContinuation.Pause pause;
  private boolean parking;
  private RunContinuation.Counters counters;
  private RunContinuation.Unchecked unchecked;
  private RunContinuation.Incidents incidents;
  private RunContinuation.AdHoc adHoc;
  private List<String> answers = List.of();
  private List<String> expiries = List.of();
  private List<String> broadcasts = List.of();
  private List<String> requests = List.of();
  private boolean archived;

  /** A pausa pedida, a informada e se os marcos estacionam. */
  ContinuationDraft flags(boolean requested, boolean reported,
      boolean parks) {
    pause = new RunContinuation.Pause(requested, reported);
    parking = parks;
    return this;
  }

  /** Os contadores, com o das chamadas às atividades e o que ela guarda. */
  ContinuationDraft counted(int milestones, int releases, int receptions,
      int boundaryExpiries, RunActivityCalls calls, RunState state) {
    counters = new RunContinuation.Counters(milestones, releases, receptions,
        boundaryExpiries, calls.interventions());
    unchecked = calls.uncheckedIn(state);
    return this;
  }

  /** Os ids das entregas já aplicadas, do mais antigo ao mais novo. */
  ContinuationDraft applied(Collection<String> milestoneAnswers,
      Collection<String> capacityExpiries, Collection<String> signals) {
    answers = latest(milestoneAnswers);
    expiries = latest(capacityExpiries);
    broadcasts = latest(signals);
    return this;
  }

  /** Os ids dos pedidos com resposta que a execução recebeu, na ordem. */
  ContinuationDraft received(Collection<String> answeredRequests) {
    requests = latest(answeredRequests);
    return this;
  }

  /** Se há entregas mais antigas que as levadas no arquivo. */
  ContinuationDraft archived(boolean olderOnes) {
    archived = olderOnes;
    return this;
  }

  /** Os incidentes abertos e as tentativas das atividades. */
  ContinuationDraft stopped(Incidents open) {
    incidents = open.carried();
    return this;
  }

  /** As tarefas avulsas abertas. */
  ContinuationDraft asked(AdHocTasks tasks) {
    adHoc = tasks.carried();
    return this;
  }

  void waits(String token, String kind, Instant dueAt, Instant armedAt) {
    waiting.add(new RunContinuation.Waiting(token, kind, dueAt, armedAt));
  }

  void undoes(String step) {
    compensable.add(step);
  }

  RunContinuation numbered(int number, RunState state,
      MessageExchange messages, BoundaryClocks clocks,
      ChildEscalations escalations) {
    return new RunContinuation(number, state, pause, parking, counters,
        new RunContinuation.Applied(answers, expiries, broadcasts, requests,
            latest(messages.answered()), archived),
        waiting, compensable, clocks.carried(), incidents, unchecked,
        escalations.thrown(), adHoc);
  }

  private static List<String> latest(Collection<String> ids) {
    return ids.stream().skip(Math.max(0, ids.size() - KEPT)).toList();
  }

  private static Map<String, MessageVerdict.Accepted> latest(
      Map<String, MessageVerdict.Accepted> answered) {
    Map<String, MessageVerdict.Accepted> kept = new LinkedHashMap<>();
    answered.entrySet().stream().skip(Math.max(0, answered.size() - KEPT))
        .forEach(entry -> kept.put(entry.getKey(), entry.getValue()));
    return kept;
  }
}
