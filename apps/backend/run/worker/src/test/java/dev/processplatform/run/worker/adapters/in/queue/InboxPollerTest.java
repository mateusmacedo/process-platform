package dev.processplatform.run.worker.adapters.in.queue;

import static dev.processplatform.run.worker.adapters.in.queue.InboxSamples.MAPPER;
import static dev.processplatform.run.worker.adapters.in.queue.InboxSamples.QUEUE_URL;
import static dev.processplatform.run.worker.adapters.in.queue.InboxSamples.START;
import static dev.processplatform.run.worker.adapters.in.queue.InboxSamples.event;
import static dev.processplatform.run.worker.adapters.in.queue.InboxSamples.message;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

import org.eclipse.microprofile.health.HealthCheckResponse.Status;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import io.quarkus.runtime.ShutdownEvent;
import io.quarkus.runtime.StartupEvent;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.sqs.model.MessageSystemAttributeName;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageRequest;

class InboxPollerTest {

  private static final long WAIT_SECONDS = 5;

  private final FakeSqs sqs = new FakeSqs();
  private InboxPoller poller;

  /** Rota que guarda o que recebe e responde como o teste mandar. */
  private static final class RecordingRoute implements InboxRoute {

    private final List<InboxMessage> delivered = new CopyOnWriteArrayList<>();
    private final CompletableFuture<InboxMessage> first = new CompletableFuture<>();
    private final Function<InboxMessage, Uni<String>> answer;

    RecordingRoute(Function<InboxMessage, Uni<String>> answer) {
      this.answer = answer;
    }

    @Override
    public String type() {
      return START;
    }

    @Override
    public Uni<String> deliver(InboxMessage message) {
      delivered.add(message);
      first.complete(message);
      return answer.apply(message);
    }

    InboxMessage awaitFirst() throws Exception {
      return first.get(WAIT_SECONDS, TimeUnit.SECONDS);
    }
  }

  private static RecordingRoute succeeding() {
    return new RecordingRoute(
        message -> Uni.createFrom().item("delivered=true"));
  }

  private InboxPoller started(InboxSettings settings, InboxRoute route) {
    poller = new InboxPoller(sqs, new InboxRoutes(List.of(route)), settings,
        MAPPER);
    poller.start(new StartupEvent());
    return poller;
  }

  @AfterEach
  void stopPoller() {
    if (poller != null) {
      poller.stop(new ShutdownEvent());
    }
  }

  @Test
  void deliversARoutedMessageAndDeletesIt() throws Exception {
    sqs.willReceive(message("r-1", event(START, "evt-1")));
    RecordingRoute route = succeeding();

    started(InboxSamples.reading(), route);
    sqs.awaitReceives(2);

    assertEquals("evt-1", route.awaitFirst().context().key().value());
    assertEquals(List.of("r-1"), sqs.deleted);
    assertEquals(Status.UP, poller.call().getStatus());
  }

  @Test
  void receivesByLongPollingWithTheReceiveCount() throws Exception {
    started(InboxSamples.reading(), succeeding());
    sqs.awaitReceives(1);

    ReceiveMessageRequest request = sqs.receives.get(0);
    assertEquals(QUEUE_URL, request.queueUrl());
    assertEquals(20, request.waitTimeSeconds());
    assertEquals(10, request.maxNumberOfMessages());
    assertEquals(
        List.of(MessageSystemAttributeName.APPROXIMATE_RECEIVE_COUNT),
        request.messageSystemAttributeNames());
    assertEquals(Duration.ofSeconds(30),
        request.overrideConfiguration().orElseThrow().apiCallTimeout()
            .orElseThrow());
  }

  @Test
  void keepsAMessageWhoseUseCaseFails() throws Exception {
    sqs.willReceive(message("r-1", event(START, "evt-1")));
    RecordingRoute route = new RecordingRoute(message -> Uni.createFrom()
        .failure(new IllegalStateException("motor fora do ar")));

    started(InboxSamples.reading(), route);
    sqs.awaitReceives(2);

    assertEquals(1, route.delivered.size());
    assertTrue(sqs.deleted.isEmpty());
  }

  @Test
  void keepsAMessageWhoseRouteThrowsBeforeAnswering() throws Exception {
    sqs.willReceive(message("r-1", event(START, "evt-1")));
    RecordingRoute route = new RecordingRoute(message -> {
      throw new IllegalStateException("rota quebrada");
    });

    started(InboxSamples.reading(), route);
    sqs.awaitReceives(2);

    assertTrue(sqs.deleted.isEmpty());
  }

  @Test
  void keepsAMessageThatMissesTheDeadline() throws Exception {
    sqs.willReceive(message("r-1", event(START, "evt-1")));
    RecordingRoute route = new RecordingRoute(
        message -> Uni.createFrom().nothing());

    started(InboxSamples.reading().withDeadline(Duration.ofMillis(100)),
        route);
    sqs.awaitReceives(2);

    assertEquals(1, route.delivered.size());
    assertTrue(sqs.deleted.isEmpty());
  }

  @Test
  void keepsAMessageWithoutARouteAndDeliversTheOthers() throws Exception {
    sqs.willReceive(message("r-1", event("task.decided.v1", "evt-1")),
        message("r-2", event(START, "evt-2")));
    RecordingRoute route = succeeding();

    started(InboxSamples.reading(), route);
    sqs.awaitReceives(2);

    assertEquals(List.of("r-2"), sqs.deleted);
    assertEquals("evt-2", route.awaitFirst().eventId());
  }

  @Test
  void keepsAMalformedMessage() throws Exception {
    sqs.willReceive(message("r-1", "{\"detail-type\":\"x\"}"));
    RecordingRoute route = succeeding();

    started(InboxSamples.reading(), route);
    sqs.awaitReceives(2);

    assertTrue(route.delivered.isEmpty());
    assertTrue(sqs.deleted.isEmpty());
  }

  @Test
  void triesAgainWhenTheReceiveFails() throws Exception {
    sqs.willFailToReceive();
    sqs.willReceive(message("r-1", event(START, "evt-1")));
    RecordingRoute route = succeeding();

    started(InboxSamples.reading(), route);
    sqs.awaitReceives(3);

    assertEquals(List.of("r-1"), sqs.deleted);
  }

  @Test
  void stopCancelsTheWaitingReceive() throws Exception {
    started(InboxSamples.reading(), succeeding());
    sqs.awaitReceives(1);

    poller.stop(new ShutdownEvent());

    assertTrue(sqs.waiting.get(0).isCancelled());
    assertEquals(Status.DOWN, poller.call().getStatus());
  }

  @Test
  void stopWaitsForTheMessageInProgress() throws Exception {
    sqs.willReceive(message("r-1", event(START, "evt-1")));
    CompletableFuture<String> release = new CompletableFuture<>();
    RecordingRoute route = new RecordingRoute(
        message -> Uni.createFrom().completionStage(release));
    started(InboxSamples.reading(), route);
    route.awaitFirst();

    ExecutorService stopper = Executors.newSingleThreadExecutor();
    CompletableFuture<Void> stopped = CompletableFuture
        .runAsync(() -> poller.stop(new ShutdownEvent()), stopper);
    release.complete("delivered=true");
    stopped.get(WAIT_SECONDS, TimeUnit.SECONDS);
    stopper.shutdown();

    assertEquals(List.of("r-1"), sqs.deleted);
  }

  @Test
  void stopGivesUpOnAMessageThatOutlastsTheDrain() throws Exception {
    sqs.willReceive(message("r-1", event(START, "evt-1")));
    RecordingRoute route = new RecordingRoute(
        message -> Uni.createFrom().nothing());
    started(InboxSamples.reading().withDrain(Duration.ofMillis(100)), route);
    route.awaitFirst();

    poller.stop(new ShutdownEvent());

    assertTrue(sqs.deleted.isEmpty());
    assertEquals(Status.DOWN, poller.call().getStatus());
  }

  @Test
  void staysOffWhenReadingIsDisabled() {
    started(InboxSamples.off(), succeeding());

    poller.stop(new ShutdownEvent());

    assertTrue(sqs.receives.isEmpty());
    assertEquals(Status.UP, poller.call().getStatus());
  }

  @Test
  void refusesToStartWithoutTheQueueUrl() {
    InboxSettings settings = new InboxSamples.Settings(true, Optional.empty(),
        Duration.ofSeconds(20), 10, Duration.ofSeconds(5),
        Duration.ofSeconds(5));
    RecordingRoute route = succeeding();

    IllegalStateException refused = assertThrows(IllegalStateException.class,
        () -> started(settings, route));

    assertTrue(refused.getMessage().contains("RUN_INBOX_QUEUE_URL"));
    assertTrue(sqs.receives.isEmpty());
  }

  @Test
  void refusesToStartWhenTheVisibilityDoesNotPassTheDeadline() {
    sqs.visibilitySeconds = 5;
    InboxSettings settings = InboxSamples.reading();
    RecordingRoute route = succeeding();

    IllegalStateException refused = assertThrows(IllegalStateException.class,
        () -> started(settings, route));

    assertEquals("A visibilidade da run-inbox (5 s) precisa passar do prazo"
        + " por mensagem (5 s)", refused.getMessage());
    assertTrue(sqs.receives.isEmpty());
  }
}
