package dev.processplatform.run.worker.adapters.in.engine;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import dev.processplatform.process.document.GraphDocument;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.run.core.domain.model.SignalBroadcast;
import io.temporal.api.enums.v1.IndexedValueType;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import io.temporal.client.WorkflowStub;
import io.temporal.testing.TestEnvironmentOptions;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import io.temporal.worker.WorkerFactoryOptions;
import io.temporal.workflow.Functions.Func;

/**
 * O workflow interpretador no servidor em memória do Temporal, com as
 * atividades falsas e as chaves de correlação nas linhas, como na aplicação,
 * para os testes do workflow e do adaptador do motor.
 */
public final class WorkflowRig implements AutoCloseable {

  public static final String QUEUE = "run-worker";
  public static final String WORKSPACE = "w-1";
  public static final String CAUSE = "evt-start";
  public static final String CORRELATION = "corr-1";

  private static final Duration PAUSE_SEEN_WITHIN = Duration.ofSeconds(10);
  private static final Duration RENEWED_WITHIN = Duration.ofSeconds(10);

  private final TestWorkflowEnvironment environment;
  private final FakeActivities activities;

  public WorkflowRig(VersionDocuments documents) {
    this(documents, true);
  }

  private WorkflowRig(VersionDocuments documents, boolean pauseGates) {
    this(documents, pauseGates, null);
  }

  private WorkflowRig(VersionDocuments documents, boolean pauseGates,
      Object activityWorker) {
    this(documents, workflowOf(pauseGates), activityWorker);
  }

  private static Func<RunWorkflow> workflowOf(boolean pauseGates) {
    return pauseGates ? null : PauseBeforeGates::new;
  }

  /** NOTE: sem {@code workflow}, vale o {@link InterpreterWorkflow} de hoje. */
  private WorkflowRig(VersionDocuments documents, Func<RunWorkflow> workflow,
      Object activityWorker) {
    environment = TestWorkflowEnvironment.newInstance(TestEnvironmentOptions
        .newBuilder().setWorkerFactoryOptions(WorkerFactoryOptions.newBuilder()
            .setWorkerInterceptors(new CorrelatedLines()).build())
        .build());
    environment.registerSearchAttribute("workspaceId",
        IndexedValueType.INDEXED_VALUE_TYPE_KEYWORD);
    activities = new FakeActivities(documents,
        environment.getWorkflowClient().newActivityCompletionClient());
    Worker worker = environment.newWorker(QUEUE);
    if (workflow == null) {
      worker.registerWorkflowImplementationTypes(InterpreterWorkflow.class);
    } else {
      worker.registerWorkflowImplementationFactory(RunWorkflow.class,
          workflow);
    }
    worker.registerActivitiesImplementations(activities);
    if (activityWorker != null) {
      environment.newWorker(RunActivityCalls.ACTIVITY_QUEUE)
          .registerActivitiesImplementations(activityWorker);
    }
    environment.start();
  }

  /**
   * A versão da semântica dada, com as atividades que fazem o papel do
   * worker Go na fila {@code activity-standard} (ADR 0044).
   */
  public static WorkflowRig withActivityWorker(Graph graph,
      Semantics semantics, Object activityWorker) {
    return new WorkflowRig(new VersionDocuments(document(graph), List.of(),
        semantics.number()), true, activityWorker);
  }

  /**
   * A versão de hoje num workflow que recomeça o histórico quando o teste manda
   * ({@link RenewableWorkflow}).
   */
  public static WorkflowRig renewable(Graph graph) {
    return renewable(graph, null);
  }

  /** Como o anterior, com as atividades do worker Go. */
  public static WorkflowRig renewable(Graph graph, Object activityWorker) {
    return running(graph, RenewableWorkflow::new, activityWorker);
  }

  /** A versão de hoje no workflow dado. */
  static WorkflowRig running(Graph graph, Func<RunWorkflow> workflow,
      Object activityWorker) {
    return new WorkflowRig(new VersionDocuments(document(graph), List.of(),
        Semantics.CURRENT.number()), workflow, activityWorker);
  }

  /** A versão publicada antes da semântica, que segue a primeira. */
  public static WorkflowRig of(Graph graph) {
    return new WorkflowRig(
        new VersionDocuments(document(graph), List.of(), null));
  }

  public static WorkflowRig of(Graph graph, Semantics semantics) {
    return new WorkflowRig(new VersionDocuments(document(graph), List.of(),
        semantics.number()));
  }

  /**
   * O workflow como no histórico gravado antes do {@code pause-gates}, em que
   * o marcador falta: a pausa informada no pedido, nada vencendo nela e o
   * sinal retido até a retomada.
   */
  public static WorkflowRig beforePauseGates(Graph graph) {
    return new WorkflowRig(
        new VersionDocuments(document(graph), List.of(), null), false);
  }

  public static WorkflowRig beforePauseGates(Graph graph,
      Semantics semantics) {
    return new WorkflowRig(new VersionDocuments(document(graph), List.of(),
        semantics.number()), false);
  }

  public static String document(Graph graph) {
    return GraphDocument.newDocument(graph).toString();
  }

  public static RunInput input(String runId, List<String> milestones) {
    return input(runId, milestones, null);
  }

  /** A entrada com o responsável do cartão, que pode faltar. */
  public static RunInput input(String runId, List<String> milestones,
      String cardAssignee) {
    return new RunInput(WORKSPACE, runId, "p-buy", 2, milestones, CAUSE,
        CORRELATION, cardAssignee, null);
  }

  /**
   * Espera o workflow tratar os sinais já mandados.
   *
   * <p>
   * WHY: o servidor em memória numera o update pelo agendamento da rodada do
   * workflow. Se a máquina demora a pegar a rodada, o sinal que chegou nesse
   * meio tempo fica com número maior, e o SDK trata antes dele o update mandado
   * depois. A consulta só responde com a rodada que leva o sinal concluída.
   */
  public static void settleSignals(RunWorkflow workflow) {
    workflow.view();
  }

  /** Começa o workflow e devolve o stub tipado, para update, sinal e consulta. */
  public RunWorkflow start(String runId, List<String> milestones) {
    return start(runId, milestones, null);
  }

  /** Começa o workflow de um cartão com o responsável dado, ou sem ele. */
  public RunWorkflow start(String runId, List<String> milestones,
      String cardAssignee) {
    RunWorkflow workflow = client().newWorkflowStub(RunWorkflow.class,
        WorkflowOptions.newBuilder().setWorkflowId(runId).setTaskQueue(QUEUE)
            .build());
    WorkflowClient.start(workflow::run,
        input(runId, milestones, cardAssignee));
    return workflow;
  }

  /**
   * Pede a pausa e espera a consulta do workflow mostrá-la.
   *
   * <p>
   * WHY: a pausa é sinal, e a decisão é update com validador; mandada logo
   * depois do sinal, a decisão pode chegar ao workflow antes dele e ser aceita.
   */
  public static void pauseAndAwait(RunWorkflow workflow) {
    workflow.pause();
    Instant deadline = Instant.now().plus(PAUSE_SEEN_WITHIN);
    while (!workflow.view().paused()) {
      if (Instant.now().isAfter(deadline)) {
        throw new AssertionError(
            "a pausa não apareceu na consulta do workflow");
      }
      Thread.onSpinWait();
    }
  }

  /** Começa a execução com a entrada dada, como a da migração. */
  RunWorkflow start(RunInput input) {
    RunWorkflow workflow = client().newWorkflowStub(RunWorkflow.class,
        WorkflowOptions.newBuilder().setWorkflowId(input.runId())
            .setTaskQueue(QUEUE).build());
    WorkflowClient.start(workflow::run, input);
    return workflow;
  }

  /**
   * A execução pelo {@code workflowId}, como a aplicação a chama. WHY: o stub
   * que a começou guarda o primeiro histórico, que o recomeço fecha.
   */
  RunWorkflow current(String runId) {
    return client().newWorkflowStub(RunWorkflow.class, runId);
  }

  /** Manda recomeçar o histórico e espera o seguinte carregar as versões. */
  void renew(String runId) {
    int histories = activities.loadsOf(runId);
    tell(runId, RenewableWorkflow.RENEW);
    awaitHistories(runId, histories + 1);
  }

  /**
   * Recomeça o histórico e espera o seguinte carregar o estado, para cancelar a
   * execução em seguida.
   *
   * <p>
   * WHY: o servidor de teste recusa a tarefa que cancela uma atividade que
   * acabou de concluir; o do Temporal a aceita. Cancelada logo depois do
   * recomeço, a execução ainda está concluindo a carga das versões.
   */
  void renewAndLoad(String runId) {
    renew(runId);
    loadedView(runId);
  }

  /**
   * A visão da execução depois de o histórico em curso carregar o estado. WHY:
   * a consulta também é atendida enquanto as versões carregam, e aí a visão
   * ainda não tem as etapas.
   */
  RunView loadedView(String runId) {
    Instant deadline = Instant.now().plus(RENEWED_WITHIN);
    RunView view = current(runId).view();
    while (RunView.STARTING.equals(view.status())) {
      if (Instant.now().isAfter(deadline)) {
        throw new AssertionError("o estado não carregou: " + runId);
      }
      view = current(runId).view();
    }
    return view;
  }

  /** Difunde o sinal que ninguém escuta, com um id novo a cada vez. */
  void tell(String runId, String signal) {
    current(runId).signalBroadcast(new SignalBroadcast(
        signal + "-" + System.nanoTime(), signal, Map.of()));
  }

  /** Espera a execução ter carregado as versões em cada um dos históricos. */
  void awaitHistories(String runId, int histories) {
    awaitHistories(activities, runId, histories);
  }

  static void awaitHistories(FakeActivities activities, String runId,
      int histories) {
    Instant deadline = Instant.now().plus(RENEWED_WITHIN);
    while (activities.loadsOf(runId) < histories) {
      if (Instant.now().isAfter(deadline)) {
        throw new AssertionError("o histórico não recomeçou: " + runId);
      }
      Thread.onSpinWait();
    }
  }

  public WorkflowStub stub(String runId) {
    return client().newUntypedWorkflowStub(runId);
  }

  public WorkflowClient client() {
    return environment.getWorkflowClient();
  }

  public TestWorkflowEnvironment environment() {
    return environment;
  }

  /**
   * Grava o histórico do workflow com o nome do cenário na pasta de
   * {@code RECORD_HISTORIES}, para o {@link RecordedHistoriesReplayTest};
   * sem a variável, não grava nada.
   */
  public void recordHistory(String runId, String scenario) {
    recordHistory(client(), runId, scenario);
  }

  /** O mesmo, para o workflow de outro tipo. */
  static void recordHistory(WorkflowClient client, String workflowId,
      String scenario) {
    String folder = System.getenv("RECORD_HISTORIES");
    if (folder == null || folder.isBlank()) {
      return;
    }
    String history = client.fetchHistory(workflowId).toJson(true);
    try {
      Files.writeString(Path.of(folder, scenario + ".json"), history,
          StandardCharsets.UTF_8);
    } catch (IOException unwritable) {
      throw new IllegalStateException(unwritable);
    }
  }

  public FakeActivities activities() {
    return activities;
  }

  @Override
  public void close() {
    environment.close();
  }

  /** O workflow que responde como o replay de um histórico sem o marcador. */
  private static final class PauseBeforeGates extends InterpreterWorkflow {

    @Override
    boolean pauseGatesOn() {
      return false;
    }
  }
}
