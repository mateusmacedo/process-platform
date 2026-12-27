package dev.processplatform.run.worker.adapters.in.engine;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import dev.processplatform.run.core.domain.model.StartSamples;
import dev.processplatform.run.worker.adapters.out.engine.WorkflowTracing;
import io.temporal.api.enums.v1.IndexedValueType;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowClientOptions;
import io.temporal.client.WorkflowOptions;
import io.temporal.client.WorkflowStub;
import io.temporal.common.interceptors.WorkerInterceptor;
import io.temporal.testing.TestEnvironmentOptions;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import io.temporal.worker.WorkerFactoryOptions;

/**
 * O agendamento de um Início por tempo no servidor em memória do Temporal, com
 * o disparo falso e as chaves de correlação nas linhas, como na aplicação.
 */
public final class TimerStartRig implements AutoCloseable {

  /** O id do agendamento do Início {@code t} do vínculo das amostras. */
  public static final String ID = "start-timer#w-1#b-1#k-buy#t";

  private final TestWorkflowEnvironment environment;
  private final FakeTimerStarts starts;

  /** O servidor com o relógio na ativação do vínculo das amostras. */
  public TimerStartRig() {
    this(StartSamples.ACTIVATED);
  }

  /** O servidor com o relógio no instante dado. */
  public TimerStartRig(Instant now) {
    this(now, new FakeTimerStarts());
  }

  private TimerStartRig(Instant now, FakeTimerStarts starts) {
    this(environmentAt(now, new CorrelatedLines()), starts, starts);
  }

  private TimerStartRig(TestEnvironmentOptions.Builder options,
      FakeTimerStarts starts, TimerStartActivities activities) {
    this.starts = starts;
    environment = TestWorkflowEnvironment.newInstance(options.build());
    environment.registerSearchAttribute("workspaceId",
        IndexedValueType.INDEXED_VALUE_TYPE_KEYWORD);
    Worker worker = environment.newWorker(WorkflowRig.QUEUE);
    worker.registerWorkflowImplementationTypes(StartTimer.class);
    worker.registerActivitiesImplementations(activities);
    environment.start();
  }

  private static TestEnvironmentOptions.Builder environmentAt(Instant now,
      WorkerInterceptor... interceptors) {
    return TestEnvironmentOptions.newBuilder().setInitialTime(now)
        .setWorkerFactoryOptions(WorkerFactoryOptions.newBuilder()
            .setWorkerInterceptors(interceptors).build());
  }

  /** O servidor com os traces da aplicação e o disparo dado. */
  static TimerStartRig traced(WorkflowTracing tracing,
      TimerStartActivities activities) {
    return new TimerStartRig(
        environmentAt(StartSamples.ACTIVATED, tracing.workerInterceptors()[0],
            new CorrelatedLines())
            .setWorkflowClientOptions(WorkflowClientOptions.newBuilder()
                .setInterceptors(tracing.clientInterceptors()).build()),
        new FakeTimerStarts(), activities);
  }

  void schedule(TimerStartInput input) {
    TimerStartWorkflow workflow = client().newWorkflowStub(
        TimerStartWorkflow.class, WorkflowOptions.newBuilder()
            .setWorkflowId(ID).setTaskQueue(WorkflowRig.QUEUE).build());
    WorkflowClient.start(workflow::schedule, input);
  }

  /**
   * O agendamento pelo id, como a aplicação o chama: o stub que o começou guarda
   * o primeiro histórico, que cada disparo fecha.
   */
  TimerStartWorkflow current() {
    return client().newWorkflowStub(TimerStartWorkflow.class, ID);
  }

  /** O histórico em curso do agendamento. */
  String history() {
    return stub().describe().getExecution().getRunId();
  }

  /** Passa o tempo, com os disparos que vencerem nele. */
  public void sleep(Duration time) {
    environment.sleep(time);
  }

  /** Espera o agendamento acabar. */
  public void awaitEnd() {
    stub().getResult(Void.class);
  }

  public WorkflowStub stub() {
    return client().newUntypedWorkflowStub(ID);
  }

  public WorkflowClient client() {
    return environment.getWorkflowClient();
  }

  /** O instante e a versão do vínculo de cada disparo pedido, na ordem. */
  public List<String> fired() {
    return starts.asked().stream()
        .map(input -> input.correlationId() + " v" + input.bindingVersion())
        .toList();
  }

  FakeTimerStarts starts() {
    return starts;
  }

  @Override
  public void close() {
    environment.close();
  }
}
