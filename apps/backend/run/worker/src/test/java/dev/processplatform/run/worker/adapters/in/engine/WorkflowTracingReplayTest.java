package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static dev.processplatform.run.worker.adapters.in.engine.WorkflowRig.QUEUE;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.CalledProcess;
import dev.processplatform.process.graph.domain.model.EscalationGraphs;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.Ports;
import dev.processplatform.process.graph.domain.model.RunGraphs;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.run.core.domain.model.SignalBroadcast;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.SignalWaitStarted;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepOpened;
import dev.processplatform.run.worker.adapters.out.engine.WorkflowTracing;
import dev.processplatform.tracing.fixtures.RecordedSpans;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.context.Scope;
import io.opentelemetry.sdk.OpenTelemetrySdk;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.temporal.api.common.v1.Payload;
import io.temporal.api.enums.v1.IndexedValueType;
import io.temporal.api.history.v1.HistoryEvent;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowClientOptions;
import io.temporal.client.WorkflowOptions;
import io.temporal.common.WorkflowExecutionHistory;
import io.temporal.testing.TestEnvironmentOptions;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.testing.WorkflowReplayer;
import io.temporal.worker.Worker;
import io.temporal.worker.WorkerFactoryOptions;

/**
 * Os traces do interpretador contra o replay: o mesmo histórico, repetido com e
 * sem os interceptors, não muda o determinismo nem repete span.
 */
class WorkflowTracingReplayTest {

  // WHY: as flags ficam de fora, porque o SDK decide o bit de id aleatório.
  private static final Pattern TRACE_HEADER = Pattern.compile(
      "\\{\"traceparent\":\"00-(?<trace>[0-9a-f]{32})-(?<span>[0-9a-f]{16})"
          + "-[0-9a-f]{2}\"\\}");

  private static final List<String> HISTORIES = List.of("person-steps",
      "gateways", "exception-subprocess", "milestone-blocking",
      "milestone-parking", "loops", "for-each", "real-timers", "signals",
      "pause-gates", "incidents", "child-runs", "compensation",
      "activities", "errors", "escalations", "signal-broadcast", "messages",
      "correlation", "correlation-context", "decision-left-queued",
      "decision-rejections", "ad-hoc-activity", "projection-batches",
      "candidate-directory", "script", "script-incident",
      "task-repetition",
      "boundaries", "boundary-timers",
      "boundary-errors", "boundary-messages", "boundary-cycles",
      "history-renewal", "intermediate-messages", "intermediate-timers",
      "terminate", "end-results", "start-points", "event-gateway",
      "call-inputs", "start-timer");

  private static final String EVENT = "pago";

  private final RecordedSpans recorded = new RecordedSpans();
  private final SdkTracerProvider provider = SdkTracerProvider.builder()
      .addSpanProcessor(recorded).build();
  private final WorkflowTracing tracing = new WorkflowTracing(
      OpenTelemetrySdk.builder().setTracerProvider(provider).build(), false);

  @AfterEach
  void closeTracing() {
    provider.close();
  }

  private TestWorkflowEnvironment traced() {
    return TestWorkflowEnvironment.newInstance(TestEnvironmentOptions
        .newBuilder()
        .setWorkflowClientOptions(WorkflowClientOptions.newBuilder()
            .setInterceptors(tracing.clientInterceptors()).build())
        .setWorkerFactoryOptions(WorkerFactoryOptions.newBuilder()
            .setWorkerInterceptors(tracing.workerInterceptors()[0],
                new CorrelatedLines())
            .build())
        .build());
  }

  private static Worker interpreter(TestWorkflowEnvironment environment) {
    Worker worker = environment.newWorker(QUEUE);
    worker.registerWorkflowImplementationTypes(InterpreterWorkflow.class);
    return worker;
  }

  private static FakeActivities started(TestWorkflowEnvironment environment,
      VersionDocuments documents) {
    return started(environment, interpreter(environment), documents);
  }

  private static FakeActivities started(TestWorkflowEnvironment environment,
      Worker worker, VersionDocuments documents) {
    environment.registerSearchAttribute("workspaceId",
        IndexedValueType.INDEXED_VALUE_TYPE_KEYWORD);
    FakeActivities activities = new FakeActivities(documents,
        environment.getWorkflowClient().newActivityCompletionClient());
    worker.registerActivitiesImplementations(activities);
    environment.start();
    return activities;
  }

  private static RunWorkflow start(TestWorkflowEnvironment environment,
      String runId) {
    RunWorkflow workflow = environment.getWorkflowClient().newWorkflowStub(
        RunWorkflow.class, WorkflowOptions.newBuilder().setWorkflowId(runId)
            .setTaskQueue(QUEUE).build());
    WorkflowClient.start(workflow::run,
        WorkflowRig.input(runId, List.of()));
    return workflow;
  }

  private static void awaitEnd(TestWorkflowEnvironment environment,
      String runId) throws TimeoutException {
    environment.getWorkflowClient().newUntypedWorkflowStub(runId)
        .getResult(10, TimeUnit.SECONDS, RunView.class);
  }

  private static Graph waitFlow() {
    Node paid = node("w", NodeKind.WAIT_EVENT)
        .with(NodeField.EVENT_NAME, EVENT)
        .with(NodeField.DEADLINE, RunGraphs.hours(2));
    return graph(
        List.of(node("s", NodeKind.START), paid, task("after"),
            task("late"), end("e")),
        List.of(link("s", "w"), link("w", Ports.RECEIVED, "after"),
            link("w", Ports.EXPIRED, "late"), link("after", "e"),
            link("late", "e")));
  }

  private WorkflowExecutionHistory signalledRun(
      TestWorkflowEnvironment environment) throws TimeoutException {
    FakeActivities activities = started(environment, new VersionDocuments(
        WorkflowRig.document(waitFlow()), List.of(),
        Semantics.CURRENT.number()));
    Span root = provider.get("test").spanBuilder("root").startSpan();
    try (Scope ignored = root.makeCurrent()) {
      RunWorkflow workflow = start(environment, "r-1");
      SignalWaitStarted wait = assertInstanceOf(SignalWaitStarted.class,
          activities.nextProjection().effects().get(0));
      workflow.milestoneAnswered(
          new MilestoneAnswer("evt-m1", "nenhum", "applied", null, null));
      workflow.signalBroadcast(
          new SignalBroadcast("evt-b1", "nenhum", Map.of()));
      workflow.signal(
          new SignalInput("k-1", "evt-s1", wait.activation(), EVENT));
      StepOpened next = assertInstanceOf(StepOpened.class,
          activities.nextProjection().effects().get(1));
      workflow.decide(InterpreterWorkflowTest.complete("e-1",
          next.activation(), "after"));
      awaitEnd(environment, "r-1");
    } finally {
      root.end();
    }
    return environment.getWorkflowClient().fetchHistory("r-1");
  }

  @Test
  void replaysTheRecordedHistoriesWithTheInterceptorsAndOpensNoSpan() {
    try (TestWorkflowEnvironment environment = traced()) {
      Worker worker = interpreter(environment);
      worker.registerWorkflowImplementationTypes(StartTimer.class);
      for (String history : HISTORIES) {
        assertDoesNotThrow(() -> WorkflowReplayer
            .replayWorkflowExecutionFromResource(
                "histories/" + history + ".json", worker),
            history);
      }
    }
    assertEquals(List.of(), recorded.all());
  }

  @Test
  void aReplayOfATracedRunRepeatsNoSpanWithOrWithoutTheInterceptors()
      throws TimeoutException {
    WorkflowExecutionHistory history;
    try (TestWorkflowEnvironment environment = traced()) {
      history = signalledRun(environment);
    }
    List<SpanData> spans = recorded.all();
    String trace = spans.stream()
        .filter(span -> span.getName().equals("root")).findFirst()
        .orElseThrow().getTraceId();

    try (TestWorkflowEnvironment environment = traced()) {
      Worker worker = interpreter(environment);
      assertDoesNotThrow(
          () -> WorkflowReplayer.replayWorkflowExecution(history, worker));
    }
    try (TestWorkflowEnvironment environment = TestWorkflowEnvironment
        .newInstance()) {
      Worker worker = interpreter(environment);
      assertDoesNotThrow(
          () -> WorkflowReplayer.replayWorkflowExecution(history, worker));
    }

    assertEquals(spans, recorded.all());
    List<String> names = spans.stream().map(SpanData::getName).toList();
    assertTrue(names.contains("StartWorkflow:RunWorkflow"), names.toString());
    assertTrue(names.contains("SignalWorkflow:milestoneAnswered"),
        names.toString());
    assertTrue(names.contains("SignalWorkflow:signalBroadcast"),
        names.toString());
    assertTrue(names.stream().anyMatch(n -> n.startsWith("UpdateWorkflow:")),
        names.toString());
    assertTrue(names.stream().anyMatch(n -> n.startsWith("StartActivity:")),
        names.toString());
    assertTrue(names.stream().anyMatch(n -> n.startsWith("RunActivity:")),
        names.toString());
    assertTrue(names.stream().noneMatch(
        n -> n.startsWith("RunWorkflow:") || n.startsWith("Handle")),
        names.toString());
    for (SpanData span : spans) {
      assertEquals(trace, span.getTraceId(), span.getName());
      SpanData produced = recorded.asProduced(span);
      assertTrue(produced.getAttributes().isEmpty(), produced.toString());
      assertTrue(produced.getEvents().isEmpty(), produced.toString());
      assertTrue(produced.getLinks().isEmpty(), produced.toString());
    }
    Matcher header = TRACE_HEADER
        .matcher(activityHeader(history).getData().toStringUtf8());
    assertTrue(header.matches(), header.toString());
    assertEquals(trace, header.group("trace"));
    assertTrue(spans.stream()
        .anyMatch(span -> span.getSpanId().equals(header.group("span"))
            && span.getName().startsWith("StartActivity:")),
        header.group("span") + " " + names);
    assertEquals("json/plain", activityHeader(history)
        .getMetadataOrThrow("encoding").toStringUtf8());
  }

  private static Payload activityHeader(WorkflowExecutionHistory history) {
    return history.getEvents().stream()
        .filter(HistoryEvent::hasActivityTaskScheduledEventAttributes)
        .findFirst().orElseThrow()
        .getActivityTaskScheduledEventAttributes().getHeader()
        .getFieldsOrThrow("_tracer-data");
  }

  private static RunWorkflow current(TestWorkflowEnvironment environment) {
    return environment.getWorkflowClient().newWorkflowStub(RunWorkflow.class,
        "r-1");
  }

  /**
   * NOTE: o sinal que manda recomeçar e a decisão saem fora do trace do início:
   * só o cabeçalho do recomeço leva esse trace ao histórico seguinte.
   */
  @Test
  void theNextHistoryStaysInTheTraceOfTheStart() throws TimeoutException {
    Span root = provider.get("test").spanBuilder("root").startSpan();
    WorkflowExecutionHistory next;

    try (TestWorkflowEnvironment environment = traced()) {
      Worker worker = environment.newWorker(QUEUE);
      worker.registerWorkflowImplementationFactory(RunWorkflow.class,
          RenewableWorkflow::new);
      FakeActivities activities = started(environment, worker,
          new VersionDocuments(WorkflowRig.document(around(task("t"))),
              List.of(), Semantics.CURRENT.number()));
      try (Scope ignored = root.makeCurrent()) {
        start(environment, "r-1");
      }
      StepOpened opened = opened(activities.nextProjection());
      current(environment).signalBroadcast(new SignalBroadcast("evt-renew",
          RenewableWorkflow.RENEW, Map.of()));
      WorkflowRig.awaitHistories(activities, "r-1", 2);
      current(environment).decide(InterpreterWorkflowTest.complete("e-1",
          opened.activation(), "t"));
      awaitEnd(environment, "r-1");
      next = environment.getWorkflowClient().fetchHistory("r-1");
    } finally {
      root.end();
    }

    String trace = root.getSpanContext().getTraceId();
    Matcher header = TRACE_HEADER
        .matcher(activityHeader(next).getData().toStringUtf8());
    assertTrue(header.matches(), header.toString());
    assertEquals(trace, header.group("trace"));
    List<SpanData> renewals = recorded.all().stream()
        .filter(span -> span.getName()
            .equals("StartContinueAsNewWorkflow:RunWorkflow"))
        .toList();
    assertEquals(List.of(trace),
        renewals.stream().map(SpanData::getTraceId).toList());
  }

  @Test
  void theChildRunStaysInTheTraceOfTheRunThatCallsIt()
      throws TimeoutException {
    Graph paid = around(task("pay"));
    CalledProcess called = new CalledProcess("p-pay", "Pagamento", 3);
    Node subprocess = RunGraphs.subprocess("sp", paid)
        .with(NodeField.CALLED, called);
    Graph mother = graph(
        List.of(node("s", NodeKind.START), subprocess, task("after"),
            end("e")),
        List.of(link("s", "sp"), link("sp", "after"), link("after", "e")));
    int semantics = Semantics.CURRENT.number();
    Span root = provider.get("test").spanBuilder("root").startSpan();

    try (TestWorkflowEnvironment environment = traced();
        Scope ignored = root.makeCurrent()) {
      FakeActivities activities = started(environment, new VersionDocuments(
          WorkflowRig.document(mother), List.of(), semantics));
      activities.version(called.definitionId(), called.version(),
          new VersionDocuments(WorkflowRig.document(paid), List.of(),
              semantics));
      RunWorkflow run = start(environment, "r-1");
      StepOpened pay = opened(activities.nextProjectionOf("r-1.token-1"));
      environment.getWorkflowClient()
          .newWorkflowStub(RunWorkflow.class, "r-1.token-1")
          .decide(InterpreterWorkflowTest.complete("e-pay",
              pay.activation(), "pay"));
      activities.nextProjectionOf("r-1.token-1");
      activities.nextProjectionOf("r-1");
      StepOpened after = opened(activities.nextProjectionOf("r-1"));
      run.decide(InterpreterWorkflowTest.complete("e-after",
          after.activation(), after.step()));
      awaitEnd(environment, "r-1");
    } finally {
      root.end();
    }

    List<SpanData> spans = recorded.all();
    assertTrue(spans.stream().anyMatch(
        span -> span.getName().startsWith("StartChildWorkflow:")),
        spans.toString());
    for (SpanData span : spans) {
      assertEquals(root.getSpanContext().getTraceId(), span.getTraceId(),
          span.getName());
    }
  }

  /**
   * NOTE: o aviso da filha é um sinal de workflow para workflow, que nenhuma
   * outra chamada desta classe exercita.
   */
  @Test
  void theEscalationOfTheChildReachesTheMotherInTheSameTrace()
      throws TimeoutException {
    Graph escalating = graph(
        List.of(node("cs", NodeKind.START), task("pay"),
            EscalationGraphs.throwing("x", NodeKind.THROW_EVENT, "limite"),
            task("ship"), end("ce")),
        List.of(link("cs", "pay"), link("pay", "x"), link("x", "ship"),
            link("ship", "ce")))
        .withDeclarations(EscalationGraphs.declarations());
    CalledProcess called = new CalledProcess("p-pay", "Pagamento", 3);
    Graph mother = EscalationGraphs.guarded(
        RunGraphs.subprocess("sp", escalating).with(NodeField.CALLED, called),
        EscalationGraphs.catching("b", "sp", "limite"));
    int semantics = Semantics.CURRENT.number();
    Span root = provider.get("test").spanBuilder("root").startSpan();

    try (TestWorkflowEnvironment environment = traced();
        Scope ignored = root.makeCurrent()) {
      FakeActivities activities = started(environment, new VersionDocuments(
          WorkflowRig.document(mother), List.of(), semantics));
      activities.version(called.definitionId(), called.version(),
          new VersionDocuments(WorkflowRig.document(escalating), List.of(),
              semantics));
      RunWorkflow run = start(environment, "r-1");
      activities.nextProjectionOf("r-1");
      StepOpened pay = opened(activities.nextProjectionOf("r-1.token-1"));
      environment.getWorkflowClient()
          .newWorkflowStub(RunWorkflow.class, "r-1.token-1")
          .decide(InterpreterWorkflowTest.complete("e-pay",
              pay.activation(), "pay"));
      StepOpened recovery = opened(activities.nextProjectionOf("r-1"));
      run.decide(InterpreterWorkflowTest.complete("e-b",
          recovery.activation(), recovery.step()));
      awaitEnd(environment, "r-1");
    } finally {
      root.end();
    }

    List<SpanData> spans = recorded.all();
    List<SpanData> told = spans.stream().filter(span -> span.getName()
        .equals("SignalExternalWorkflow:childEscalated")).toList();
    assertEquals(1, told.size(), spans.toString());
    assertTrue(recorded.asProduced(told.get(0)).getAttributes().isEmpty(),
        told.toString());
    for (SpanData span : spans) {
      assertEquals(root.getSpanContext().getTraceId(), span.getTraceId(),
          span.getName());
    }
  }

  private static StepOpened opened(Projection projection) {
    return projection.effects().stream()
        .filter(StepOpened.class::isInstance).map(StepOpened.class::cast)
        .findFirst().orElseThrow();
  }
}
