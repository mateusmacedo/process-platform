package dev.processplatform.run.worker.adapters.in.queue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.run.core.application.service.DeletedWorkspaces;
import dev.processplatform.run.core.application.service.InMemoryWorkspaceClosures;
import dev.processplatform.run.core.application.service.StubWorkspaceStatus;
import dev.processplatform.run.core.domain.model.PersonId;
import dev.processplatform.run.core.domain.model.WorkspaceClosure;
import dev.processplatform.process.graph.domain.model.StartPoint;
import dev.processplatform.run.core.application.service.FakeExecutionEngine;
import dev.processplatform.run.core.application.service.InMemoryProcessVersions;
import dev.processplatform.run.core.application.service.InMemoryRuns;
import dev.processplatform.run.core.application.service.RecordRunStart;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.PublishedVersion;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.Trigger;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.worker.CapturedLog;
import io.smallrye.mutiny.Uni;

/** O Início que o pedido do quadro traz, do corpo da mensagem ao motor. */
class StartRequestedRouteTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final Duration WAIT = Duration.ofSeconds(5);
  private static final WorkspaceId WORKSPACE = new WorkspaceId("ws-1");
  private static final RunId RUN = new RunId("r-1");
  private static final String NUMBER = "8812-confidencial";
  private static final String REFUSED = "Início por evento recusado";

  private final InMemoryRuns runs = new InMemoryRuns();
  private final InMemoryProcessVersions versions = new InMemoryProcessVersions();
  private final List<StartPoint> points = new ArrayList<>();
  private final FakeExecutionEngine engine = new FakeExecutionEngine() {

    @Override
    public Uni<Void> startAt(ProcessRun run, CommandContext cause,
        StartPoint start) {
      points.add(start);
      return super.startAt(run, cause, start);
    }
  };
  private final InMemoryWorkspaceClosures closures = new InMemoryWorkspaceClosures();
  private final StubWorkspaceStatus status = new StubWorkspaceStatus();
  private final StartRequestedRoute route = new StartRequestedRoute(
      new RecordRunStart(runs, versions, engine,
          Clock.fixed(Instant.parse("2026-12-10T12:00:00Z"), ZoneOffset.UTC),
          new DeletedWorkspaces(closures, status)));

  private static ObjectNode body(String trigger) {
    ObjectNode body = JSON.createObjectNode().put("runId", RUN.value())
        .put("cardId", "c-1").put("boardId", "b-1").put("bindingKey", "k-buy")
        .put("bindingVersion", 3).put("processId", "p-buy")
        .put("processVersion", 2).put("trigger", trigger);
    body.putArray("milestones");
    return body;
  }

  /** O corpo do início por mensagem, com a definição do evento ou sem ela. */
  private static ObjectNode byMessage(Optional<String> definition) {
    ObjectNode body = body("event").put("occurrenceId", "occ-1");
    ObjectNode start = body.putObject("start").put("nodeId", "pedido")
        .put("kind", "message");
    definition.ifPresent(id -> start.put("definitionId", id));
    start.putObject("values").put("numero", NUMBER);
    return body;
  }

  private String delivered(ObjectNode body) {
    versions.publish(WORKSPACE, new PublishedVersion(
        new ProcessRef("p-buy", 2), "Compras", true));
    return route.deliver(messageOf(body)).await().atMost(WAIT);
  }

  private InboxMessage messageOf(ObjectNode body) {
    ObjectNode content = InboxSamples.envelope(route.type(), "evt-1",
        "system");
    content.set("body", body);
    return InboxMessage.parse(JSON, InboxSamples.event(route.type(), content));
  }

  @Test
  void theRequestWithoutAStartLeavesTheChoiceToTheProcess() {
    String left = delivered(body("column"));

    assertEquals("lifecycle=active", left);
    assertEquals(List.of(StartPoint.unchosen()), points);
  }

  @Test
  void theStartChosenInTheBindingReachesTheEngine() {
    ObjectNode chosen = body("manual");
    chosen.putObject("start").put("nodeId", "avulso").put("kind", "none");

    String left = delivered(chosen);

    assertEquals("lifecycle=active início=avulso gatilho=none", left);
    assertEquals(List.of(new StartPoint.Plain("avulso")), points);
  }

  @Test
  void theEventReachesTheEngineWithItsValuesAndTheLineWithoutThem() {
    String left = delivered(byMessage(Optional.of("def-pedido")));

    assertEquals("lifecycle=active início=pedido gatilho=message"
        + " occurrenceId=occ-1", left);
    assertEquals(List.of(new StartPoint.Triggered("pedido", "def-pedido",
        Map.of("numero", NUMBER))), points);
    assertEquals(Trigger.EVENT, runs.get(WORKSPACE, RUN).trigger());
  }

  @Test
  void theEventWithoutItsDefinitionIsRefusedWithAWarningAndNoRun() {
    try (CapturedLog log = CapturedLog.of(StartRequestedRoute.class)) {
      String left = delivered(byMessage(Optional.empty()));

      assertEquals("refused=no-definition", left);
      assertEquals(
          List.of(REFUSED + ": falta a definição do evento run=r-1 cartão=c-1"
              + " nó=pedido gatilho=message occurrenceId=occ-1 eventId=evt-1"),
          log.messages());
      assertEquals(1, log.warnings().size());
      log.assertCorrelated(REFUSED, WORKSPACE.value(), "corr-1");
    }
    assertTrue(points.isEmpty());
    assertTrue(runs.facts().isEmpty());
  }

  @Test
  void refusesAStartOfAnUnknownKindOrWithoutItsNode() {
    ObjectNode unknown = body("event");
    unknown.putObject("start").put("nodeId", "pedido").put("kind",
        "condition");
    ObjectNode nowhere = body("event");
    nowhere.putObject("start").put("kind", "timer").put("definitionId", "d");

    for (ObjectNode wrong : List.of(unknown, nowhere)) {
      InboxMessage message = messageOf(wrong);
      assertThrows(MalformedMessage.class, () -> route.deliver(message));
    }
  }

  @Test
  void theRequestForADeletedWorkspaceIsConfirmedWithoutARun() {
    closures.markClosed(new WorkspaceClosure(WORKSPACE, new PersonId("p-9"),
        "evt-9", Instant.parse("2026-12-10T11:00:00Z")))
        .await().indefinitely();

    delivered(byMessage(Optional.of("def-pedido")));

    assertTrue(runs.facts().isEmpty());
    assertTrue(points.isEmpty());
  }
}
