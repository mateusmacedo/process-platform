package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.CandidateLookup;
import dev.processplatform.process.graph.domain.model.CandidateLookups;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Interpreter;
import dev.processplatform.process.graph.domain.model.InterpreterResult;
import dev.processplatform.process.graph.domain.model.PublishedGraphs;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunEvent;
import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.model.RunOpenStep;
import dev.processplatform.process.graph.domain.model.RunOpenSteps;
import dev.processplatform.process.graph.domain.model.RunProgress;
import dev.processplatform.process.graph.domain.model.RunRefs;
import dev.processplatform.process.graph.domain.model.RunRefusal;
import dev.processplatform.process.graph.domain.model.RunRules;
import dev.processplatform.process.graph.domain.model.RunState;
import dev.processplatform.process.graph.domain.model.RunStepStates;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.process.graph.domain.model.StartPoint;
import dev.processplatform.process.graph.domain.port.out.ActivityTypes;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * A simulação do desenho em edição (ADR 0039): o interpretador percorre o
 * grafo desde o Início com as respostas já dadas, em ordem, e devolve onde
 * parou. Sem estado entre pedidos: cada pedido traz o grafo, os dados de
 * exemplo e todas as respostas, e a mesma entrada dá sempre a mesma saída.
 * Na semântica 3, a etapa que executa a atividade do catálogo pede o
 * resultado pelas propriedades da saída dela (ADR 0044).
 */
public final class Simulation {

  /** O código do problema do erro que nenhuma borda captura. */
  private static final String UNHANDLED_ERROR = "error-unresolved";
  private static final String CYCLE_LIMIT = "cycle-limit";
  private static final String UNHANDLED_ESCALATION = "escalation-unresolved";
  private static final String PAYLOAD_NOT_CAPTURED = "payload-not-captured";
  private static final String REPETITION_INPUT = "repetition-input";
  private static final String REPETITION_CONDITION = "repetition-condition";

  private final Interpreter interpreter;
  private final ExpressionEngine expressions;
  private final ActivityTypes activities;

  /** Sem catálogo de atividades: a etapa da atividade não tem campos. */
  public Simulation(ExpressionEngine expressions) {
    this(expressions, ActivityTypes.none());
  }

  public Simulation(ExpressionEngine expressions, ActivityTypes activities) {
    this.expressions = Objects.requireNonNull(expressions, "expressions");
    this.activities = Objects.requireNonNull(activities, "activities");
    this.interpreter = new Interpreter(expressions);
  }

  /** As respostas aceitas até a primeira recusa, com o estado e a trilha. */
  private record Replay(RunState state, List<RunEffect> trail, int applied,
      SimulationResult.Issue refusal) {
  }

  /**
   * Simula o desenho.
   *
   * <p>
   * NOTE: {@code input} são os dados de exemplo pelo endereço da etapa e o
   * id do campo; valem nos campos que a resposta não preenche.
   * {@code published} traz as versões chamadas por subprocesso, para o nó
   * que não traz a cópia do desenho delas. {@code semantics} é a corrente no
   * rascunho, e a da versão quando a simulada é uma versão publicada.
   */
  public SimulationResult run(Graph graph,
      Map<String, Map<String, Object>> input, List<RunEvent> answers,
      PublishedGraphs published, Semantics semantics) {
    return run(graph, StartPoint.unchosen(), input, answers, published,
        semantics, null);
  }

  /**
   * Simula o desenho desde o Início escolhido em {@code start}, como se a
   * pessoa {@code startedBy} o tivesse iniciado, para a expressão de um
   * candidato que lê quem iniciou a execução. O que o evento do Início traz já
   * vem com os valores, e não usa os dados de exemplo.
   */
  public SimulationResult run(Graph graph, StartPoint start,
      Map<String, Map<String, Object>> input, List<RunEvent> answers,
      PublishedGraphs published, Semantics semantics, String startedBy) {
    RunLevel plan = RunLevel.of(graph, published, semantics, activities);
    InterpreterResult started = interpreter.start(plan, start);
    if (started instanceof InterpreterResult.Refused(RunRefusal refusal)) {
      return SimulationResult.notStarted(new SimulationResult.Issue(
          refusal.code(), null, null, null, refusal.message()));
    }
    InterpreterResult.Accepted accepted = (InterpreterResult.Accepted) started;
    Replay replay = replay(plan, accepted, samplesOf(input), answers);
    RunState state = replay.state();
    List<SimulationResult.Issue> issues = issuesOf(replay.trail());
    if (replay.refusal() != null) {
      issues.add(replay.refusal());
    }
    List<RunOpenStep> open = RunOpenSteps.of(plan, state, expressions);
    return new SimulationResult(statusOf(state), state.outcome(),
        replay.trail(), open, RunStepStates.of(plan, state),
        state.takenExits(), state.data(), RunProgress.of(plan, state),
        replay.applied(), issues, state.keys(),
        candidatesOf(plan, state, open, startedBy));
  }

  private Map<String, List<CandidateLookup>> candidatesOf(RunLevel plan,
      RunState state, List<RunOpenStep> open, String startedBy) {
    Map<String, List<CandidateLookup>> candidates = new HashMap<>();
    for (RunOpenStep step : open) {
      if (step.candidates() != null) {
        candidates.put(step.token(), CandidateLookups.of(plan, state, step,
            startedBy, expressions));
      }
    }
    return candidates;
  }

  private Replay replay(RunLevel plan, InterpreterResult.Accepted started,
      Map<String, Map<String, Object>> samples, List<RunEvent> answers) {
    RunState state = started.state();
    List<RunEffect> trail = new ArrayList<>(started.effects());
    int applied = 0;
    for (RunEvent answer : answers) {
      InterpreterResult result = interpreter.apply(plan, state,
          withSamples(answer, samples));
      if (result instanceof InterpreterResult.Refused(RunRefusal refusal)) {
        return new Replay(state, trail, applied,
            answerIssue(answer, applied, refusal));
      }
      InterpreterResult.Accepted next = (InterpreterResult.Accepted) result;
      state = next.state();
      trail.addAll(next.effects());
      applied++;
    }
    return new Replay(state, trail, applied, null);
  }

  private static Map<String, Map<String, Object>> samplesOf(
      Map<String, Map<String, Object>> input) {
    return input == null ? Map.of() : input;
  }

  /** A resposta com os dados de exemplo nos campos que ela não preenche. */
  private static RunEvent withSamples(RunEvent answer,
      Map<String, Map<String, Object>> samples) {
    Map<String, Object> sample = samples.get(answer.step());
    if (sample == null || sample.isEmpty()) {
      return answer;
    }
    return switch (answer) {
      case RunEvent.Complete(String step, String token, Map<String, Object> values, String note) ->
        new RunEvent.Complete(step, token, merged(sample, values), note);
      case RunEvent.Choose(String step, String token, List<String> exits, Map<String, Object> values, String note) ->
        new RunEvent.Choose(step, token, exits, merged(sample, values), note);
      case RunEvent.ActivityResult(String step, String token, Map<String, Object> values) ->
        new RunEvent.ActivityResult(step, token, merged(sample, values));
      default -> answer;
    };
  }

  private static Map<String, Object> merged(Map<String, Object> sample,
      Map<String, Object> values) {
    Map<String, Object> merged = new LinkedHashMap<>(sample);
    merged.putAll(values);
    return merged;
  }

  private static SimulationResult.Issue answerIssue(RunEvent answer,
      int index, RunRefusal refusal) {
    return new SimulationResult.Issue(refusal.code(), answer.step(),
        RunRefs.idOf(answer.step()), index, refusal.message());
  }

  /** A regra que não decidiu e o dado que não pôde ser calculado. */
  private static List<SimulationResult.Issue> issuesOf(
      List<RunEffect> trail) {
    List<SimulationResult.Issue> issues = new ArrayList<>();
    for (RunEffect effect : trail) {
      if (effect instanceof RunEffect.DecisionLeftToPerson(String step, String name, String reason)) {
        issues.add(nodeIssue(RunRules.UNDECIDED, step, name, reason));
      } else if (effect instanceof RunEffect.NodeProblem(String step, String name, String code, String message)) {
        issues.add(nodeIssue(code, step, name, message));
      } else if (effect instanceof RunEffect.ErrorUnresolved unresolved) {
        issues.add(nodeIssue(UNHANDLED_ERROR, unresolved.step(),
            unresolved.name(), "nenhuma borda captura o erro "
                + unresolved.errorName() + "."));
      } else if (effect instanceof RunEffect.CycleStopped(String step, String name, String token, int maxPasses)) {
        issues.add(nodeIssue(CYCLE_LIMIT, step, name, "o ciclo passou de "
            + maxPasses + " voltas e parou aqui."));
      } else if (effect instanceof RunEffect.EscalationUnresolved unresolved) {
        issues.add(nodeIssue(UNHANDLED_ESCALATION, unresolved.step(),
            unresolved.name(), "nenhuma borda captura a escalação "
                + unresolved.escalationName() + "."));
      } else if (effect instanceof RunEffect.MessageMismatched(String step, String name, String messageName, List<String> fields)) {
        issues.add(nodeIssue(PAYLOAD_NOT_CAPTURED, step, name,
            "a mensagem " + messageName
                + " chegou com valores que não são do tipo dos campos: "
                + String.join(", ", fields) + "."));
      } else if (effect instanceof RunEffect.RepetitionEffect repetition) {
        repetitionIssue(repetition).ifPresent(issues::add);
      }
    }
    return issues;
  }

  /** A origem que parou a etapa e a condição que não se calculou. */
  private static Optional<SimulationResult.Issue> repetitionIssue(
      RunEffect.RepetitionEffect effect) {
    return switch (effect) {
      case RunEffect.RepetitionStopped stopped ->
        Optional.of(nodeIssue(REPETITION_INPUT, stopped.step(),
            stopped.name(), stopped.message()));
      case RunEffect.RepetitionProblem problem ->
        Optional.of(nodeIssue(REPETITION_CONDITION, problem.step(),
            problem.name(), "a condição de conclusão não se calculou e valeu "
                + "como falsa: " + problem.message()));
      default -> Optional.empty();
    };
  }

  private static SimulationResult.Issue nodeIssue(String code, String step,
      String name, String message) {
    return new SimulationResult.Issue(code, step, RunRefs.idOf(step), null,
        name + ": " + message);
  }

  private static SimulationResult.Status statusOf(RunState state) {
    return state.status() == RunState.Status.COMPLETED
        ? SimulationResult.Status.COMPLETED
        : SimulationResult.Status.RUNNING;
  }
}
