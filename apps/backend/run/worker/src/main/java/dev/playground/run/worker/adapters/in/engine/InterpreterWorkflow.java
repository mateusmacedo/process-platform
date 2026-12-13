package dev.playground.run.worker.adapters.in.engine;

import dev.playground.process.cel.CelExpressionEngine;
import dev.playground.process.graph.domain.model.Interpreter;
import dev.playground.process.graph.domain.model.InterpreterResult;
import dev.playground.process.graph.domain.model.RunEffect;
import dev.playground.process.graph.domain.model.RunEvent;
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
import java.time.Instant;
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
 * workflow projeta até o marco e estaciona o resto do passo, e o laço segue
 * atendendo a fila e os vencimentos dos outros ramos enquanto o
 * {@code board} não responde (a espera por vaga pode durar horas,
 * ADR 0042). A resposta casa com a espera mais antiga daquele marco e
 * projeta o resto com o estado de agora. O histórico gravado antes disso
 * espera a resposta dentro do passo, travando o laço.
 *
 * <p>
 * NOTE: a resposta que chega com a execução pausada é aplicada na hora, como
 * antes: a pausa só barra as decisões e os vencimentos. O cancelamento
 * descarta o que está estacionado; o encerramento da projeção fecha as
 * ativações, e o {@code run.closed.v1} desfaz a espera no {@code board}.
 *
 * <p>
 * NOTE: com a fila vazia, o laço espera também o vencimento mais próximo das
 * etapas despachadas com prazo; no vencimento, a etapa segue o caminho de
 * vencimento ({@code DeadlineReached}) e a tarefa sai como vencida. O que
 * já está na fila vem antes do vencimento: a decisão que chegou e foi aceita
 * resolve a etapa, e o prazo dela deixa de valer. Na pausa, o prazo segue
 * correndo, mas nada vence: a etapa que venceu durante a pausa vence na
 * retomada.
 *
 * <p>
 * INVARIANT: nada aqui lê o relógio do sistema, gera número aleatório ou faz
 * I/O fora das atividades; o replay de um histórico gravado tem de dar o
 * mesmo resultado. O vencimento de uma etapa usa o relógio do workflow
 * ({@code Workflow.currentTimeMillis}), que o replay repete.
 */
public class InterpreterWorkflow implements RunWorkflow {

  static final String VERSION_MISSING = "A versão publicada do processo não"
      + " foi encontrada.";
  private static final String MILESTONE_PREFIX = "milestone-";
  static final String INTERRUPTED = "interrupted";
  static final String PATH_ENDED = "path_ended";
  static final String EXPIRED = "expired";
  private static final String EXPIRY_PREFIX = "/expired-";

  // WHY: o temporizador do prazo muda os comandos do workflow; o histórico
  // gravado antes dele (sem o marcador) segue sem temporizador no replay.
  static final String DEADLINE_TIMERS = "deadline-timers";
  private static final int WITH_DEADLINE_TIMERS = 1;

  // WHY: estacionar o resto do passo no marco muda os comandos do workflow;
  // o histórico gravado antes dele (sem o marcador) segue esperando a
  // resposta dentro do passo no replay.
  static final String MILESTONE_PARKING = "milestone-parking";
  private static final int WITH_MILESTONE_PARKING = 1;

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
  private final Map<String, Dispatched> dispatched = new LinkedHashMap<>();
  private final List<Parked> parked = new ArrayList<>();

  private RunInput input;
  private RunLevel plan;
  private RunState state;
  private boolean paused;
  private boolean parking;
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

  private record Answered(MilestoneAnswer answer) implements Pending {
  }

  /**
   * O resto de um passo à espera da resposta do {@code board} a um marco: a
   * ativação e a chave do marco, a causa do trecho que o pediu e os efeitos
   * que vêm depois dele, na ordem.
   */
  private record Parked(String activation, String milestone, String cause,
      List<RunEffect> rest) {
  }

  /**
   * Uma etapa despachada para uma pessoa, com o instante em que ela vence,
   * calculado uma vez, no despacho; falta ({@code null}) na etapa sem prazo.
   */
  private record Dispatched(RunOpenStep step, Instant dueAt) {
  }

  @Override
  public RunView run(RunInput input) {
    this.input = input;
    try {
      if (!started()) {
        return view();
      }
      while (isRunning() || closingParked()) {
        Dispatched expired = awaitWork();
        if (expired == null) {
          handle(queue.removeFirst());
        } else {
          expire(expired);
        }
      }
      abandonParked();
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
    if (!answered.add(answer.eventId())) {
      return;
    }
    if (parking) {
      queue.addLast(new Answered(answer));
    } else {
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

  /**
   * Espera o que fazer: o que chegou na fila ou, com a fila vazia, o
   * vencimento mais próximo. Devolve a etapa vencida, ou {@code null} quando
   * há o que tirar da fila.
   */
  private Dispatched awaitWork() {
    Dispatched nearest = paused ? null : nearestDue();
    if (nearest == null || !deadlineTimersOn()) {
      Workflow.await(() -> !queue.isEmpty());
      return null;
    }
    Duration left = Duration.between(now(), nearest.dueAt());
    if (left.isPositive()) {
      Workflow.await(left, () -> !queue.isEmpty());
    }
    return queue.isEmpty() ? nearest : null;
  }

  /** A etapa despachada que vence primeiro; no empate, a mais antiga. */
  private Dispatched nearestDue() {
    Dispatched nearest = null;
    for (Dispatched sent : dispatched.values()) {
      boolean sooner = sent.dueAt() != null && (nearest == null
          || sent.dueAt().isBefore(nearest.dueAt()));
      if (sooner) {
        nearest = sent;
      }
    }
    return nearest;
  }

  private static boolean deadlineTimersOn() {
    return Workflow.getVersion(DEADLINE_TIMERS, Workflow.DEFAULT_VERSION,
        WITH_DEADLINE_TIMERS) >= WITH_DEADLINE_TIMERS;
  }

  private static Instant now() {
    return Instant.ofEpochMilli(Workflow.currentTimeMillis());
  }

  /**
   * Vence a etapa: ela segue o caminho de vencimento, como se o prazo fosse
   * uma decisão. Se o interpretador recusar, a etapa fica sem prazo, para o
   * laço não tentar de novo sem fim.
   */
  private void expire(Dispatched due) {
    RunOpenStep step = due.step();
    InterpreterResult result = interpreter.apply(plan, state,
        new RunEvent.DeadlineReached(step.step(), step.token(), null));
    if (result instanceof InterpreterResult.Accepted accepted) {
      advance(accepted, input.runId() + EXPIRY_PREFIX + step.token(), null);
      return;
    }
    log.warn("Prazo recusado pelo interpretador; a etapa fica sem prazo"
        + " run={} etapa={} ficha={}", input.runId(), step.step(),
        step.token());
    dispatched.put(step.token(), new Dispatched(step, null));
  }

  private void handle(Pending pending) {
    switch (pending) {
      case Decided(var decision) -> apply(decision);
      case Paused() -> activities
          .applyResult(engineState(EngineResult.PAUSED));
      case Resumed() -> activities
          .applyResult(engineState(EngineResult.RUNNING));
      case Answered(var answer) -> settle(answer);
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
   * saídas que ela tomou), depois os efeitos na ordem.
   */
  private void advance(InterpreterResult.Accepted accepted, String cause,
      DecisionInput decision) {
    state = accepted.state();
    projectEffects(new ArrayList<>(closedSteps(accepted, decision)), cause,
        accepted.effects());
  }

  /**
   * Projeta os efeitos na ordem, com o estado de cada etapa de agora. No
   * marco ligado, projeta até ele e estaciona o resto para a resposta do
   * {@code board} ({@link #settle}); o histórico anterior espera ali mesmo.
   */
  private void projectEffects(List<EffectView> start, String cause,
      List<RunEffect> effects) {
    StepStatesView steps = StepStatesView.of(plan, state);
    Map<String, RunOpenStep> open = openByToken();
    List<EffectView> segment = start;
    String segmentCause = cause;
    for (int index = 0; index < effects.size(); index++) {
      RunEffect effect = effects.get(index);
      if (effect instanceof RunEffect.MilestoneReached reached
          && input.milestones().contains(reached.milestone())) {
        String activation = MILESTONE_PREFIX + (++milestones);
        segment.add(new EffectView.MilestoneReached(activation,
            reached.step(), EffectViews.nameOr(reached.name(),
                reached.step()),
            reached.milestone()));
        if (parksMilestones()) {
          parked.add(new Parked(activation, reached.milestone(),
              segmentCause, List.copyOf(effects.subList(index + 1,
                  effects.size()))));
          project(segment, segmentCause, steps);
          return;
        }
        project(segment, segmentCause, steps);
        MilestoneAnswer answer = awaitAnswer(reached.milestone());
        segment = new ArrayList<>(List.of(settled(activation, answer)));
        segmentCause = answer.eventId();
      } else {
        segment.addAll(viewsOf(effect, open));
      }
    }
    project(segment, segmentCause, steps);
  }

  /**
   * Se o resto do passo estaciona no marco; o resultado decide também para
   * onde vai a resposta que o sinal traz (a fila ou a espera dentro do
   * passo).
   */
  private boolean parksMilestones() {
    parking = Workflow.getVersion(MILESTONE_PARKING,
        Workflow.DEFAULT_VERSION,
        WITH_MILESTONE_PARKING) >= WITH_MILESTONE_PARKING;
    return parking;
  }

  /**
   * Aplica a resposta do {@code board} à espera mais antiga daquele marco e
   * projeta o marco resolvido e o resto do passo com o estado de agora: a
   * ficha que deixou de estar aberta durante a espera não é despachada, e um
   * marco no resto estaciona de novo.
   */
  private void settle(MilestoneAnswer answer) {
    Parked waiting = oldestParked(answer.milestone());
    if (waiting == null) {
      log.warn("Resposta de marco sem espera; o processo não muda run={}"
          + " marco={} evento={}", input.runId(), answer.milestone(),
          answer.eventId());
      return;
    }
    parked.remove(waiting);
    warnIfRefused(answer);
    projectEffects(new ArrayList<>(List.of(settled(waiting.activation(),
        answer))), answer.eventId(), waiting.rest());
  }

  private Parked oldestParked(String milestone) {
    for (Parked waiting : parked) {
      if (waiting.milestone().equals(milestone)) {
        return waiting;
      }
    }
    return null;
  }

  /**
   * Se o encerramento da execução está no resto estacionado (o marco no
   * Fim): o laço segue até a resposta, para projetá-lo.
   */
  private boolean closingParked() {
    for (Parked waiting : parked) {
      for (RunEffect effect : waiting.rest()) {
        if (effect instanceof RunEffect.ProcessFinished) {
          return true;
        }
      }
    }
    return false;
  }

  /**
   * A execução que outro caminho encerrou deixa o resto estacionado sem
   * projeção: o encerramento já fechou as ativações e avisou o
   * {@code board}.
   */
  private void abandonParked() {
    for (Parked waiting : parked) {
      log.warn("Execução encerrada com o marco à espera; o resto do passo"
          + " fica sem projeção run={} marco={} ativação={} causa={}",
          input.runId(), waiting.milestone(), waiting.activation(),
          waiting.cause());
    }
    parked.clear();
  }

  private static EffectView settled(String activation,
      MilestoneAnswer answer) {
    return new EffectView.MilestoneSettled(activation, answer.milestone(),
        answer.result(), answer.columnId(), answer.reason());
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
    Instant dueAt = EffectViews.dueAt(now(), step.times().dueIn());
    dispatched.put(step.token(), new Dispatched(step, dueAt));
    return EffectViews.opened(step, input.cardAssignee(), dueAt);
  }

  /**
   * As etapas abertas que o passo resolveu: a ficha que deixou a etapa não
   * volta. A da decisão leva as saídas tomadas (ou a exceção acionada); as
   * outras saíram sem a decisão da pessoa, e o {@code task} é avisado
   * ({@code task.withdrawn.v1}), a não ser no passo que encerra a execução,
   * em que o {@code run.closed.v1} já fecha as tarefas. A etapa vencida sai
   * sempre como vencida ({@code expired}), também nesse passo, para o
   * {@code task} fechar a tarefa como vencida.
   */
  private List<EffectView> closedSteps(InterpreterResult.Accepted accepted,
      DecisionInput decision) {
    Set<String> alive = new HashSet<>();
    for (RunToken token : accepted.state().tokens()) {
      alive.add(token.id());
    }
    boolean ending = accepted.state().status() != RunState.Status.RUNNING;
    List<EffectView> closed = new ArrayList<>();
    List<String> gone = new ArrayList<>();
    for (Dispatched sent : dispatched.values()) {
      RunOpenStep step = sent.step();
      if (alive.contains(step.token())) {
        continue;
      }
      gone.add(step.token());
      String name = EffectViews.nameOr(step.name(), step.step());
      String withdrawal = withdrawalOf(step, accepted.effects());
      boolean decided = decision != null
          && step.token().equals(decision.activationId());
      boolean expired = EXPIRED.equals(withdrawal);
      if (!expired && (decided || ending)) {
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
   * Por que a etapa saiu sem decisão: o prazo dela venceu, e ela seguiu o
   * caminho de vencimento; ou, como as demais, pelo passo
   * ({@link #withdrawalOf(List)}).
   */
  static String withdrawalOf(RunOpenStep step, List<RunEffect> effects) {
    for (RunEffect effect : effects) {
      boolean expired = effect instanceof RunEffect.StepResolved resolved
          && resolved.by() == RunEffect.ResolvedBy.DEADLINE
          && resolved.step().equals(step.step());
      if (expired) {
        return EXPIRED;
      }
    }
    return withdrawalOf(effects);
  }

  /**
   * Por que as etapas saíram sem decisão: uma exceção interruptiva acionada no
   * passo (a da etapa ou o prazo de uma exceção vencido) as interrompeu; sem
   * ela, o caminho delas terminou.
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
   * Espera a resposta do {@code board} ao marco dentro do passo, no
   * histórico anterior ao {@link #MILESTONE_PARKING}.
   */
  private MilestoneAnswer awaitAnswer(String milestone) {
    Workflow.await(() -> answerFor(milestone) != null);
    MilestoneAnswer answer = answerFor(milestone);
    answers.remove(answer);
    warnIfRefused(answer);
    return answer;
  }

  /**
   * A recusa (coluna removida, cartão arquivado) também solta a espera, e o
   * processo segue, como no motor do navegador quando o marco não move o
   * cartão.
   */
  private void warnIfRefused(MilestoneAnswer answer) {
    if (MilestoneAnswer.REFUSED.equals(answer.result())) {
      log.warn("Marco recusado pelo board; o processo segue run={} marco={}"
          + " coluna={} motivo={}", input.runId(), answer.milestone(),
          answer.columnId(), answer.reason());
    }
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
