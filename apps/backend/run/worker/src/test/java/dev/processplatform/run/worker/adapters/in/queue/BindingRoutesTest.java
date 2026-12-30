package dev.processplatform.run.worker.adapters.in.queue;

import static dev.processplatform.process.graph.domain.model.StartGraphs.byCycle;
import static dev.processplatform.process.graph.domain.model.StartGraphs.byMessage;
import static dev.processplatform.process.graph.domain.model.StartGraphs.bySignal;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.util.List;

import org.jboss.logmanager.Level;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.run.core.application.service.DeletedWorkspaces;
import dev.processplatform.run.core.application.service.InMemoryWorkspaceClosures;
import dev.processplatform.run.core.application.service.StubWorkspaceStatus;
import dev.processplatform.run.core.domain.model.PersonId;
import dev.processplatform.run.core.domain.model.WorkspaceClosure;
import dev.processplatform.process.graph.domain.model.FlowEventGraphs;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.ScriptedExpressions;
import dev.processplatform.process.graph.domain.model.StartGraphs;
import dev.processplatform.run.core.application.service.ActivateStartSubscriptions;
import dev.processplatform.run.core.application.service.FakeStartTimers;
import dev.processplatform.run.core.application.service.InMemoryStartSubscriptions;
import dev.processplatform.run.core.application.service.InMemoryStartableProcesses;
import dev.processplatform.run.core.application.service.RemoveStartSubscriptions;
import dev.processplatform.run.core.domain.model.StartBinding;
import dev.processplatform.run.core.domain.model.StartSamples;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.worker.CapturedLog;

/**
 * As rotas do vínculo ativado e do removido: o que elas inscrevem e fecham, e a
 * linha com as contagens, também a de zero.
 */
class BindingRoutesTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final Duration WAIT = Duration.ofSeconds(5);
  private static final WorkspaceId WORKSPACE = new WorkspaceId("ws-1");
  private static final String ACTIVATED = "binding.activated.v1";
  private static final String REMOVED = "binding.removed.v1";
  private static final String BY_EVENT = "event";
  private static final String BINDING = "vínculo=k-buy versão=3";
  private static final String BINDING_AND_PROCESS = BINDING
      + " processo=p-buy versãoDoProcesso=2";

  private final InMemoryStartSubscriptions subscriptions = new InMemoryStartSubscriptions();
  private final InMemoryStartableProcesses processes = new InMemoryStartableProcesses();
  private final FakeStartTimers timers = new FakeStartTimers();
  private final ScriptedExpressions expressions = new ScriptedExpressions();
  private final InMemoryWorkspaceClosures closures = new InMemoryWorkspaceClosures();
  private final StubWorkspaceStatus status = new StubWorkspaceStatus();
  private final BindingActivatedRoute activated = new BindingActivatedRoute(
      new ActivateStartSubscriptions(subscriptions, processes, timers,
          expressions, new DeletedWorkspaces(closures, status)));
  private final BindingRemovedRoute removed = new BindingRemovedRoute(
      new RemoveStartSubscriptions(subscriptions, timers));

  private void publish(Node... starts) {
    processes.publish(StartSamples.PROCESS, StartSamples.PROCESS_NAME,
        StartGraphs.alternatives(starts));
  }

  private static ObjectNode bodyOf(int version) {
    return JSON.createObjectNode().put("boardId", "b-1")
        .put("bindingKey", "k-buy").put("bindingVersion", version);
  }

  private static ObjectNode envelopeOf(int version, String trigger) {
    ObjectNode body = bodyOf(version).put("processId", "p-buy")
        .put("processVersion", 2).put("trigger", trigger);
    ObjectNode envelope = InboxSamples.envelope(ACTIVATED, "evt-9", "p-ana");
    envelope.set("body", body);
    return envelope;
  }

  private static InboxMessage read(String type, ObjectNode envelope) {
    return InboxMessage.parse(JSON, InboxSamples.event(type, envelope));
  }

  private static InboxMessage activation(int version, String trigger) {
    return read(ACTIVATED, envelopeOf(version, trigger));
  }

  private static InboxMessage removal(int version) {
    ObjectNode envelope = InboxSamples.envelope(REMOVED, "evt-10", "p-ana");
    envelope.set("body", bodyOf(version));
    return read(REMOVED, envelope);
  }

  private static void consume(InboxRoute route, InboxMessage message) {
    route.deliver(message).await().atMost(WAIT);
  }

  private List<StartBinding> active() {
    return subscriptions.activeIn(WORKSPACE).await().atMost(WAIT);
  }

  private static String effectLine(String effect, String counts) {
    return "Vínculo ativado: " + BINDING_AND_PROCESS + " efeito=" + effect
        + " " + counts + " eventId=evt-9";
  }

  @Test
  void theActivationSubscribesEachStartAndTellsTheCounts() {
    publish(byCycle("s-1", "R/PT1H"), bySignal("s-2", "parada"),
        byMessage("s-3", "pedido"));
    InboxMessage message = activation(3, BY_EVENT);

    try (CapturedLog log = CapturedLog.of(BindingActivatedRoute.class)) {
      consume(activated, message);

      assertEquals(
          List.of(effectLine("subscribed",
              "tempo=1 sinal=1 mensagem=1 agendamentosEncerrados=0")),
          log.messages());
      assertEquals(List.of(), log.warnings());
      log.assertCorrelated("Vínculo ativado", "ws-1",
          message.context().correlationId());
    }
    assertEquals(ACTIVATED, activated.type());
    assertEquals(3, active().getFirst().starts().size());
    assertEquals(StartSamples.ACTIVATED, active().getFirst().activatedAt());
    assertEquals(List.of("arm k-buy@3 s-1 depois de 0"), timers.taken());
  }

  @Test
  void theBindingByColumnIsToldWithTheCountsInZero() {
    try (CapturedLog log = CapturedLog.of(BindingActivatedRoute.class)) {
      consume(activated, activation(3, "column"));

      assertEquals(
          List.of(effectLine("by-column",
              "tempo=0 sinal=0 mensagem=0 agendamentosEncerrados=0")),
          log.messages());
      assertEquals(List.of(), log.warnings());
    }
    assertEquals(List.of(), active());
  }

  @Test
  void theVersionThatDoesNotExistIsWarned() {
    try (CapturedLog log = CapturedLog.of(BindingActivatedRoute.class)) {
      consume(activated, activation(3, BY_EVENT));

      assertEquals(
          List.of(effectLine("version-not-found",
              "tempo=0 sinal=0 mensagem=0 agendamentosEncerrados=0")),
          log.messages());
      assertEquals(1, log.warnings().size());
    }
  }

  @Test
  void theStartThatDoesNotFireAndThePastDateHaveALineEach() {
    expressions.failing("abertura", "Não há abertura.");
    publish(byCycle("s-1", "abertura"), FlowEventGraphs.dated("s-2",
        NodeKind.START, "2026-12-01T09:00Z"));

    try (CapturedLog log = CapturedLog.of(BindingActivatedRoute.class)) {
      consume(activated, activation(3, BY_EVENT));

      assertEquals(
          List.of(
              effectLine("subscribed",
                  "tempo=2 sinal=0 mensagem=0 agendamentosEncerrados=0"),
              "Início que não dispara; o vínculo mostra o motivo: "
                  + BINDING_AND_PROCESS + " nó=s-1 gatilho=timer eventId=evt-9",
              "Data do Início já passada na ativação; ele dispara uma vez: "
                  + BINDING + " nó=s-2 eventId=evt-9"),
          log.messages());
      assertEquals(Level.WARN,
          log.lineStartingWith("Início que não dispara").getLevel());
      assertEquals(Level.INFO,
          log.lineStartingWith("Data do Início").getLevel());
    }
    assertEquals(List.of("arm k-buy@3 s-2 depois de 0"), timers.taken());
  }

  @Test
  void theActivationOutOfOrderIsToldAsOutdated() {
    publish(bySignal("s-1", "parada"));
    consume(activated, activation(4, BY_EVENT));

    try (CapturedLog log = CapturedLog.of(BindingActivatedRoute.class)) {
      consume(activated, activation(3, BY_EVENT));

      assertEquals(
          List.of(effectLine("outdated",
              "tempo=0 sinal=0 mensagem=0 agendamentosEncerrados=0")),
          log.messages());
    }
    assertEquals(4, active().getFirst().binding().version());
  }

  @Test
  void refusesAnUnknownTriggerAndAnActivationWithoutItsInstant() {
    InboxMessage unknown = activation(3, "lua");
    ObjectNode envelope = envelopeOf(3, BY_EVENT);
    envelope.remove("occurredAt");
    InboxMessage undated = read(ACTIVATED, envelope);
    envelope.put("occurredAt", "soon");
    InboxMessage unreadable = read(ACTIVATED, envelope);

    assertThrows(MalformedMessage.class, () -> activated.deliver(unknown));
    assertThrows(MalformedMessage.class, () -> activated.deliver(unreadable));
    assertThrows(MalformedMessage.class, () -> activated.deliver(undated));
    assertEquals(List.of(), active());
  }

  @Test
  void theRemovalTakesTheStartsAndTellsTheCounts() {
    publish(byCycle("s-1", "R/PT1H"), bySignal("s-2", "parada"));
    consume(activated, activation(3, BY_EVENT));
    timers.taken();
    InboxMessage message = removal(3);

    try (CapturedLog log = CapturedLog.of(BindingRemovedRoute.class)) {
      consume(removed, message);

      assertEquals(List.of("Vínculo removido: " + BINDING
          + " inícios=2 agendamentosEncerrados=1 desatualizada=false"
          + " eventId=evt-10"), log.messages());
      log.assertCorrelated("Vínculo removido", "ws-1",
          message.context().correlationId());
    }
    assertEquals(REMOVED, removed.type());
    assertEquals(List.of(), active());
    assertEquals(List.of("close k-buy@3 s-1 removed"), timers.taken());
  }

  @Test
  void theRemovalWithoutStartsIsToldWithTheCountsInZero() {
    try (CapturedLog log = CapturedLog.of(BindingRemovedRoute.class)) {
      consume(removed, removal(3));

      assertEquals(List.of("Vínculo removido: " + BINDING
          + " inícios=0 agendamentosEncerrados=0 desatualizada=false"
          + " eventId=evt-10"), log.messages());
    }
  }

  @Test
  void theRemovalOutOfOrderKeepsTheNewerBinding() {
    publish(bySignal("s-1", "parada"));
    consume(activated, activation(4, BY_EVENT));

    try (CapturedLog log = CapturedLog.of(BindingRemovedRoute.class)) {
      consume(removed, removal(3));

      assertEquals(List.of("Vínculo removido: " + BINDING
          + " inícios=0 agendamentosEncerrados=0 desatualizada=true"
          + " eventId=evt-10"), log.messages());
    }
    assertEquals(1, active().size());
  }

  @Test
  void theActivationOfADeletedWorkspaceIsConfirmedWithoutStartsOrTimers() {
    publish(byCycle("s-1", "R/PT1H"), bySignal("s-2", "parada"));
    closures.markClosed(new WorkspaceClosure(WORKSPACE, new PersonId("p-9"),
        "evt-8", StartSamples.ACTIVATED)).await().indefinitely();

    consume(activated, activation(3, BY_EVENT));

    assertEquals(List.of(), active());
    assertEquals(List.of(), timers.taken());
  }
}
