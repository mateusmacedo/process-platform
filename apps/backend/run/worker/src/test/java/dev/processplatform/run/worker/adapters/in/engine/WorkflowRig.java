package dev.processplatform.run.worker.adapters.in.engine;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import dev.processplatform.process.document.GraphDocument;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Semantics;
import io.temporal.api.enums.v1.IndexedValueType;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import io.temporal.client.WorkflowStub;
import io.temporal.testing.TestEnvironmentOptions;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import io.temporal.worker.WorkerFactoryOptions;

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
    environment = TestWorkflowEnvironment.newInstance(TestEnvironmentOptions
        .newBuilder().setWorkerFactoryOptions(WorkerFactoryOptions.newBuilder()
            .setWorkerInterceptors(new CorrelatedLines()).build())
        .build());
    environment.registerSearchAttribute("workspaceId",
        IndexedValueType.INDEXED_VALUE_TYPE_KEYWORD);
    activities = new FakeActivities(documents,
        environment.getWorkflowClient().newActivityCompletionClient());
    Worker worker = environment.newWorker(QUEUE);
    if (pauseGates) {
      worker.registerWorkflowImplementationTypes(InterpreterWorkflow.class);
    } else {
      worker.registerWorkflowImplementationFactory(RunWorkflow.class,
          PauseBeforeGates::new);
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
    String folder = System.getenv("RECORD_HISTORIES");
    if (folder == null || folder.isBlank()) {
      return;
    }
    String history = client().fetchHistory(runId).toJson(true);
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
