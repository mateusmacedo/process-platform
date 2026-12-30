package dev.processplatform.run.worker.adapters.in.queue;

import io.smallrye.mutiny.Uni;
import dev.processplatform.run.core.domain.port.out.Runs;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import java.util.stream.Stream;
import java.nio.file.Path;
import java.nio.file.Files;
import java.io.IOException;
import dev.processplatform.run.core.application.service.InMemoryWorkspaceClosures;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.mock;
import static org.mockito.ArgumentMatchers.any;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.run.core.application.service.CancelWorkspaceRuns;
import dev.processplatform.run.core.application.service.FakeStartTimers;
import dev.processplatform.run.core.application.service.InMemoryRuns;
import dev.processplatform.run.core.application.service.InMemoryStartSubscriptions;
import dev.processplatform.run.core.application.service.RemoveStartSubscriptions;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.BindingRef;
import dev.processplatform.run.core.domain.model.BoardId;
import dev.processplatform.run.core.domain.model.CardId;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.Lifecycle;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.PublishedVersion;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.StartRequest;
import dev.processplatform.run.core.domain.model.StartSamples;
import dev.processplatform.run.core.domain.model.Trigger;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.worker.CapturedLog;

/**
 * A rota do {@code workspace.deleted.v1}: lê o corpo do esquema e entrega ao
 * {@code RemoveStartSubscriptions} e ao {@code CancelWorkspaceRuns} do
 * {@code run-core}, com o contexto da mensagem.
 */
class WorkspaceDeletedRouteTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final Duration WAIT = Duration.ofSeconds(5);
  private static final WorkspaceId WORKSPACE = new WorkspaceId("ws-1");
  private static final ProcessRef PROCESS = new ProcessRef("p-buy", 2);
  private static final Clock CLOCK = Clock.fixed(
      Instant.parse("2026-12-17T12:00:00Z"), ZoneOffset.UTC);

  private static final Path DELETIONS = Path
      .of("../../../../packages/contracts/examples/workspace.deleted.v1");

  private final InMemoryWorkspaceClosures closures = new InMemoryWorkspaceClosures();
  private final InMemoryRuns runs = new InMemoryRuns();
  private final InMemoryStartSubscriptions subscriptions = new InMemoryStartSubscriptions();
  private final FakeStartTimers timers = new FakeStartTimers();
  private final WorkspaceDeletedRoute route = new WorkspaceDeletedRoute(
      new CancelWorkspaceRuns(runs, CLOCK),
      new RemoveStartSubscriptions(subscriptions, timers), closures);

  private static InboxMessage deleted(String eventId, String envelope,
      String body) {
    ObjectNode content = JSON.createObjectNode().put("workspaceId", body)
        .put("deletedBy", "p-ana");
    return InboxMessage.parse(JSON,
        InboxSamples.event("workspace.deleted.v1",
            InboxSamples.envelope("workspace.deleted.v1", eventId, "p-ana")
                .put("workspaceId", envelope).put("origin", "access")
                .set("body", content)));
  }

  private void storeActiveRun(String id) {
    storeActiveRun(WORKSPACE, id);
  }

  private void storeActiveRun(WorkspaceId workspace, String id) {
    StartRequest request = new StartRequest(workspace, new RunId(id),
        new CardId("c-1"), new BoardId("b-1"), new BindingRef("k-buy", 3),
        PROCESS, List.of("Em análise"), Trigger.COLUMN, Optional.empty());
    ProcessRun run = ProcessRun.start(request,
        Optional.of(new PublishedVersion(PROCESS, "Compras", true)),
        new Authorship(workspace, Actor.system(),
            new IdempotencyKey("evt-start-" + id), CLOCK.instant()))
        .state();
    runs.put(workspace, run);
  }

  @Test
  void listensToTheWorkspaceDeletion() {
    assertEquals("workspace.deleted.v1", route.type());
  }

  @Test
  void cancelsTheOpenRunsOfTheWorkspaceOnce() {
    storeActiveRun("r-1");
    storeActiveRun("r-2");
    InboxMessage message = deleted("evt-del", "ws-1", "ws-1");

    route.deliver(message).await().atMost(WAIT);
    route.deliver(message).await().atMost(WAIT);

    assertEquals(Lifecycle.CANCELLING,
        runs.get(WORKSPACE, new RunId("r-1")).lifecycle());
    assertEquals(Lifecycle.CANCELLING,
        runs.get(WORKSPACE, new RunId("r-2")).lifecycle());
    assertEquals(2, runs.writes());
  }

  @Test
  void keepsTheKeysOfTheMessageInTheResult() {
    InboxMessage message = deleted("evt-del", "ws-1", "ws-1");

    try (CapturedLog log = CapturedLog.of(WorkspaceDeletedRoute.class)) {
      route.deliver(message).await().atMost(WAIT);

      log.assertCorrelated("Execuções do workspace excluído canceladas",
          "ws-1", message.context().correlationId());
    }
  }

  @Test
  void theStartsOfTheWorkspaceLeaveAndTheirTimersClose() {
    storeActiveRun("r-1");
    subscriptions.put(StartSamples.bindingIn(WORKSPACE,
        StartSamples.byCycle("s-1", "R/PT1H"),
        StartSamples.bySignal("s-2", "parada")));

    try (CapturedLog log = CapturedLog.of(WorkspaceDeletedRoute.class)) {
      route.deliver(deleted("evt-del", "ws-1", "ws-1")).await().atMost(WAIT);

      assertEquals(List.of("Execuções do workspace excluído canceladas:"
          + " workspaceId=ws-1 eventId=evt-del pedidos=1 vínculos=1 inícios=2"
          + " agendamentosEncerrados=1"), log.messages());
    }
    assertEquals(List.of("close k-buy@3 s-1 workspace_deleted"),
        timers.taken());
    assertEquals(List.of(),
        subscriptions.activeIn(WORKSPACE).await().atMost(WAIT));
  }

  @Test
  void aWorkspaceWithoutRunsLeavesTheQueueWithoutFailing() {
    route.deliver(deleted("evt-del", "w-floci-1", "w-floci-1")).await()
        .atMost(WAIT);

    assertEquals(0, runs.writes());
  }

  @Test
  void refusesABodyOfAnotherWorkspaceBeforeAnyEffect() {
    storeActiveRun("r-1");

    InboxMessage foreign = deleted("evt-del", "ws-1", "ws-2");
    assertThrows(MalformedMessage.class, () -> route.deliver(foreign));

    assertEquals(0, runs.writes());
  }

  private static InboxMessage example(String name) throws IOException {
    ObjectNode detail = (ObjectNode) JSON
        .readTree(Files.readString(DELETIONS.resolve(name)));
    return InboxMessage.parse(JSON,
        InboxSamples.event("workspace.deleted.v1", detail));
  }

  @ParameterizedTest
  @ValueSource(strings = {"deleted-by-person.json",
      "deleted-without-fraction.json", "with-traceparent.json"})
  void marksTheWorkspaceOfEveryValidDeletion(String name) throws IOException {
    InboxMessage message = example("valid/" + name);

    route.deliver(message).await().atMost(WAIT);

    assertNotNull(
        closures.stored(new WorkspaceId(message.workspaceId())));
  }

  /**
   * WHY: a pasta inteira é o contrato recusado; um exemplo novo entra no teste
   * sem ninguém lembrar de listá-lo.
   */
  static Stream<String> invalidDeletions() throws IOException {
    try (Stream<Path> files = Files.list(DELETIONS.resolve("invalid"))) {
      return files.map(file -> file.getFileName().toString()).sorted().toList()
          .stream();
    }
  }

  @ParameterizedTest
  @MethodSource("invalidDeletions")
  void refusesEveryInvalidDeletionWithoutAnyEffect(String name)
      throws IOException {
    WorkspaceId workspace = new WorkspaceId(JSON
        .readTree(Files.readString(DELETIONS.resolve("invalid/" + name)))
        .path("workspaceId").asText());
    storeActiveRun(workspace, "r-1");
    subscriptions.put(StartSamples.bindingIn(workspace,
        StartSamples.byCycle("s-1", "R/PT1H")));

    assertThrows(MalformedMessage.class, () -> receive("invalid/" + name));

    assertNull(closures.stored(workspace));
    assertEquals(0, runs.writes());
    assertEquals(List.of(), timers.taken());
    assertEquals(1, subscriptions.activeIn(workspace).await().atMost(WAIT)
        .size());
  }

  @Test
  void marksTheWorkspaceBeforeCancellingAndFinishesOnTheNextDelivery() {
    storeActiveRun("r-1");
    Runs down = mock(Runs.class);
    when(down.list(any(), any())).thenReturn(Uni.createFrom()
        .failure(new IllegalStateException("tabela")));
    WorkspaceDeletedRoute broken = new WorkspaceDeletedRoute(
        new CancelWorkspaceRuns(down, CLOCK),
        new RemoveStartSubscriptions(subscriptions, timers), closures);
    InboxMessage message = deleted("evt-del", "ws-1", "ws-1");

    Uni<String> delivery = broken.deliver(message);

    assertThrows(IllegalStateException.class, () -> await(delivery));
    assertNotNull(closures.stored(WORKSPACE));
    assertEquals(0, runs.writes());

    route.deliver(message).await().atMost(WAIT);

    assertEquals(Lifecycle.CANCELLING,
        runs.get(WORKSPACE, new RunId("r-1")).lifecycle());
  }

  @Test
  void leavesTheOtherWorkspacesOpen() {
    storeActiveRun("r-1");

    route.deliver(deleted("evt-del", "ws-2", "ws-2")).await().atMost(WAIT);

    assertNull(closures.stored(WORKSPACE));
    assertEquals(0, runs.writes());
  }

  private String receive(String resource) throws IOException {
    return await(route.deliver(example(resource)));
  }

  private static <T> T await(Uni<T> pending) {
    return pending.await().atMost(WAIT);
  }
}
