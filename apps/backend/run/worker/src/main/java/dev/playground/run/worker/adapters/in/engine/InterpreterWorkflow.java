package dev.playground.run.worker.adapters.in.engine;

import dev.playground.process.cel.CelExpressionEngine;
import dev.playground.process.graph.domain.model.Interpreter;
import dev.playground.process.graph.domain.model.InterpreterResult;
import dev.playground.process.graph.domain.model.RunEffect;
import dev.playground.process.graph.domain.model.RunLevel;
import dev.playground.process.graph.domain.model.RunOpenStep;
import dev.playground.process.graph.domain.model.RunOpenSteps;
import dev.playground.process.graph.domain.model.RunState;
import dev.playground.process.graph.domain.model.RunStep;
import dev.playground.process.graph.domain.model.RunToken;
import dev.playground.process.graph.domain.port.out.ExpressionEngine;
import io.temporal.activity.ActivityOptions;
import io.temporal.common.RetryOptions;
import io.temporal.failure.ApplicationFailure;
import io.temporal.failure.TemporalFailure;
import io.temporal.workflow.CancellationScope;
import io.temporal.workflow.Workflow;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;

/**
 * O workflow interpretador do grafo (ADR 0029 e ADR 0039): carrega o grafo da
 * versão por atividade, move o interpretador puro com as decisões que chegam
 * pelo update e projeta cada passo por atividade, com as mensagens
 * (ADR 0040). A CEL roda aqui dentro, pela porta {@code ExpressionEngine}
 * (ADR 0029), e os 18 tipos de nó seguem a semântica da simulação.
 *
 * <p>
 * NOTE: o cancelamento interrompe a espera e encerra a projeção como
 * cancelada antes de o workflow terminar cancelado.
 *
 * <p>
 * NOTE: as decisões, as respostas aos marcos, a pausa e a retomada entram numa
 * fila e são aplicadas uma de cada vez, na ordem em que chegaram, pelo laço
 * principal. O marco ligado a uma coluna divide os efeitos do passo: o
 * workflow projeta até o marco, espera a resposta do {@code board} e só então
 * projeta o que vem depois.
 *
 * <p>
 * INVARIANT: nada aqui lê relógio, gera número aleatório ou faz I/O fora das
 * atividades; o replay de um histórico gravado tem de dar o mesmo resultado.
 */
public class InterpreterWorkflow implements RunWorkflow {

  static final String VERSION_MISSING = "A versão publicada do processo não"
      + " foi encontrada.";
  private static final String MILESTONE_PREFIX = "milestone-";
  static final String INTERRUPTED = "interrupted";
  static final String PATH_ENDED = "path_ended";

  // WHY: a atividade tenta de novo sem limite (o motor é a verdade, e a
  // projeção só falta enquanto o DynamoDB ou o process estiverem fora), com a
  // espera crescendo até 1 min entre as tentativas.
  private static final ActivityOptions ACTIVITY_OPTIONS = ActivityOptions
      .newBuilder().setStartToCloseTimeout(Duration.ofSeconds(30))
      .setRetryOptions(RetryOptions.newBuilder()
          .setInitialInterval(Duration.ofSeconds(1)).setBackoffCoefficient(2)
          .setMaximumInterval(Duration.ofMinutes(1)).build())
      .build();

  private final Logger log = Workflow.getLogger(InterpreterWorkflow.class);
  private final RunActivities activities = Workflow
      .newActivityStub(RunActivities.class, ACTIVITY_OPTIONS);
  private final ExpressionEngine expressions = new CelExpressionEngine();
  private final Interpreter interpreter = new Interpreter(expressions);
  private final Deque<Pending> queue = new ArrayDeque<>();
  private final List<MilestoneAnswer> answers = new ArrayList<>();
  private final Set<String> answered = new HashSet<>();
  private final Map<String, RunOpenStep> dispatched = new LinkedHashMap<>();

  private RunInput input;
  private RunLevel plan;
  private RunState state;
  private boolean paused;
  private int milestones;
  private int interventions;
  private String failure;

  /** O que espera na fila do laço principal. */
  private sealed interface Pending {
  }

  private record Decided(DecisionInput decision) implements Pending {
  }

  private record Paused() implements Pending {
  }

  private record Resumed() implements Pending {
  }

  @Override
  public RunView run(RunInput input) {
    this.input = input;
    try {
      if (!started()) {
        return view();
      }
      while (state.status() == RunState.Status.RUNNING) {
        Workflow.await(() -> !queue.isEmpty());
        handle(queue.removeFirst());
      }
      Workflow.await(Workflow::isEveryHandlerFinished);
      return view();
    } catch (TemporalFailure interrupted) {
      if (!CancellationScope.current().isCancelRequested()) {
        throw interrupted;
      }
      Workflow.newDetachedCancellationScope(() -> activities
          .applyResult(closed(EngineResult.CANCELLED, null))).run();
      throw interrupted;
    }
  }

  @Override
  public void validateDecide(DecisionInput decision) {
    if (state == null) {
      throw refusal(Decisions.STEP_ALREADY_RESOLVED,
          "A execução ainda não começou.");
    }
    if (state.status() != RunState.Status.RUNNING) {
      throw refusal(Decisions.RUN_CLOSED, "A execução já foi encerrada.");
    }
    if (paused) {
      throw refusal(Decisions.RUN_PAUSED, "A execução está pausada.");
    }
    InterpreterResult result = interpreter.apply(plan, state,
        Decisions.eventOf(decision));
    if (result instanceof InterpreterResult.Refused(var refused)) {
      throw refusal(Decisions.reasonOf(refused), refused.message());
    }
  }

  @Override
  public void decide(DecisionInput decision) {
    queue.addLast(new Decided(decision));
  }

  @Override
  public void milestoneAnswered(MilestoneAnswer answer) {
    if (answered.add(answer.eventId())) {
      answers.add(answer);
    }
  }

  @Override
  public void pause() {
    if (isRunning() && !paused) {
      paused = true;
      queue.addLast(new Paused());
    }
  }

  @Override
  public void resume() {
    if (isRunning() && paused) {
      paused = false;
      queue.addLast(new Resumed());
    }
  }

  @Override
  public RunView view() {
    if (failure != null) {
      return new RunView(RunView.FAILED, false, null, null, failure, Map.of(),
          List.of());
    }
    if (state == null) {
      return new RunView(RunView.STARTING, paused, null, null, null, Map.of(),
          List.of());
    }
    boolean completed = state.status() == RunState.Status.COMPLETED;
    RunStep.Outcome outcome = state.outcome();
    return new RunView(completed ? RunView.COMPLETED : RunView.RUNNING,
        paused, outcome == null ? null : outcome.kind(),
        outcome == null ? null : outcome.label(), null, dataOf(state),
        openSteps());
  }

  /** Os valores que cada etapa gravou, pela chave dela. */
  static Map<String, Map<String, Object>> dataOf(RunState state) {
    Map<String, Map<String, Object>> data = new LinkedHashMap<>();
    state.data().forEach((key, step) -> data.put(key, step.values()));
    return data;
  }

  /**
   * Carrega o grafo e dá o primeiro passo; sem a versão, ou com ela
   * ilegível, encerra com falha e o motivo.
   */
  private boolean started() {
    VersionDocuments documents = activities.loadVersions(new VersionRequest(
        input.workspaceId(), input.processId(), input.processVersion()));
    if (documents.main() == null) {
      return fail(VERSION_MISSING);
    }
    try {
      plan = RunDocuments.planOf(documents);
    } catch (RunDocuments.InvalidVersion invalid) {
      return fail(invalid.getMessage());
    }
    InterpreterResult first = interpreter.start(plan);
    if (first instanceof InterpreterResult.Refused(var refused)) {
      return fail(refused.message());
    }
    advance((InterpreterResult.Accepted) first, input.cause(), null);
    return true;
  }

  private boolean fail(String reason) {
    failure = reason;
    activities.applyResult(closed(EngineResult.FAILED, reason));
    return false;
  }

  private void handle(Pending pending) {
    switch (pending) {
      case Decided(var decision) -> apply(decision);
      case Paused() -> activities
          .applyResult(engineState(EngineResult.PAUSED));
      case Resumed() -> activities
          .applyResult(engineState(EngineResult.RUNNING));
    }
  }

  /**
   * Aplica a decisão aceita; a que a etapa não espera mais, porque outra
   * decisão a resolveu antes, sai como recusa.
   */
  private void apply(DecisionInput decision) {
    InterpreterResult result = interpreter.apply(plan, state,
        Decisions.eventOf(decision));
    if (result instanceof InterpreterResult.Refused(var refused)) {
      String reason = Decisions.reasonOf(refused);
      String message = Decisions.INVALID_DECISION.equals(reason)
          ? refused.message()
          : null;
      activities.rejectDecision(new Rejection(input.workspaceId(),
          input.runId(), decision.taskId(), reason, message,
          decision.eventId(), input.correlationId()));
      return;
    }
    advance((InterpreterResult.Accepted) result, decision.eventId(),
        decision);
  }

  /**
   * Projeta o passo: primeiro as etapas que saíram (a da decisão, com as
   * saídas que ela tomou), depois os efeitos na ordem, parando em cada marco
   * ligado até a resposta do {@code board}. Cada trecho leva o estado de cada
   * etapa depois do passo inteiro, como a simulação o mostra.
   */
  private void advance(InterpreterResult.Accepted accepted, String cause,
      DecisionInput decision) {
    state = accepted.state();
    StepStatesView steps = StepStatesView.of(plan, state);
    List<EffectView> segment = new ArrayList<>(closedSteps(accepted,
        decision));
    String segmentCause = cause;
    Map<String, RunOpenStep> open = openByToken();
    for (RunEffect effect : accepted.effects()) {
      if (effect instanceof RunEffect.MilestoneReached reached
          && input.milestones().contains(reached.milestone())) {
        String activation = MILESTONE_PREFIX + (++milestones);
        segment.add(new EffectView.MilestoneReached(activation,
            reached.step(), EffectViews.nameOr(reached.name(),
                reached.step()),
            reached.milestone()));
        project(segment, segmentCause, steps);
        MilestoneAnswer answer = awaitAnswer(reached.milestone());
        segment = new ArrayList<>(List.of(new EffectView.MilestoneSettled(
            activation, answer.milestone(), answer.result(),
            answer.columnId(), answer.reason())));
        segmentCause = answer.eventId();
      } else {
        segment.addAll(viewsOf(effect, open));
      }
    }
    project(segment, segmentCause, steps);
  }

  /**
   * O que o efeito mostra na projeção do passo. A etapa aberta sem ficha
   * aberta, o marco sem coluna e os demais efeitos do interpretador não
   * aparecem nela.
   */
  private List<EffectView> viewsOf(RunEffect effect,
      Map<String, RunOpenStep> open) {
    return switch (effect) {
      case RunEffect.StepOpened opened when open
          .containsKey(opened.token()) ->
        List.of(dispatch(open.get(opened.token())));
      case RunEffect.DecisionTaken taken -> List.of(
          new EffectView.DecisionTaken(null, taken.step(),
              EffectViews.nameOr(taken.name(), taken.step()),
              exitIds(taken.exits())));
      case RunEffect.ProcessFinished(var outcome) -> List.of(
          new EffectView.Finished(outcome.kind(), outcome.label()));
      default -> List.of();
    };
  }

  private EffectView dispatch(RunOpenStep step) {
    dispatched.put(step.token(), step);
    return EffectViews.opened(step);
  }

  /**
   * As etapas abertas que o passo resolveu: a ficha que deixou a etapa não
   * volta. A da decisão leva as saídas tomadas (ou a exceção acionada); as
   * outras saíram sem a decisão da pessoa, e o {@code task} é avisado
   * ({@code task.withdrawn.v1}), a não ser no passo que encerra a execução,
   * em que o {@code run.closed.v1} já fecha as tarefas.
   */
  private List<EffectView> closedSteps(InterpreterResult.Accepted accepted,
      DecisionInput decision) {
    Set<String> alive = new HashSet<>();
    for (RunToken token : accepted.state().tokens()) {
      alive.add(token.id());
    }
    boolean ending = accepted.state().status() != RunState.Status.RUNNING;
    String withdrawal = withdrawalOf(accepted.effects());
    List<EffectView> closed = new ArrayList<>();
    List<String> gone = new ArrayList<>();
    for (RunOpenStep step : dispatched.values()) {
      if (alive.contains(step.token())) {
        continue;
      }
      gone.add(step.token());
      String name = EffectViews.nameOr(step.name(), step.step());
      boolean decided = decision != null
          && step.token().equals(decision.activationId());
      if (decided || ending) {
        closed.add(new EffectView.DecisionTaken(step.token(), step.step(),
            name, decided ? takenBy(decision) : List.of()));
      } else {
        closed.add(new EffectView.StepWithdrawn(step.token(), step.step(),
            name, withdrawal));
      }
    }
    for (String token : gone) {
      dispatched.remove(token);
    }
    return closed;
  }

  /**
   * Por que as etapas saíram sem decisão: uma exceção interruptiva acionada no
   * passo (a da etapa ou o prazo vencido) as interrompeu; sem ela, o caminho
   * delas terminou.
   */
  static String withdrawalOf(List<RunEffect> effects) {
    for (RunEffect effect : effects) {
      if (effect instanceof RunEffect.ExceptionRaised raised
          && raised.interrupting()) {
        return INTERRUPTED;
      }
    }
    return PATH_ENDED;
  }

  private static List<String> takenBy(DecisionInput decision) {
    if (DecisionInput.RAISE.equals(decision.action())) {
      return List.of(decision.exception());
    }
    if (DecisionInput.CHOOSE.equals(decision.action())) {
      return decision.exits();
    }
    return List.of();
  }

  private Map<String, RunOpenStep> openByToken() {
    Map<String, RunOpenStep> open = new LinkedHashMap<>();
    for (RunOpenStep step : RunOpenSteps.of(plan, state, expressions)) {
      if (step.resolution() != null) {
        open.put(step.token(), step);
      }
    }
    return open;
  }

  private List<String> openSteps() {
    List<String> steps = new ArrayList<>();
    for (RunOpenStep step : RunOpenSteps.of(plan, state, expressions)) {
      if (step.resolution() != null) {
        steps.add(step.step());
      }
    }
    return steps;
  }

  private static List<String> exitIds(List<RunEffect.ExitTaken> exits) {
    List<String> ids = new ArrayList<>();
    for (RunEffect.ExitTaken exit : exits) {
      ids.add(exit.id());
    }
    return ids;
  }

  /**
   * Espera a resposta do {@code board} ao marco; a recusa (coluna removida,
   * cartão arquivado) também solta a espera, e o processo segue, como no
   * motor do navegador quando o marco não move o cartão.
   */
  private MilestoneAnswer awaitAnswer(String milestone) {
    Workflow.await(() -> answerFor(milestone) != null);
    MilestoneAnswer answer = answerFor(milestone);
    answers.remove(answer);
    if (MilestoneAnswer.REFUSED.equals(answer.result())) {
      log.warn("Marco recusado pelo board; o processo segue run={} marco={}"
          + " coluna={} motivo={}", input.runId(), milestone,
          answer.columnId(), answer.reason());
    }
    return answer;
  }

  private MilestoneAnswer answerFor(String milestone) {
    for (MilestoneAnswer answer : answers) {
      if (answer.milestone().equals(milestone)) {
        return answer;
      }
    }
    return null;
  }

  private void project(List<EffectView> effects, String cause,
      StepStatesView steps) {
    if (effects.isEmpty()) {
      return;
    }
    activities.project(new Projection(input.workspaceId(), input.runId(),
        effects, cause, input.correlationId(), steps));
  }

  private boolean isRunning() {
    return state != null && state.status() == RunState.Status.RUNNING;
  }

  private EngineResult closed(String cause, String reason) {
    return new EngineResult(input.workspaceId(), input.runId(),
        EngineResult.CLOSED, cause, reason, input.runId() + "/" + cause,
        input.correlationId());
  }

  private EngineResult engineState(String engineState) {
    return new EngineResult(input.workspaceId(), input.runId(), engineState,
        null, null,
        input.runId() + "/" + engineState + "-" + (++interventions),
        input.correlationId());
  }

  private static ApplicationFailure refusal(String reason, String message) {
    return ApplicationFailure.newNonRetryableFailure(message, reason);
  }
}
