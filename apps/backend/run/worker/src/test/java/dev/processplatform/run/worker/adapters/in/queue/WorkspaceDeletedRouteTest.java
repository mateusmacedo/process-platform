package dev.processplatform.run.worker.adapters.in.queue;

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

  private final InMemoryRuns runs = new InMemoryRuns();
  private final InMemoryStartSubscriptions subscriptions = new InMemoryStartSubscriptions();
  private final FakeStartTimers timers = new FakeStartTimers();
  private final WorkspaceDeletedRoute route = new WorkspaceDeletedRoute(
      new CancelWorkspaceRuns(runs, CLOCK),
      new RemoveStartSubscriptions(subscriptions, timers));

  private static InboxMessage deleted(String eventId, String envelope,
      String body) {
    ObjectNode content = JSON.createObjectNode().put("workspaceId", body)
        .put("deletedBy", "p-ana");
    return InboxMessage.parse(JSON,
        InboxSamples.event("workspace.deleted.v1",
            InboxSamples.envelope("workspace.deleted.v1", eventId, "p-ana")
                .put("workspaceId", envelope).set("body", content)));
  }

  private void storeActiveRun(String id) {
    StartRequest request = new StartRequest(WORKSPACE, new RunId(id),
        new CardId("c-1"), new BoardId("b-1"), new BindingRef("k-buy", 3),
        PROCESS, List.of("Em análise"), Trigger.COLUMN, Optional.empty());
    ProcessRun run = ProcessRun.start(request,
        Optional.of(new PublishedVersion(PROCESS, "Compras", true)),
        new Authorship(WORKSPACE, Actor.system(),
            new IdempotencyKey("evt-start-" + id), CLOCK.instant()))
        .state();
    runs.put(WORKSPACE, run);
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
}
