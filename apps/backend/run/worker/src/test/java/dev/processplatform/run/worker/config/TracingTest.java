package dev.processplatform.run.worker.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

import org.jboss.logging.Logger;
import org.jboss.logmanager.ExtHandler;
import org.jboss.logmanager.ExtLogRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.MethodOrderer;
import io.quarkus.opentelemetry.OpenTelemetryDestroyer;
import io.quarkus.arc.ClientProxy;
import io.opentelemetry.sdk.OpenTelemetrySdk;

import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.BindingRef;
import dev.processplatform.run.core.domain.model.BoardId;
import dev.processplatform.run.core.domain.model.CardId;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.PublishedVersion;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.StartRequest;
import dev.processplatform.run.core.domain.model.Trigger;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.worker.adapters.out.engine.TemporalExecutionEngine;
import dev.processplatform.run.worker.adapters.out.engine.TemporalSettings;
import dev.processplatform.run.worker.adapters.out.engine.WorkflowTracing;
import dev.processplatform.run.worker.adapters.out.rest.ProcessApi;
import dev.processplatform.tracing.fixtures.RecordedSpans;
import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanKind;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.opentelemetry.context.Scope;
import io.quarkus.test.common.TestResourceScope;
import io.quarkus.test.common.WithTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import io.temporal.api.enums.v1.IndexedValueType;
import io.temporal.client.WorkflowClientOptions;
import io.temporal.testing.TestEnvironmentOptions;
import io.temporal.testing.TestWorkflowEnvironment;
import jakarta.inject.Inject;

@QuarkusTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@TestProfile(TracingTest.WithMachineToken.class)
@WithTestResource(value = FakePlatform.class,
    scope = TestResourceScope.RESTRICTED_TO_CLASS)
class TracingTest {

  private static final Duration WAIT = Duration.ofSeconds(10);
  private static final String QUEUE = "run-worker";

  // WHY: o cliente OIDC é ligado no build, e o recurso de teste só muda o que
  // é lido em execução.
  public static class WithMachineToken implements QuarkusTestProfile {

    @Override
    public Map<String, String> getConfigOverrides() {
      return Map.of("quarkus.oidc-client.enabled", "true");
    }
  }

  Map<String, List<String>> received;

  @Inject
  OpenTelemetry openTelemetry;

  @Inject
  ProcessApi process;

  @Inject
  WorkflowTracing tracing;

  @Inject
  RecordedSpans spans;

  private Span consumption() {
    return openTelemetry.getTracer("test").spanBuilder("process test")
        .setSpanKind(SpanKind.CONSUMER).startSpan();
  }

  @Test
  void callsTheProcessInTheTraceOfTheMessageWithAndWithoutAStoredToken() {
    Span message = consumption();

    try (Scope ignored = message.makeCurrent()) {
      process.document("w-1", "p-first", 1, "corr-1").await().atMost(WAIT);
      process.document("w-1", "p-second", 1, null).await().atMost(WAIT);
    } finally {
      message.end();
    }

    String trace = message.getSpanContext().getTraceId();
    for (String version : List.of("p-first", "p-second")) {
      List<String> parents = received.get(
          "/process/v1/workspaces/w-1/processes/" + version + "/versions/1");
      assertTrue(parents.get(0).startsWith("00-" + trace + "-"),
          version + " " + parents);
    }
    assertEquals(1, received.get("/oauth/oauth2/token").size());
  }

  @Test
  void sendsTheCorrelationOfTheOperationInTheRequestIdHeader() {
    process.document("w-1", "p-known", 1, "corr-1").await().atMost(WAIT);
    process.document("w-1", "p-unknown", 1, null).await().atMost(WAIT);

    String path = FakePlatform.REQUEST_ID_OF
        + "/process/v1/workspaces/w-1/processes/%s/versions/1";
    assertEquals(List.of("corr-1"), received.get(path.formatted("p-known")));
    assertEquals(List.of("null"), received.get(path.formatted("p-unknown")));
  }

  @Test
  void writesTheTraceIdOfTheMessageInTheLog() {
    List<Object> traceIds = new CopyOnWriteArrayList<>();
    ExtHandler captured = new ExtHandler() {
      @Override
      protected void doPublish(ExtLogRecord published) {
        traceIds.add(published.getMdc("traceId"));
      }
    };
    org.jboss.logmanager.Logger logger = org.jboss.logmanager.Logger
        .getLogger(TracingTest.class.getName());
    logger.addHandler(captured);
    Span message = consumption();

    try (Scope ignored = message.makeCurrent()) {
      Logger.getLogger(TracingTest.class).info("consumed");
    } finally {
      message.end();
      logger.removeHandler(captured);
    }

    assertEquals(List.of(message.getSpanContext().getTraceId()), traceIds);
  }

  // NOTE: encerra o SDK da aplicação, por isso roda por último.
  @Test
  @Order(Integer.MAX_VALUE)
  void shutsDownInTimeWhileTheCollectorHoldsTheExport() {
    OpenTelemetrySdk sdk = (OpenTelemetrySdk) ClientProxy
        .unwrap(openTelemetry);
    received.remove("/v1/traces");
    received.put(FakePlatform.HOLD_TRACES, List.of());
    consumption().end();
    sdk.getSdkTracerProvider().forceFlush();
    Span message = consumption();
    Instant started = Instant.now();

    try (Scope ignored = message.makeCurrent()) {
      process.document("w-1", "p-held", 1, "corr-1").await().atMost(WAIT);
    } finally {
      message.end();
    }
    Duration working = Duration.between(started, Instant.now());
    Instant stopping = Instant.now();
    new OpenTelemetryDestroyer().destroy(sdk, null, Map.of());
    Duration stopped = Duration.between(stopping, Instant.now());

    assertTrue(received.containsKey("/v1/traces"), received.keySet()
        .toString());
    assertTrue(working.compareTo(Duration.ofSeconds(2)) < 0,
        working.toString());
    assertTrue(stopped.compareTo(Duration.ofSeconds(3)) < 0,
        stopped.toString());
  }

  @Test
  void startsTheWorkflowAsAChildOfTheMessageThatAskedForIt() {
    Span message = consumption();
    TemporalSettings settings = new Settings("localhost:1", "test", QUEUE,
        WAIT);

    try (TestWorkflowEnvironment environment = TestWorkflowEnvironment
        .newInstance(TestEnvironmentOptions.newBuilder()
            .setWorkflowClientOptions(WorkflowClientOptions.newBuilder()
                .setInterceptors(tracing.clientInterceptors()).build())
            .build());
        Scope ignored = message.makeCurrent()) {
      environment.registerSearchAttribute("workspaceId",
          IndexedValueType.INDEXED_VALUE_TYPE_KEYWORD);
      environment.start();
      new TemporalExecutionEngine(environment.getWorkflowClient(), settings)
          .start(run(), cause(), Optional.empty()).await().atMost(WAIT);
    } finally {
      message.end();
    }

    assertEquals(List.of(message.getSpanContext().getSpanId()),
        spans.ofTrace(message.getSpanContext().getTraceId()).stream()
            .filter(span -> span.getName()
                .equals("StartWorkflow:RunWorkflow"))
            .map(SpanData::getParentSpanId).toList());
  }

  private record Settings(String address, String namespace, String taskQueue,
      Duration drainTimeout) implements TemporalSettings {
  }

  private static CommandContext cause() {
    return new CommandContext(Actor.system(), new IdempotencyKey("evt-1"),
        "hash", "corr-1");
  }

  private static ProcessRun run() {
    WorkspaceId workspace = new WorkspaceId("w-1");
    ProcessRef version = new ProcessRef("p-buy", 2);
    StartRequest request = new StartRequest(workspace, new RunId("r-1"),
        new CardId("c-1"), new BoardId("b-1"), new BindingRef("k-buy", 1),
        version, List.of(), Trigger.COLUMN, Optional.empty());
    return ProcessRun.start(request,
        Optional.of(new PublishedVersion(version, "Compras", true)),
        new Authorship(workspace, Actor.system(),
            new IdempotencyKey("evt-1"), Instant.EPOCH))
        .state();
  }
}
