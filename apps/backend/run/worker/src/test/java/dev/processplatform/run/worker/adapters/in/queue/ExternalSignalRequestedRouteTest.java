package dev.processplatform.run.worker.adapters.in.queue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.run.core.application.service.DeliverExternalSignal;
import dev.processplatform.run.core.application.service.DeliverSignal;
import dev.processplatform.run.core.application.service.FakeExecutionEngine;
import dev.processplatform.run.core.application.service.InMemoryRunTimeline;
import dev.processplatform.run.core.application.service.InMemoryRuns;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.BindingRef;
import dev.processplatform.run.core.domain.model.BoardId;
import dev.processplatform.run.core.domain.model.CardId;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.InterpreterEffect.SignalWaitStarted;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.PublishedVersion;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.SignalVerdict;
import dev.processplatform.run.core.domain.model.StartRequest;
import dev.processplatform.run.core.domain.model.Trigger;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.worker.CapturedLog;

class ExternalSignalRequestedRouteTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final Duration WAIT = Duration.ofSeconds(5);
  private static final String TYPE = "run.external-signal-requested.v1";
  private static final String PAID = "pagamento-confirmado";
  private static final WorkspaceId WORKSPACE = new WorkspaceId("ws-1");
  private static final ProcessRef PROCESS = new ProcessRef("p-buy", 2);
  private static final Clock CLOCK = Clock.fixed(
      Instant.parse("2026-12-17T12:00:00Z"), ZoneOffset.UTC);

  private final InMemoryRuns runs = new InMemoryRuns();
  private final FakeExecutionEngine engine = new FakeExecutionEngine();
  private final ExternalSignalRequestedRoute route = new ExternalSignalRequestedRoute(
      new DeliverExternalSignal(runs,
          new DeliverSignal(runs, new InMemoryRunTimeline(), engine, CLOCK)));

  private static InboxMessage signal(String eventId, String envelopeWorkspace,
      String bodyWorkspace, String runId, String eventName) {
    ObjectNode body = JSON.createObjectNode().put("workspaceId", bodyWorkspace)
        .put("integrationId", "int-01").put("integrationName", "Gateway")
        .put("senderKey", "conta-7731").put("runId", runId)
        .put("eventName", eventName);
    ObjectNode content = InboxSamples.envelope(TYPE, eventId, "integration")
        .put("workspaceId", envelopeWorkspace).put("origin", "integration")
        .put("aggregateVersion", 1);
    content.set("body", body);
    return InboxMessage.parse(JSON, InboxSamples.event(TYPE, content));
  }

  private void storeRunWaitingOn(String runId, String... activations) {
    ProcessRun run = ProcessRun.start(new StartRequest(WORKSPACE,
        new RunId(runId), new CardId("c-1"), new BoardId("b-1"),
        new BindingRef("k-buy", 3), PROCESS, List.of("Em análise"),
        Trigger.COLUMN, Optional.empty()),
        Optional.of(new PublishedVersion(PROCESS, "Compras", true)),
        new Authorship(WORKSPACE, Actor.system(),
            new IdempotencyKey("evt-start-" + runId), CLOCK.instant()))
        .state();
    for (String activation : activations) {
      run = run.project(new SignalWaitStarted(new ActivationId(activation),
          "n-" + activation, "Esperar", Optional.of(PAID), Optional.empty()),
          new Authorship(WORKSPACE, Actor.system(),
              new IdempotencyKey("evt-" + activation), CLOCK.instant()))
          .state();
    }
    runs.put(WORKSPACE, run);
  }

  @Test
  void listensToTheExternalSignalType() {
    assertEquals(TYPE, route.type());
  }

  @Test
  void deliversTheSignalToTheOnlyActivationWaitingForTheEvent() {
    storeRunWaitingOn("r-1", "token-1");
    engine.answerSignals(new SignalVerdict.Accepted());

    String left = route
        .deliver(signal("evt-ext-1", "ws-1", "ws-1", "r-1", PAID))
        .await().atMost(WAIT);

    assertEquals("delivered=true integrationId=int-01", left);

    assertEquals(List.of("signal r-1 token-1 " + PAID
        + " int-01:conta-7731 evt-ext-1"), engine.calls());
  }

  @Test
  void acknowledgesWithoutEffectWhenTwoActivationsWaitForTheEvent() {
    storeRunWaitingOn("r-2", "token-1", "token-2");

    route.deliver(signal("evt-ext-2", "ws-1", "ws-1", "r-2", PAID))
        .await().atMost(WAIT);

    assertTrue(engine.calls().isEmpty());
  }

  @Test
  void keepsTheKeysOfTheMessageInTheRefusal() {
    InboxMessage message = signal("evt-ext-5", "ws-1", "ws-1", "r-ausente",
        PAID);

    try (CapturedLog log = CapturedLog.of(ExternalSignalRequestedRoute.class)) {
      assertEquals(InboxRoute.OWN_LINE,
          route.deliver(message).await().atMost(WAIT));

      log.assertCorrelated("Sinal externo recusado", "ws-1",
          message.context().correlationId());
    }
  }

  @Test
  void acknowledgesWithoutEffectWhenTheRunDoesNotExist() {
    route.deliver(signal("evt-ext-3", "ws-1", "ws-1", "r-ausente", PAID))
        .await().atMost(WAIT);

    assertTrue(engine.calls().isEmpty());
  }

  @Test
  void refusesABodyOfAnotherWorkspaceBeforeAnyEffect() {
    storeRunWaitingOn("r-3", "token-1");

    InboxMessage foreign = signal("evt-ext-4", "ws-1", "ws-2", "r-3", PAID);
    assertThrows(MalformedMessage.class, () -> route.deliver(foreign));
    assertTrue(engine.calls().isEmpty());
  }
}
