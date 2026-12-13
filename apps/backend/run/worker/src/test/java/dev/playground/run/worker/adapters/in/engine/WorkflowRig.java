package dev.playground.run.worker.adapters.in.engine;

import dev.playground.process.document.GraphDocument;
import dev.playground.process.graph.domain.model.Graph;
import io.temporal.api.enums.v1.IndexedValueType;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import io.temporal.client.WorkflowStub;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * O workflow interpretador no servidor em memória do Temporal, com as
 * atividades falsas, para os testes do workflow e do adaptador do motor.
 */
public final class WorkflowRig implements AutoCloseable {

  public static final String QUEUE = "run-worker";
  public static final String WORKSPACE = "w-1";
  public static final String CAUSE = "evt-start";
  public static final String CORRELATION = "corr-1";

  private final TestWorkflowEnvironment environment;
  private final FakeActivities activities;

  public WorkflowRig(VersionDocuments documents) {
    environment = TestWorkflowEnvironment.newInstance();
    environment.registerSearchAttribute("workspaceId",
        IndexedValueType.INDEXED_VALUE_TYPE_KEYWORD);
    activities = new FakeActivities(documents);
    Worker worker = environment.newWorker(QUEUE);
    worker.registerWorkflowImplementationTypes(InterpreterWorkflow.class);
    worker.registerActivitiesImplementations(activities);
    environment.start();
  }

  public static WorkflowRig of(Graph graph) {
    return new WorkflowRig(new VersionDocuments(document(graph), List.of()));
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
        CORRELATION, cardAssignee);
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
}
