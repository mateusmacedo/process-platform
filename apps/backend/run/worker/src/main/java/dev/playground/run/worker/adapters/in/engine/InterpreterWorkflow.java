package dev.playground.run.worker.adapters.in.engine;

import dev.playground.process.graph.domain.model.CalledProcess;
import dev.playground.process.graph.domain.model.CancelPropagation;
import dev.playground.process.graph.domain.model.ExpiryPolicy;
import dev.playground.process.graph.domain.model.InterpreterResult;
import dev.playground.process.graph.domain.model.RunEffect;
import dev.playground.process.graph.domain.model.RunEvent;
import dev.playground.process.graph.domain.model.RunLevel;
import dev.playground.process.graph.domain.model.RunOpenStep;
import dev.playground.process.graph.domain.model.RunState;
import dev.playground.process.graph.domain.model.RunStep;
import dev.playground.process.graph.domain.model.RunToken;
import dev.playground.process.graph.domain.model.StepAssignee;
import dev.playground.process.graph.domain.model.SubprocessCalls;
import dev.playground.run.core.domain.model.ActivationId;
import dev.playground.run.core.domain.model.Incident;
import dev.playground.run.core.domain.model.ResolutionKind;
import dev.playground.run.core.domain.model.RunId;
import dev.playground.run.worker.adapters.in.engine.EffectView.AssigneeView;
import io.temporal.activity.ActivityOptions;
import io.temporal.api.enums.v1.ParentClosePolicy;
import io.temporal.api.enums.v1.WorkflowIdReusePolicy;
import io.temporal.common.RetryOptions;
import io.temporal.common.SearchAttributeKey;
import io.temporal.common.SearchAttributes;
import io.temporal.failure.ApplicationFailure;
import io.temporal.failure.CanceledFailure;
import io.temporal.failure.ChildWorkflowFailure;
import io.temporal.failure.TemporalFailure;
import io.temporal.workflow.Async;
import io.temporal.workflow.CancellationScope;
import io.temporal.workflow.ChildWorkflowCancellationType;
import io.temporal.workflow.ChildWorkflowOptions;
import io.temporal.workflow.Promise;
import io.temporal.workflow.SignalExternalWorkflowException;
import io.temporal.workflow.Workflow;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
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
 * NOTE: a pausa tem duas fases (ADR 0043). No pedido, as decisões passam a
 * ser recusadas; o trabalho em curso continua (a resposta de um marco pedido
 * antes, o vencimento de prazos e os sinais): o passo é aplicado e as etapas
 * que ele fecha são projetadas, mas o que ele abriria fica retido num
 * portão, com o mecanismo de estacionar do marco. A pausa só é informada
 * ({@code run.paused.v1}) no ponto seguro, sem marco esperando resposta; até
 * lá, a execução fica "pausa solicitada". A retomada informa a execução em
 * andamento e solta o portão, na ordem em que os efeitos entraram. O
 * cancelamento descarta o que está estacionado e o que está no portão; o
 * encerramento da projeção fecha as ativações, e o {@code run.closed.v1}
 * desfaz a espera no {@code board}. No histórico gravado antes do
 * {@link #PAUSE_GATES}, a pausa é informada no pedido, a resposta do marco é
 * projetada na hora, nada vence na pausa e o sinal espera a retomada.
 *
 * <p>
 * NOTE: com a fila vazia, o laço espera também o vencimento mais próximo das
 * etapas despachadas com prazo; no vencimento, a etapa segue o caminho de
 * vencimento ({@code DeadlineReached}) e a tarefa sai como vencida. O que
 * já está na fila vem antes do vencimento: a decisão que chegou e foi aceita
 * resolve a etapa, e o prazo dela deixa de valer. Na pausa, o prazo segue
 * correndo e vence, e o caminho de vencimento fica no portão.
 *
 * <p>
 * NOTE: na semântica da versão a partir da 2 (ADR 0043), o temporizador não
 * abre tarefa: espera o relógio pelo mesmo mecanismo do prazo e, no
 * vencimento, conclui como a decisão da própria ativação. Na semântica 1, e
 * no histórico gravado antes do {@link #REAL_TIMERS}, ele segue como tarefa
 * de pessoa.
 *
 * <p>
 * NOTE: na mesma semântica, a espera por evento não abre tarefa: espera o
 * sinal, que chega pelo update {@code signal} e entra na fila como as
 * decisões, e vence pelo prazo dela, como o temporizador. A entrega e o
 * vencimento concluem como a decisão da própria ativação, com a saída
 * tomada. O sinal que chega com a execução pausada é aplicado na hora, e o
 * que ele abriria fica no portão; o que fica a caminho quando a execução é
 * encerrada sai como recusa. Na semântica 1, e no histórico gravado antes do
 * {@link #SIGNALS}, a espera segue como tarefa de pessoa.
 *
 * <p>
 * NOTE: a tarefa humana e a aprovação com a política de vencimento
 * {@code open-incident} (ADR 0043) não seguem o caminho de vencimento: a
 * tarefa sai como vencida e a etapa para num incidente, na mesma ativação,
 * até uma pessoa resolver pelo update {@code resolveIncident}; com
 * {@code reassign}, a tarefa sai como vencida e a etapa reabre como ativação
 * nova com o responsável da política. O vencimento da espera por vaga
 * ({@code capacityWaitExpired}) abre um incidente em cada marco estacionado
 * à espera daquela vaga, que deixa de contar para o ponto seguro da pausa.
 * As resoluções reabrem a etapa ({@code retry}, {@code reassign}; no marco, o
 * pedido de marco de novo), seguem sem os valores ({@code skip}; no marco, o
 * resto estacionado) ou concluem com eles ({@code confirm}). No histórico
 * gravado antes do {@link #INCIDENTS}, nada disso acontece.
 *
 * <p>
 * NOTE: na semântica a partir da 2 (ADR 0043), o subprocesso que chama uma
 * versão publicada inicia um workflow filho deste mesmo tipo, com o id
 * {@code <runId>.<ativação>}, gravado antes como execução própria; a etapa
 * espera numa ativação {@code child} e, quando a filha conclui, aplica as
 * saídas com o que ela oferece. A filha que falha ou é cancelada abre um
 * incidente {@code child-failed}. A propagação do cancelamento vem do bloco
 * ({@code cancel}: a mãe cancelada cancela a filha e só fecha depois dela;
 * {@code let-finish}: a filha segue). A pausa da mãe vai às filhas, e o ponto
 * seguro exige todas pausadas; a retomada as retoma. A filha além de
 * {@link SubprocessCalls#MAX_DEPTH} níveis falha no início. No histórico
 * gravado antes do {@link #CHILD_RUNS}, o subprocesso segue embutido.
 *
 * <p>
 * NOTE: a execução guarda, na ordem em que concluíram, as etapas que uma
 * pessoa concluiu (a decisão de concluir ou escolher e a confirmação de um
 * incidente) e que têm o que desfazer (ADR 0043). No cancelamento, depois de
 * as filhas canceladas junto fecharem (cada uma compensa na própria
 * execução), ela abre a tarefa que desfaz cada uma, da última para a
 * primeira e uma de cada vez, como o {@code Saga} sequencial, e só grava o
 * cancelamento quando a última é concluída. Desde o início do cancelamento,
 * só a decisão da compensação aberta vale. No histórico gravado antes do
 * {@link #COMPENSATION}, o cancelamento fecha na hora.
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

  // WHY: o temporizador que espera o relógio, sem tarefa, muda os comandos do
  // workflow; o histórico gravado antes dele (sem o marcador) segue abrindo o
  // temporizador como tarefa de pessoa no replay.
  static final String REAL_TIMERS = "real-timers";
  private static final int WITH_REAL_TIMERS = 1;

  // WHY: a espera por evento que espera o sinal, sem tarefa, muda os comandos
  // do workflow; o histórico gravado antes dela (sem o marcador) segue
  // abrindo a espera como tarefa de pessoa no replay.
  static final String SIGNALS = "signals";
  private static final int WITH_SIGNALS = 1;

  // WHY: a pausa em duas fases, com o portão, muda os comandos do workflow; o
  // histórico gravado antes dela (sem o marcador) segue informando a pausa no
  // pedido, sem vencer prazo na pausa e com o sinal retido até a retomada, no
  // replay.
  static final String PAUSE_GATES = "pause-gates";
  private static final int WITH_PAUSE_GATES = 1;
  private static final String RELEASE_PREFIX = "/released-";

  // WHY: o incidente (o vencimento com política, a espera por vaga vencida e
  // as resoluções) muda os comandos do workflow; o histórico gravado antes
  // dele (sem o marcador) segue o caminho de vencimento e espera o marco em
  // silêncio no replay.
  static final String INCIDENTS = "incidents";
  private static final int WITH_INCIDENTS = 1;
  private static final String INCIDENT_PREFIX = "incident-";

  // WHY: a execução filha (o workflow filho, a gravação dela e os sinais de
  // pausa) muda os comandos do workflow; o histórico gravado antes dela (sem
  // o marcador) segue com o subprocesso embutido no replay.
  static final String CHILD_RUNS = "child-runs";
  private static final int WITH_CHILD_RUNS = 1;
  static final String TOO_DEEP = "A execução filha passa do limite de "
      + SubprocessCalls.MAX_DEPTH + " níveis de subprocesso.";
  private static final String CHILD_RECORDED = "/recorded";
  private static final String CHILD_STARTED = "/started";
  private static final String CHILD_CLOSED = "/child-closed-";
  private static final String CHILDREN_CANCELLED = "/children-cancelled";
  private static final SearchAttributeKey<String> WORKSPACE = SearchAttributeKey
      .forKeyword("workspaceId");

  // WHY: a compensação no cancelamento (as tarefas que desfazem as etapas
  // concluídas) muda os comandos do workflow; o histórico gravado antes dela
  // (sem o marcador) segue gravando o cancelamento na hora no replay.
  static final String COMPENSATION = "compensation";
  private static final int WITH_COMPENSATION = 1;
  private static final String COMPENSATION_PREFIX = "compensation-";
  private static final String COMPENSATING = "/compensating";
  static final String BEING_CANCELLED = "A execução está sendo cancelada.";
  private static final String NOT_STARTED = "A execução ainda não começou.";
  private static final String ALREADY_CLOSED = "A execução já foi encerrada.";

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
  private final RunInterpreter interpreter = new RunInterpreter();
  private final Deque<Pending> queue = new ArrayDeque<>();
  private final List<MilestoneAnswer> answers = new ArrayList<>();
  private final Set<String> answered = new HashSet<>();
  private final Map<String, Dispatched> dispatched = new LinkedHashMap<>();
  private final List<Parked> parked = new ArrayList<>();
  private final Set<String> signalled = new HashSet<>();
  private final List<SignalInput> held = new ArrayList<>();
  private final List<Gated> gate = new ArrayList<>();
  private final Map<String, OpenIncident> openIncidents = new LinkedHashMap<>();
  private final Set<String> resolving = new HashSet<>();
  private final Map<String, AssigneeView> reassigned = new HashMap<>();
  private final Set<String> expiries = new HashSet<>();
  private final Map<String, OpenChild> children = new LinkedHashMap<>();
  private final Set<String> pausedChildren = new HashSet<>();
  private final List<Compensable> compensable = new ArrayList<>();
  private final Set<String> undone = new HashSet<>();

  private RunInput input;
  private RunLevel plan;
  private RunState state;
  private boolean paused;
  private boolean pausedAtSafePoint;
  private boolean parking;
  private int milestones;
  private int interventions;
  private int releases;
  private int incidentCount;
  private int compensations;
  private boolean cancelling;
  private String undoing;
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

  private record Signaled(SignalInput signal) implements Pending {
  }

  private record Resolving(ResolutionInput resolution) implements Pending {
  }

  private record CapacityExpired(CapacityExpiryInput expiry)
      implements
        Pending {
  }

  /**
   * A execução filha da ativação fechou: com a visão dela, quando o workflow
   * filho terminou, ou com a falha (o cancelamento é um
   * {@code CanceledFailure}).
   */
  private record ChildEnded(String activation, RunView view,
      RuntimeException failure) implements Pending {
  }

  private record ChildPaused(String childRunId) implements Pending {
  }

  /**
   * Uma execução filha em curso: a ativação da etapa que a espera, o id
   * dela, a política de cancelamento, o escopo em que nasceu, a promessa do
   * fim e o stub, para os sinais de pausa e retomada.
   */
  private record OpenChild(String activation, String childRunId,
      RunOpenStep step, CancelPropagation policy, CancellationScope scope,
      Promise<RunView> result, RunWorkflow stub) {
  }

  /**
   * Uma etapa concluída que a execução desfaz se for cancelada (ADR 0043): o
   * endereço e o nome dela, o que desfazer e quem desfaz, que falta
   * ({@code null}) quando vale o responsável do cartão.
   */
  private record Compensable(String step, String stepName, String undo,
      StepAssignee undoer) {
  }

  /**
   * Um incidente aberto: a origem e, na tarefa vencida, a etapa aberta (com a
   * ficha, que segue no interpretador) ou, na espera por vaga vencida, a
   * espera estacionada do marco.
   */
  private record OpenIncident(String id, Incident.Cause cause,
      RunOpenStep step, Parked parked) {
  }

  /**
   * O resto de um passo à espera da resposta do {@code board} a um marco: a
   * ativação e a chave do marco, a etapa que o alcançou, a causa do trecho
   * que o pediu e os efeitos que vêm depois dele, na ordem.
   */
  private record Parked(String activation, String milestone, String step,
      String stepName, String cause, List<RunEffect> rest) {
  }

  /**
   * O que um passo aplicado na pausa abriria (despacho de tarefa, pedido de
   * marco, temporizador, espera por sinal, fim), retido no portão até a
   * retomada: os efeitos do passo, na ordem.
   */
  private record Gated(List<RunEffect> rest) {
  }

  /**
   * Uma etapa despachada: para uma pessoa ({@code TASK}), o temporizador que
   * espera o relógio ({@code TIMER}) ou a espera por evento que espera o
   * sinal ({@code SIGNAL}), com o instante em que vence, calculado uma vez,
   * no despacho; falta ({@code null}) na etapa sem prazo.
   */
  private record Dispatched(RunOpenStep step, Instant dueAt, Wait kind) {
  }

  private enum Wait {
    TASK,
    TIMER,
    SIGNAL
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
      rejectPendingSignals();
      rejectPendingResolutions();
      Workflow.await(Workflow::isEveryHandlerFinished);
      return view();
    } catch (TemporalFailure interrupted) {
      if (!CancellationScope.current().isCancelRequested()) {
        throw interrupted;
      }
      Workflow.newDetachedCancellationScope(() -> {
        cancelling = true;
        closeChildrenOnCancel();
        compensate();
        activities.applyResult(closed(EngineResult.CANCELLED, null));
        rejectPendingSignals();
        rejectPendingResolutions();
      }).run();
      throw interrupted;
    }
  }

  @Override
  public void validateDecide(DecisionInput decision) {
    if (cancelling) {
      validateDuringCancellation(decision);
      return;
    }
    if (state == null) {
      throw refusal(Decisions.STEP_ALREADY_RESOLVED, NOT_STARTED);
    }
    if (state.status() != RunState.Status.RUNNING) {
      throw refusal(Decisions.RUN_CLOSED, ALREADY_CLOSED);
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

  /**
   * No cancelamento (ADR 0043), só a decisão da compensação aberta vale, e
   * ela só conclui, sem valores; a de uma compensação já concluída sai como
   * etapa resolvida, e a das outras tarefas, como execução encerrada.
   */
  private void validateDuringCancellation(DecisionInput decision) {
    String activation = decision.activationId();
    if (undone.contains(activation)) {
      throw refusal(Decisions.STEP_ALREADY_RESOLVED,
          "A compensação já foi concluída.");
    }
    if (!activation.equals(undoing)) {
      throw refusal(Decisions.RUN_CLOSED, BEING_CANCELLED);
    }
    boolean withoutValues = decision.values() == null
        || decision.values().isEmpty();
    if (!DecisionInput.COMPLETE.equals(decision.action()) || !withoutValues) {
      throw refusal(Decisions.INVALID_DECISION,
          "A compensação só se conclui, sem campos.");
    }
  }

  /**
   * Recusa o sinal da execução encerrada e o da ativação que não espera
   * aquele sinal: a que saiu, a que não é espera por sinal, a que aguarda
   * outro evento e a que já tem um sinal a caminho. A execução pausada
   * aceita o sinal ({@link #deliver}).
   */
  @Override
  public void validateSignal(SignalInput signal) {
    if (state == null) {
      throw refusal(SignalInput.ACTIVATION_NOT_WAITING, NOT_STARTED);
    }
    if (state.status() != RunState.Status.RUNNING) {
      throw refusal(SignalInput.RUN_CLOSED, ALREADY_CLOSED);
    }
    if (!awaitsSignal(signal)) {
      throw refusal(SignalInput.ACTIVATION_NOT_WAITING,
          "A etapa não espera esse sinal.");
    }
  }

  @Override
  public void signal(SignalInput signal) {
    signalled.add(signal.activationId());
    queue.addLast(new Signaled(signal));
  }

  /**
   * Recusa a resolução da execução encerrada ou pausada, a do incidente que
   * não está aberto (ou já tem resolução a caminho), a que a origem dele não
   * aceita e a que o interpretador recusa na etapa da tarefa vencida.
   */
  @Override
  public void validateResolveIncident(ResolutionInput resolution) {
    if (state == null) {
      throw refusal(ResolutionInput.INCIDENT_RESOLVED, NOT_STARTED);
    }
    if (!isRunning() && !closingParked()) {
      throw refusal(ResolutionInput.RUN_CLOSED, ALREADY_CLOSED);
    }
    if (paused) {
      throw refusal(ResolutionInput.RUN_PAUSED, "A execução está pausada.");
    }
    OpenIncident open = openIncidents.get(resolution.incidentId());
    if (open == null || resolving.contains(resolution.incidentId())) {
      throw refusal(ResolutionInput.INCIDENT_RESOLVED,
          "O incidente não está aberto.");
    }
    if (!allows(open, resolution)) {
      throw refusal(ResolutionInput.INVALID_RESOLUTION,
          "O incidente não aceita essa resolução.");
    }
    if (open.step() == null) {
      return;
    }
    InterpreterResult result = interpreter.apply(plan, state,
        eventOf(open.step(), resolution));
    if (result instanceof InterpreterResult.Refused(var refused)) {
      throw refusal(ResolutionInput.INVALID_RESOLUTION, refused.message());
    }
  }

  @Override
  public void resolveIncident(ResolutionInput resolution) {
    resolving.add(resolution.incidentId());
    queue.addLast(new Resolving(resolution));
  }

  @Override
  public void capacityWaitExpired(CapacityExpiryInput expiry) {
    if (expiries.add(expiry.eventId())) {
      queue.addLast(new CapacityExpired(expiry));
    }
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

  /**
   * Pede a pausa da execução em andamento e da filha que ainda não carregou
   * a versão, que a mãe pausa logo depois de iniciá-la; a fila a aplica
   * depois do início. A raiz ignora a pausa antes do grafo.
   */
  @Override
  public void pause() {
    if ((isRunning() || childAwaitingStart()) && !paused) {
      paused = true;
      queue.addLast(new Paused());
    }
  }

  /**
   * Retoma a execução pausada em andamento, a filha que ainda não carregou a
   * versão e também a que tem o fim no portão, que só se encerra na soltura.
   */
  @Override
  public void resume() {
    if (paused && (isRunning() || childAwaitingStart() || !gate.isEmpty())) {
      paused = false;
      queue.addLast(new Resumed());
      for (SignalInput signal : held) {
        queue.addLast(new Signaled(signal));
      }
      held.clear();
    }
  }

  @Override
  public void childPaused(String childRunId) {
    queue.addLast(new ChildPaused(childRunId));
  }

  @Override
  public RunView view() {
    if (failure != null) {
      return new RunView(RunView.FAILED, false, null, null, failure, Map.of(),
          List.of(), null);
    }
    if (state == null) {
      return new RunView(RunView.STARTING, paused, null, null, null, Map.of(),
          List.of(), null);
    }
    boolean completed = state.status() == RunState.Status.COMPLETED;
    RunStep.Outcome outcome = state.outcome();
    return new RunView(completed ? RunView.COMPLETED : RunView.RUNNING,
        paused, outcome == null ? null : outcome.kind(),
        outcome == null ? null : outcome.label(), null, dataOf(state),
        openSteps(), RunInterpreter.offeredBy(plan, state));
  }

  /** Os valores que cada etapa gravou, pela chave dela. */
  static Map<String, Map<String, Object>> dataOf(RunState state) {
    Map<String, Map<String, Object>> data = new LinkedHashMap<>();
    state.data().forEach((key, step) -> data.put(key, step.values()));
    return data;
  }

  /**
   * Carrega o grafo e dá o primeiro passo; sem a versão, ou com ela
   * ilegível, encerra com falha e o motivo, como a filha além do limite de
   * níveis.
   */
  private boolean started() {
    if (input.levels() > SubprocessCalls.MAX_DEPTH) {
      return fail(TOO_DEEP);
    }
    VersionDocuments documents = activities.loadVersions(new VersionRequest(
        input.workspaceId(), input.processId(), input.processVersion()));
    if (documents.main() == null) {
      return fail(VERSION_MISSING);
    }
    try {
      plan = RunDocuments.planOf(documents, runsChildren(documents));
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

  /**
   * Se o subprocesso que chama uma versão publicada vira execução filha: a
   * versão pode ter filha e o histórico tem o marcador; consultado só quando
   * pode haver filha, para o histórico sem ela não ganhar o marcador.
   */
  private static boolean runsChildren(VersionDocuments documents) {
    return RunDocuments.mayRunChildren(documents) && childRunsOn();
  }

  private static boolean childRunsOn() {
    return Workflow.getVersion(CHILD_RUNS, Workflow.DEFAULT_VERSION,
        WITH_CHILD_RUNS) >= WITH_CHILD_RUNS;
  }

  private boolean childAwaitingStart() {
    return state == null && failure == null
        && Workflow.getInfo().getParentWorkflowId().isPresent();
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
    Dispatched nearest = deadlinesRun() ? nearestDue() : null;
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

  /**
   * Se os prazos vencem agora: fora da pausa e, com o portão, também nela; no
   * histórico anterior ao {@link #PAUSE_GATES}, nada vence na pausa.
   */
  private boolean deadlinesRun() {
    return !paused || pauseGatesOn();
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
    if (expiresByPolicy(due)) {
      return;
    }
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
    dispatched.put(step.token(), new Dispatched(step, null, due.kind()));
  }

  /**
   * Vence a tarefa pela política dela (ADR 0043): abrir um incidente ou
   * reabrir com o responsável da política. Devolve falso na política do
   * caminho de vencimento, em outra etapa e no histórico anterior ao
   * {@link #INCIDENTS}.
   */
  private boolean expiresByPolicy(Dispatched due) {
    if (due.kind() != Wait.TASK) {
      return false;
    }
    ExpiryPolicy policy = stepOf(due.step())
        .map(RunStep::expiryPolicy).orElse(ExpiryPolicy.EXPIRED_PATH);
    if (policy == ExpiryPolicy.EXPIRED_PATH || !incidentsOn()) {
      return false;
    }
    if (policy == ExpiryPolicy.OPEN_INCIDENT) {
      openTaskIncident(due.step());
    } else {
      reassignOnExpiry(due);
    }
    return true;
  }

  private static boolean incidentsOn() {
    return Workflow.getVersion(INCIDENTS, Workflow.DEFAULT_VERSION,
        WITH_INCIDENTS) >= WITH_INCIDENTS;
  }

  private Optional<RunStep> stepOf(RunOpenStep step) {
    return plan.stepAt(step.step());
  }

  /**
   * A tarefa vencida sai como vencida, e a etapa para num incidente na mesma
   * ativação; a ficha fica no interpretador até a resolução.
   */
  private void openTaskIncident(RunOpenStep step) {
    dispatched.remove(step.token());
    String id = INCIDENT_PREFIX + (++incidentCount);
    openIncidents.put(id,
        new OpenIncident(id, Incident.Cause.TASK_EXPIRED, step, null));
    List<EffectView> views = new ArrayList<>();
    views.add(expired(step));
    views.add(EffectViews.taskIncident(step, id));
    project(views, input.runId() + EXPIRY_PREFIX + step.token(),
        StepStatesView.of(plan, state));
  }

  /**
   * A tarefa vencida sai como vencida, e a etapa reabre como ativação nova,
   * com o responsável da política (ou o da etapa, sem um válido) e o mesmo
   * prazo relativo; na pausa, a tarefa nova fica no portão. Se o
   * interpretador recusar, a etapa fica sem prazo, como no vencimento.
   */
  private void reassignOnExpiry(Dispatched due) {
    RunOpenStep step = due.step();
    InterpreterResult result = interpreter.apply(plan, state,
        new RunEvent.Reopen(step.step(), step.token()));
    if (!(result instanceof InterpreterResult.Accepted accepted)) {
      log.warn("Reatribuição recusada pelo interpretador; a etapa fica sem"
          + " prazo run={} etapa={} ficha={}", input.runId(), step.step(),
          step.token());
      dispatched.put(step.token(), new Dispatched(step, null, due.kind()));
      return;
    }
    dispatched.remove(step.token());
    reassigned.put(reopenedToken(accepted), policyAssignee(step));
    state = accepted.state();
    List<EffectView> start = new ArrayList<>();
    start.add(expired(step));
    start.addAll(closedSteps(accepted, null));
    projectEffects(start, input.runId() + EXPIRY_PREFIX + step.token(),
        accepted.effects());
  }

  private AssigneeView policyAssignee(RunOpenStep step) {
    StepAssignee chosen = stepOf(step).map(RunStep::expiryAssignee)
        .orElse(null);
    return EffectViews.assigneeOf(chosen == null ? step.assignee() : chosen,
        input.cardAssignee());
  }

  private static EffectView expired(RunOpenStep step) {
    return new EffectView.StepWithdrawn(step.token(), step.step(),
        EffectViews.nameOr(step.name(), step.step()), EXPIRED);
  }

  /**
   * A ficha nova da etapa reaberta: o único efeito da reabertura é a etapa
   * aberta de novo ({@code RunEvent.Reopen}).
   */
  private static String reopenedToken(InterpreterResult.Accepted accepted) {
    return ((RunEffect.StepOpened) accepted.effects().get(0)).token();
  }

  /**
   * Abre um incidente em cada marco estacionado à espera daquela vaga; o
   * marco parado deixa de contar para o ponto seguro da pausa.
   */
  private void capacityExpired(CapacityExpiryInput expiry) {
    List<Parked> waiting = new ArrayList<>();
    for (Parked candidate : parked) {
      if (candidate.milestone().equals(expiry.milestone())
          && !inIncident(candidate)) {
        waiting.add(candidate);
      }
    }
    if (waiting.isEmpty() || !incidentsOn()) {
      log.warn("Vaga vencida sem marco à espera; o processo não muda run={}"
          + " marco={} evento={}", input.runId(), expiry.milestone(),
          expiry.eventId());
      return;
    }
    List<EffectView> views = new ArrayList<>();
    for (Parked stopped : waiting) {
      String id = INCIDENT_PREFIX + (++incidentCount);
      openIncidents.put(id,
          new OpenIncident(id, Incident.Cause.CAPACITY_EXPIRED,
              null, stopped));
      views.add(new EffectView.IncidentOpened(stopped.activation(), id,
          stopped.step(), stopped.stepName(), EffectViews.CAPACITY_EXPIRED,
          stopped.milestone(), null));
    }
    project(views, expiry.eventId(), StepStatesView.of(plan, state));
    reportPauseAtSafePoint();
  }

  private boolean inIncident(Parked waiting) {
    for (OpenIncident open : openIncidents.values()) {
      if (waiting.equals(open.parked())) {
        return true;
      }
    }
    return false;
  }

  /**
   * Aplica a resolução ao incidente; a do incidente que já não está aberto,
   * porque a etapa saiu por outro caminho antes, sai como recusa.
   */
  private void resolve(ResolutionInput resolution) {
    resolving.remove(resolution.incidentId());
    OpenIncident open = openIncidents.remove(resolution.incidentId());
    if (open == null) {
      rejectResolution(resolution, ResolutionInput.INCIDENT_RESOLVED, null);
      return;
    }
    if (open.parked() != null) {
      resolveMilestone(open, resolution);
    } else {
      resolveTask(open, resolution);
    }
  }

  /**
   * Na tarefa vencida: reabre a etapa como ativação nova (com o responsável
   * escolhido, no {@code reassign}), segue sem os valores ou conclui com
   * eles. A recusa do interpretador volta o incidente a aberto.
   */
  private void resolveTask(OpenIncident open, ResolutionInput resolution) {
    RunOpenStep step = open.step();
    InterpreterResult result = interpreter.apply(plan, state,
        eventOf(step, resolution));
    if (result instanceof InterpreterResult.Refused(var refused)) {
      openIncidents.put(open.id(), open);
      rejectResolution(resolution, ResolutionInput.INVALID_RESOLUTION,
          refused.message());
      return;
    }
    InterpreterResult.Accepted accepted = (InterpreterResult.Accepted) result;
    if (ResolutionInput.REASSIGN.equals(resolution.kind())) {
      reassigned.put(reopenedToken(accepted), assigneeOf(resolution));
    }
    if (ResolutionInput.CONFIRM.equals(resolution.kind())) {
      remember(step.step());
    }
    state = accepted.state();
    List<EffectView> start = new ArrayList<>();
    start.add(new EffectView.IncidentResolved(step.token(), open.id(),
        resolution.kind()));
    start.addAll(closedSteps(accepted, null));
    projectEffects(start, resolution.deliveryId(), accepted.effects());
  }

  /**
   * Na espera por vaga vencida: o {@code retry} pede o marco de novo, com
   * ativação nova, e estaciona o mesmo resto; o {@code skip} projeta o resto
   * estacionado, como a resposta do marco.
   */
  private void resolveMilestone(OpenIncident open,
      ResolutionInput resolution) {
    Parked stopped = open.parked();
    parked.remove(stopped);
    EffectView resolved = new EffectView.IncidentResolved(
        stopped.activation(), open.id(), resolution.kind());
    if (ResolutionInput.SKIP.equals(resolution.kind())) {
      projectEffects(new ArrayList<>(List.of(resolved)),
          resolution.deliveryId(), stopped.rest());
      reportPauseAtSafePoint();
      return;
    }
    String activation = MILESTONE_PREFIX + (++milestones);
    parked.add(new Parked(activation, stopped.milestone(), stopped.step(),
        stopped.stepName(), resolution.deliveryId(), stopped.rest()));
    project(List.of(resolved, new EffectView.MilestoneReached(activation,
        stopped.step(), stopped.stepName(), stopped.milestone())),
        resolution.deliveryId(), StepStatesView.of(plan, state));
  }

  /** A resolução da etapa da tarefa vencida como acontecimento. */
  private static RunEvent eventOf(RunOpenStep step,
      ResolutionInput resolution) {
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
      default -> new RunEvent.Reopen(step.step(), step.token());
    };
  }

  /** A origem do incidente aceita o tipo da resolução (ADR 0043). */
  private static boolean allows(OpenIncident open,
      ResolutionInput resolution) {
    for (ResolutionKind kind : open.cause().allowed()) {
      if (kind.value().equals(resolution.kind())) {
        return true;
      }
    }
    return false;
  }

  /** O responsável da reatribuição; sem ele, a tarefa de qualquer membro. */
  private static AssigneeView assigneeOf(ResolutionInput resolution) {
    if (resolution.assigneeKind() == null) {
      return null;
    }
    return new AssigneeView(resolution.assigneeKind(),
        resolution.assigneeId());
  }

  private void rejectResolution(ResolutionInput resolution, String reason,
      String message) {
    activities.rejectResolution(new ResolutionRejection(input.workspaceId(),
        input.runId(), resolution.incidentId(), reason, message,
        resolution.deliveryId(), input.correlationId()));
  }

  /**
   * A resolução que esperava na fila quando a execução foi encerrada sai como
   * recusa da execução encerrada, como o sinal.
   */
  private void rejectPendingResolutions() {
    List<ResolutionInput> pending = new ArrayList<>();
    for (Pending waiting : queue) {
      if (waiting instanceof Resolving(var resolution)) {
        pending.add(resolution);
      }
    }
    queue.removeIf(Resolving.class::isInstance);
    for (ResolutionInput resolution : pending) {
      rejectResolution(resolution, ResolutionInput.RUN_CLOSED, null);
    }
  }

  private void handle(Pending pending) {
    switch (pending) {
      case Decided(var decision) -> apply(decision);
      case Paused() -> pauseRequested();
      case Resumed() -> resumed();
      case Answered(var answer) -> answered(answer);
      case Signaled(var signal) -> deliver(signal);
      case Resolving(var resolution) -> resolve(resolution);
      case CapacityExpired(var expiry) -> capacityExpired(expiry);
      case ChildEnded ended -> childEnded(ended);
      case ChildPaused(var childRunId) -> childPausedAtSafePoint(childRunId);
    }
  }

  /**
   * O pedido de pausa: com o portão, a pausa só é informada no ponto seguro;
   * no histórico anterior ao {@link #PAUSE_GATES}, é informada no pedido.
   */
  private void pauseRequested() {
    if (pauseGatesOn()) {
      signalChildren(RunWorkflow::pause);
      reportPauseAtSafePoint();
    } else {
      activities.applyResult(engineState(EngineResult.PAUSED));
    }
  }

  /**
   * Informa a pausa ({@code run.paused.v1}) uma vez, quando a pausa pedida
   * chega ao ponto seguro; até lá, a execução fica "pausa solicitada". A
   * filha avisa a mãe, que espera todas as filhas pausadas.
   */
  private void reportPauseAtSafePoint() {
    if (paused && !pausedAtSafePoint && atSafePoint() && pauseGatesOn()) {
      pausedAtSafePoint = true;
      activities.applyResult(engineState(EngineResult.PAUSED));
      Workflow.getInfo().getParentWorkflowId()
          .ifPresent(this::tellMotherPaused);
    }
  }

  /**
   * O ponto seguro da pausa: nenhum marco pedido esperando a resposta (o
   * marco parado num incidente já não espera o {@code board}) e todas as
   * filhas em curso pausadas.
   */
  private boolean atSafePoint() {
    for (Parked waiting : parked) {
      if (!inIncident(waiting)) {
        return false;
      }
    }
    for (OpenChild child : children.values()) {
      if (!pausedChildren.contains(child.childRunId())) {
        return false;
      }
    }
    return true;
  }

  /** A filha em curso chegou ao ponto seguro da pausa que a mãe pediu. */
  private void childPausedAtSafePoint(String childRunId) {
    if (paused && isOpenChild(childRunId)) {
      pausedChildren.add(childRunId);
    }
    reportPauseAtSafePoint();
  }

  private boolean isOpenChild(String childRunId) {
    for (OpenChild child : children.values()) {
      if (child.childRunId().equals(childRunId)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Avisa a mãe de que esta filha chegou ao ponto seguro; a mãe que já fechou
   * recusa o sinal, e não há o que fazer.
   */
  private void tellMotherPaused(String motherId) {
    RunWorkflow mother = Workflow.newExternalWorkflowStub(RunWorkflow.class,
        motherId);
    try {
      mother.childPaused(input.runId());
    } catch (SignalExternalWorkflowException closed) {
      log.info("Mãe já encerrada; o aviso da pausa da filha fica sem destino"
          + " run={} mãe={}", input.runId(), motherId);
    }
  }

  /**
   * Manda o sinal a cada filha em curso; a que fechou antes recusa o sinal,
   * e o fim dela chega à mãe pela promessa.
   */
  private void signalChildren(Consumer<RunWorkflow> signal) {
    for (OpenChild child : List.copyOf(children.values())) {
      try {
        signal.accept(child.stub());
      } catch (SignalExternalWorkflowException closed) {
        log.info("Filha já encerrada; o sinal fica sem destino run={}"
            + " filha={}", input.runId(), child.childRunId());
      }
    }
  }

  /**
   * A retomada: informa a execução em andamento ({@code run.resumed.v1}) e só
   * depois solta o portão, para o que ele guardava ser despachado com a
   * execução já ativa.
   */
  private void resumed() {
    pausedAtSafePoint = false;
    activities.applyResult(engineState(EngineResult.RUNNING));
    pausedChildren.clear();
    signalChildren(RunWorkflow::resume);
    releaseGate();
  }

  /**
   * Projeta o que ficou no portão, na ordem em que entrou, com o estado de
   * agora, como a resposta do marco projeta o resto estacionado; cada item
   * tem a causa própria da soltura.
   */
  private void releaseGate() {
    List<Gated> releasing = new ArrayList<>(gate);
    gate.clear();
    for (Gated retained : releasing) {
      String cause = input.runId() + RELEASE_PREFIX + (++releases);
      projectEffects(new ArrayList<>(), cause, retained.rest());
    }
  }

  /**
   * A resposta do marco; na pausa pedida, a que solta o último marco à
   * espera leva a execução ao ponto seguro.
   */
  private void answered(MilestoneAnswer answer) {
    settle(answer);
    reportPauseAtSafePoint();
  }

  /**
   * Se o que um passo abriria fica no portão: na pausa pedida e, até a
   * retomada soltá-lo, enquanto ele guardar algo, para o que entrou antes
   * sair antes.
   */
  private boolean gating() {
    return !gate.isEmpty() || paused && pauseGatesOn();
  }

  /**
   * Se a pausa segue em duas fases, com o portão; só é consultado com a pausa
   * pedida, para o histórico sem pausa não ganhar o marcador.
   *
   * <p>
   * NOTE: é de pacote, e não privado, para o teste do histórico gravado antes
   * do marcador responder falso.
   */
  boolean pauseGatesOn() {
    return Workflow.getVersion(PAUSE_GATES, Workflow.DEFAULT_VERSION,
        WITH_PAUSE_GATES) >= WITH_PAUSE_GATES;
  }

  /**
   * Aplica o sinal à espera dele, também na pausa (o que ele abriria fica no
   * portão); no histórico anterior ao {@link #PAUSE_GATES}, a pausa retém o
   * sinal para a retomada. O sinal que a espera não aceita mais, porque outro
   * passo que veio antes a fechou, sai como recusa.
   */
  private void deliver(SignalInput signal) {
    if (paused && !pauseGatesOn()) {
      held.add(signal);
      return;
    }
    signalled.remove(signal.activationId());
    Dispatched sent = dispatched.get(signal.activationId());
    InterpreterResult result = sent == null
        ? null
        : interpreter.apply(plan, state, new RunEvent.MessageReceived(
            sent.step().step(), sent.step().token()));
    if (result instanceof InterpreterResult.Accepted accepted) {
      advance(accepted, signal.deliveryId(), null);
      return;
    }
    reject(signal, SignalInput.ACTIVATION_NOT_WAITING);
  }

  /**
   * A etapa espera um sinal com esse evento e ainda não tem outro a caminho;
   * sem evento no desenho, qualquer evento serve.
   */
  private boolean awaitsSignal(SignalInput signal) {
    Dispatched sent = dispatched.get(signal.activationId());
    if (sent == null || sent.kind() != Wait.SIGNAL
        || signalled.contains(signal.activationId())) {
      return false;
    }
    String awaited = sent.step().eventName();
    return awaited == null || awaited.equals(signal.eventName());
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
    if (!DecisionInput.RAISE.equals(decision.action())) {
      remember(decision.step());
    }
    advance((InterpreterResult.Accepted) result, decision.eventId(),
        decision);
  }

  /**
   * Guarda a etapa que uma pessoa concluiu, na ordem em que concluiu, quando
   * ela tem o que desfazer (ADR 0043).
   */
  private void remember(String step) {
    RunStep drawn = plan.stepAt(step).orElseThrow();
    String undo = drawn.compensation();
    if (undo != null) {
      compensable.add(new Compensable(step,
          EffectViews.nameOr(drawn.name(), step), undo,
          drawn.compensationAssignee()));
    }
  }

  /**
   * Desfaz as etapas concluídas que têm o que desfazer (ADR 0043), da última
   * para a primeira e uma de cada vez, como o {@code Saga} sequencial: abre a
   * tarefa de uma, espera a conclusão dela e só então abre a seguinte, na
   * mesma projeção que fecha a anterior. A execução que já tinha terminado,
   * e só esperava os handlers, não compensa.
   */
  private void compensate() {
    if (!isRunning() || compensable.isEmpty() || !compensationOn()) {
      return;
    }
    List<EffectView> views = new ArrayList<>();
    String cause = input.runId() + COMPENSATING;
    for (int index = compensable.size() - 1; index >= 0; index--) {
      Compensable done = compensable.get(index);
      undoing = COMPENSATION_PREFIX + (++compensations);
      views.add(EffectViews.compensationStarted(undoing, done.step(),
          done.stepName(), done.undo(), done.undoer(), input.cardAssignee()));
      project(views, cause, StepStatesView.of(plan, state));
      cause = awaitCompensation(undoing).eventId();
      undone.add(undoing);
      views = new ArrayList<>(List.of(
          new EffectView.CompensationCompleted(undoing, done.step())));
    }
    undoing = null;
    project(views, cause, StepStatesView.of(plan, state));
  }

  private static boolean compensationOn() {
    return Workflow.getVersion(COMPENSATION, Workflow.DEFAULT_VERSION,
        WITH_COMPENSATION) >= WITH_COMPENSATION;
  }

  /** Espera a decisão da compensação aberta e a tira da fila. */
  private DecisionInput awaitCompensation(String activation) {
    Workflow.await(() -> compensationDecision(activation) != null);
    Decided decided = compensationDecision(activation);
    queue.remove(decided);
    return decided.decision();
  }

  private Decided compensationDecision(String activation) {
    for (Pending waiting : queue) {
      if (waiting instanceof Decided decided
          && activation.equals(decided.decision().activationId())) {
        return decided;
      }
    }
    return null;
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
   * Projeta os efeitos na ordem, com o estado de cada etapa de agora: no
   * marco ligado, até ele, estacionando o resto ({@link #settle}; o histórico
   * anterior espera ali mesmo); com o portão fechado, só as etapas fechadas,
   * retendo os efeitos até a retomada ({@link #releaseGate}).
   */
  private void projectEffects(List<EffectView> start, String cause,
      List<RunEffect> effects) {
    StepStatesView steps = StepStatesView.of(plan, state);
    if (!effects.isEmpty() && gating()) {
      gate.add(new Gated(List.copyOf(effects)));
      project(start, cause, steps);
      return;
    }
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
              reached.step(),
              EffectViews.nameOr(reached.name(), reached.step()),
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

  /** A espera mais antiga do marco que ainda espera o {@code board}. */
  private Parked oldestParked(String milestone) {
    for (Parked waiting : parked) {
      if (waiting.milestone().equals(milestone) && !inIncident(waiting)) {
        return waiting;
      }
    }
    return null;
  }

  /**
   * Se o encerramento da execução está no resto estacionado (o marco no
   * Fim) ou no portão (o prazo que levou ao Fim na pausa): o laço segue até
   * a resposta ou a retomada, para projetá-lo.
   */
  private boolean closingParked() {
    for (Parked waiting : parked) {
      if (finishes(waiting.rest())) {
        return true;
      }
    }
    for (Gated retained : gate) {
      if (finishes(retained.rest())) {
        return true;
      }
    }
    return false;
  }

  private static boolean finishes(List<RunEffect> effects) {
    for (RunEffect effect : effects) {
      if (effect instanceof RunEffect.ProcessFinished) {
        return true;
      }
    }
    return false;
  }

  /**
   * O sinal que esperava na fila ou retido na pausa quando a execução foi
   * encerrada, por outro caminho ou pelo cancelamento, sai como recusa da
   * execução encerrada: o encerramento já fechou a espera.
   */
  private void rejectPendingSignals() {
    List<SignalInput> pending = new ArrayList<>(held);
    for (Pending waiting : queue) {
      if (waiting instanceof Signaled(var signal)) {
        pending.add(signal);
      }
    }
    held.clear();
    queue.removeIf(Signaled.class::isInstance);
    for (SignalInput signal : pending) {
      reject(signal, SignalInput.RUN_CLOSED);
    }
  }

  private void reject(SignalInput signal, String reason) {
    activities.rejectSignal(new SignalRejection(input.workspaceId(),
        input.runId(), signal.activationId(), signal.eventName(),
        signal.signalId(), reason, signal.deliveryId(),
        input.correlationId()));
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
    if (step.waiting() == RunStep.Waiting.CHILD) {
      return startChild(step);
    }
    Instant timerDue = timerDueAt(step);
    if (timerDue != null) {
      dispatched.put(step.token(), new Dispatched(step, timerDue, Wait.TIMER));
      return EffectViews.timerStarted(step, timerDue);
    }
    if (waitsForSignal(step)) {
      Instant signalDue = EffectViews.dueAt(now(), step.times().deadline());
      dispatched.put(step.token(),
          new Dispatched(step, signalDue, Wait.SIGNAL));
      return EffectViews.signalWaitStarted(step, signalDue);
    }
    Instant dueAt = EffectViews.dueAt(now(), step.times().dueIn());
    dispatched.put(step.token(), new Dispatched(step, dueAt, Wait.TASK));
    if (reassigned.containsKey(step.token())) {
      return EffectViews.reopened(step, reassigned.remove(step.token()),
          dueAt);
    }
    return EffectViews.opened(step, input.cardAssignee(), dueAt);
  }

  /**
   * Inicia a execução filha da etapa (ADR 0043): grava a filha pela
   * atividade, antes de qualquer projeção que a cite, e inicia o workflow
   * filho no próprio escopo de cancelamento, com as opções da política do
   * bloco; o fim dela entra na fila da mãe.
   */
  private EffectView startChild(RunOpenStep step) {
    RunStep drawn = plan.stepAt(step.step()).orElseThrow();
    CalledProcess called = drawn.child();
    CancelPropagation policy = drawn.cancelPropagation();
    String childRunId = RunId.childOf(new RunId(input.runId()),
        new ActivationId(step.token())).value();
    activities.recordChild(new ChildRecord(input.workspaceId(),
        input.runId(), step.token(), childRunId, called.definitionId(),
        called.version(), childRunId + CHILD_RECORDED,
        input.correlationId()));
    RunWorkflow stub = Workflow.newChildWorkflowStub(RunWorkflow.class,
        childOptions(childRunId, policy));
    RunInput childInput = new RunInput(input.workspaceId(), childRunId,
        called.definitionId(), called.version(), List.of(),
        childRunId + CHILD_STARTED, input.correlationId(),
        input.cardAssignee(), input.levels() + 1);
    List<Promise<RunView>> started = new ArrayList<>(1);
    CancellationScope scope = Workflow.newCancellationScope(
        () -> started.add(Async.function(stub::run, childInput)));
    scope.run();
    Promise<RunView> result = started.get(0);
    String activation = step.token();
    result.handle((view, failure) -> queue
        .add(new ChildEnded(activation, view, failure)));
    children.put(activation, new OpenChild(activation, childRunId, step,
        policy, scope, result, stub));
    return new EffectView.ChildStarted(activation, step.step(),
        EffectViews.nameOr(step.name(), step.step()), childRunId,
        called.definitionId(), called.version());
  }

  /**
   * As opções do workflow filho pela política do bloco (ADR 0043): cancelar
   * junto pede o cancelamento e espera a filha fechar; deixar terminar a
   * abandona.
   */
  private ChildWorkflowOptions childOptions(String childRunId,
      CancelPropagation policy) {
    boolean cancels = policy == CancelPropagation.CANCEL;
    return ChildWorkflowOptions.newBuilder().setWorkflowId(childRunId)
        .setWorkflowIdReusePolicy(
            WorkflowIdReusePolicy.WORKFLOW_ID_REUSE_POLICY_REJECT_DUPLICATE)
        .setParentClosePolicy(cancels
            ? ParentClosePolicy.PARENT_CLOSE_POLICY_REQUEST_CANCEL
            : ParentClosePolicy.PARENT_CLOSE_POLICY_ABANDON)
        .setCancellationType(cancels
            ? ChildWorkflowCancellationType.WAIT_CANCELLATION_COMPLETED
            : ChildWorkflowCancellationType.ABANDON)
        .setTypedSearchAttributes(SearchAttributes.newBuilder()
            .set(WORKSPACE, input.workspaceId()).build())
        .build();
  }

  /**
   * A filha fechou: concluída, a etapa segue com as saídas calculadas do que
   * ela oferece; com falha ou cancelada, abre o incidente {@code child-failed}
   * na mesma ativação. A filha que a mãe já tinha largado (a etapa saiu por
   * outro caminho) não muda nada.
   */
  private void childEnded(ChildEnded ended) {
    OpenChild child = children.remove(ended.activation());
    if (child == null) {
      log.info("Filha encerrada depois de a etapa sair; nada muda run={}"
          + " ativação={}", input.runId(), ended.activation());
      return;
    }
    pausedChildren.remove(child.childRunId());
    String closing = closingOf(ended.view(), ended.failure());
    String cause = input.runId() + CHILD_CLOSED + child.activation();
    EffectView closed = new EffectView.ChildClosed(child.activation(),
        child.childRunId(), closing);
    if (RunView.COMPLETED.equals(closing)) {
      RunOpenStep step = child.step();
      InterpreterResult.Accepted accepted = (InterpreterResult.Accepted) interpreter
          .apply(plan, state, new RunEvent.ChildFinished(step.step(),
              step.token(), ended.view().offered()));
      state = accepted.state();
      List<EffectView> start = new ArrayList<>();
      start.add(closed);
      start.addAll(closedSteps(accepted, null));
      projectEffects(start, cause, accepted.effects());
    } else {
      openChildIncident(child, closed, cause);
    }
    reportPauseAtSafePoint();
  }

  /** O incidente da filha que falhou ou foi cancelada (ADR 0043). */
  private void openChildIncident(OpenChild child, EffectView closed,
      String cause) {
    String id = INCIDENT_PREFIX + (++incidentCount);
    openIncidents.put(id, new OpenIncident(id, Incident.Cause.CHILD_FAILED,
        child.step(), null));
    project(List.of(closed, EffectViews.childIncident(child.step(), id)),
        cause, StepStatesView.of(plan, state));
  }

  /**
   * Como a filha fechou: concluída, com a visão de concluída; cancelada,
   * quando o workflow filho terminou cancelado; com falha, nos demais casos
   * (a visão de falha, como a versão que falta, ou a falha do workflow).
   */
  private static String closingOf(RunView view, RuntimeException failure) {
    if (failure == null) {
      return RunView.COMPLETED.equals(view.status())
          ? RunView.COMPLETED
          : EngineResult.FAILED;
    }
    Throwable reason = failure instanceof ChildWorkflowFailure wrapped
        ? wrapped.getCause()
        : failure;
    return reason instanceof CanceledFailure
        ? EngineResult.CANCELLED
        : EngineResult.FAILED;
  }

  /**
   * No cancelamento da mãe (ADR 0043): espera o fim de cada filha (a de
   * {@code cancel} fecha cancelada; a de {@code let-finish} é largada na
   * hora) e projeta o fim das que fecharam junto, antes de a mãe gravar o
   * cancelamento.
   */
  private void closeChildrenOnCancel() {
    if (children.isEmpty()) {
      return;
    }
    Workflow.await(this::childrenSettled);
    List<EffectView> closed = new ArrayList<>();
    for (OpenChild child : children.values()) {
      if (child.policy() == CancelPropagation.CANCEL) {
        RuntimeException childFailure = child.result().getFailure();
        RunView view = childFailure == null ? child.result().get() : null;
        closed.add(new EffectView.ChildClosed(child.activation(),
            child.childRunId(), closingOf(view, childFailure)));
      }
    }
    children.clear();
    project(closed, input.runId() + CHILDREN_CANCELLED,
        StepStatesView.of(plan, state));
  }

  private boolean childrenSettled() {
    for (OpenChild child : children.values()) {
      if (!child.result().isCompleted()) {
        return false;
      }
    }
    return true;
  }

  /**
   * As filhas cuja etapa o passo tirou sem o fim delas (ADR 0043): a de
   * {@code cancel} é cancelada, a de {@code let-finish} segue sozinha, e a
   * espera sai da mãe, a não ser no passo que encerra a execução.
   */
  private List<EffectView> withdrawnChildren(Set<String> alive,
      boolean ending, List<RunEffect> effects) {
    List<EffectView> withdrawn = new ArrayList<>();
    for (OpenChild child : List.copyOf(children.values())) {
      if (alive.contains(child.activation())) {
        continue;
      }
      children.remove(child.activation());
      pausedChildren.remove(child.childRunId());
      if (child.policy() == CancelPropagation.CANCEL) {
        child.scope().cancel();
      }
      if (!ending) {
        RunOpenStep step = child.step();
        withdrawn.add(new EffectView.StepWithdrawn(child.activation(),
            step.step(), EffectViews.nameOr(step.name(), step.step()),
            withdrawalOf(effects)));
      }
    }
    return withdrawn;
  }

  /**
   * A espera por evento espera o sinal, sem tarefa, na semântica a partir da
   * 2; na semântica 1 e no histórico anterior ao {@link #SIGNALS}, ela abre
   * como tarefa.
   */
  private boolean waitsForSignal(RunOpenStep step) {
    return step.waiting() == RunStep.Waiting.MESSAGE
        && plan.semantics().eventWaitsForSignal() && signalsOn();
  }

  private static boolean signalsOn() {
    return Workflow.getVersion(SIGNALS, Workflow.DEFAULT_VERSION,
        WITH_SIGNALS) >= WITH_SIGNALS;
  }

  /**
   * O instante em que vence o temporizador que espera o relógio, ou
   * {@code null} quando a etapa abre como tarefa: outra etapa, a semântica 1
   * ou o histórico anterior ao {@link #REAL_TIMERS}.
   *
   * <p>
   * NOTE: o temporizador sem duração nem data válidas, que a publicação não
   * deixa passar, abre como tarefa de pessoa, para não esperar para sempre.
   */
  private Instant timerDueAt(RunOpenStep step) {
    boolean waitsByItself = step.waiting() == RunStep.Waiting.TIME
        && plan.semantics().timerWaitsByItself();
    if (!waitsByItself || !realTimersOn()) {
      return null;
    }
    return EffectViews.timerDueAt(now(), step.times());
  }

  private static boolean realTimersOn() {
    return Workflow.getVersion(REAL_TIMERS, Workflow.DEFAULT_VERSION,
        WITH_REAL_TIMERS) >= WITH_REAL_TIMERS;
  }

  /**
   * As etapas abertas que o passo resolveu: a ficha que deixou a etapa não
   * volta. A da decisão leva as saídas tomadas (ou a exceção acionada); as
   * outras saíram sem a decisão da pessoa, e o {@code task} é avisado
   * ({@code task.withdrawn.v1}), a não ser no passo que encerra a execução,
   * em que o {@code run.closed.v1} já fecha as tarefas. A etapa vencida sai
   * sempre como vencida ({@code expired}), também nesse passo, para o
   * {@code task} fechar a tarefa como vencida; o temporizador vencido sai
   * como a decisão da própria ativação, sem saídas, e a espera por sinal
   * resolvida pelo sinal ou pelo prazo, como a decisão da própria ativação,
   * com a saída tomada.
   */
  private List<EffectView> closedSteps(InterpreterResult.Accepted accepted,
      DecisionInput decision) {
    Set<String> alive = aliveTokens(accepted.state());
    boolean ending = accepted.state().status() != RunState.Status.RUNNING;
    List<EffectView> closed = new ArrayList<>();
    List<String> gone = new ArrayList<>();
    for (Dispatched sent : dispatched.values()) {
      if (!alive.contains(sent.step().token())) {
        gone.add(sent.step().token());
        closed.add(closedView(sent, accepted.effects(), decision, ending));
      }
    }
    for (String token : gone) {
      dispatched.remove(token);
    }
    closed.addAll(withdrawnIncidents(alive, ending, accepted.effects()));
    closed.addAll(withdrawnChildren(alive, ending, accepted.effects()));
    return closed;
  }

  private static Set<String> aliveTokens(RunState state) {
    Set<String> alive = new HashSet<>();
    for (RunToken token : state.tokens()) {
      alive.add(token.id());
    }
    return alive;
  }

  /**
   * O que a etapa despachada que o passo resolveu vira na projeção: a espera
   * por sinal resolvida e o temporizador vencido, como a decisão da própria
   * ativação; a etapa da decisão (ou a de qualquer etapa no passo que encerra
   * a execução), como a decisão tomada; as demais, como retiradas.
   */
  private static EffectView closedView(Dispatched sent,
      List<RunEffect> effects, DecisionInput decision, boolean ending) {
    RunOpenStep step = sent.step();
    String name = EffectViews.nameOr(step.name(), step.step());
    String withdrawal = withdrawalOf(step, effects);
    boolean decided = decision != null
        && step.token().equals(decision.activationId());
    boolean expired = EXPIRED.equals(withdrawal);
    RunEffect.StepResolved resolved = sent.kind() == Wait.SIGNAL
        ? resolutionOf(step, effects)
        : null;
    if (resolved != null) {
      return new EffectView.DecisionTaken(step.token(), step.step(), name,
          exitIds(resolved.exits()));
    }
    if (sent.kind() == Wait.TIMER && expired) {
      return new EffectView.DecisionTaken(step.token(), step.step(), name,
          List.of());
    }
    if (!expired && (decided || ending)) {
      return new EffectView.DecisionTaken(step.token(), step.step(), name,
          decided ? takenBy(decision) : List.of());
    }
    return new EffectView.StepWithdrawn(step.token(), step.step(), name,
        withdrawal);
  }

  /**
   * Os incidentes de tarefa cuja ficha o passo tirou da etapa, sem resolução:
   * saem do workflow e, a não ser no passo que encerra a execução (em que o
   * {@code run.closed.v1} já os fecha), são projetados como retirados.
   */
  private List<EffectView> withdrawnIncidents(Set<String> alive,
      boolean ending, List<RunEffect> effects) {
    List<EffectView> withdrawn = new ArrayList<>();
    for (OpenIncident open : List.copyOf(openIncidents.values())) {
      if (open.step() == null || alive.contains(open.step().token())) {
        continue;
      }
      openIncidents.remove(open.id());
      if (!ending) {
        withdrawn.add(new EffectView.IncidentWithdrawn(open.step().token(),
            open.id(), withdrawalOf(effects)));
      }
    }
    return withdrawn;
  }

  /**
   * A resolução da espera por sinal no passo: pelo sinal ou pelo prazo dela;
   * {@code null} quando ela saiu por outro motivo.
   */
  private static RunEffect.StepResolved resolutionOf(RunOpenStep step,
      List<RunEffect> effects) {
    for (RunEffect effect : effects) {
      if (effect instanceof RunEffect.StepResolved found
          && found.step().equals(step.step())
          && found.by() != RunEffect.ResolvedBy.PERSON) {
        return found;
      }
    }
    return null;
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
    for (RunOpenStep step : interpreter.openSteps(plan, state)) {
      if (step.resolution() != null) {
        open.put(step.token(), step);
      }
    }
    return open;
  }

  private List<String> openSteps() {
    List<String> steps = new ArrayList<>();
    for (RunOpenStep step : interpreter.openSteps(plan, state)) {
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
