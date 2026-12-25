package dev.processplatform.run.worker.adapters.in.queue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.outbox.MetricLines;
import dev.processplatform.run.core.application.service.DeliverMessage;
import dev.processplatform.run.core.application.service.InMemoryRunTimeline;
import dev.processplatform.run.core.application.service.InMemoryRuns;
import dev.processplatform.run.core.application.service.PublishMessage;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.AddressedMessage;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.BindingRef;
import dev.processplatform.run.core.domain.model.BoardId;
import dev.processplatform.run.core.domain.model.CardId;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.MessageTarget;
import dev.processplatform.run.core.domain.model.MessageVerdict;
import dev.processplatform.run.core.domain.model.MessageVerdict.Accepted;
import dev.processplatform.run.core.domain.model.MessageVerdict.Rejected;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.PublishedVersion;
import dev.processplatform.run.core.domain.model.RunFact;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.StartRequest;
import dev.processplatform.run.core.domain.model.Trigger;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.MessageDestinations;
import dev.processplatform.run.worker.CapturedLog;
import io.smallrye.mutiny.Uni;

/** As três mensagens da fila que entregam uma mensagem do processo. */
class MessageRoutesTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final Duration WAIT = Duration.ofSeconds(5);
  private static final Clock CLOCK = Clock.fixed(
      Instant.parse("2026-12-10T12:00:00Z"), ZoneOffset.UTC);
  private static final String SENT = "run.message-sent.v1";
  private static final String PUBLISHED = "run.message-publication-requested.v1";
  private static final String REQUESTED = "run.message-requested.v1";
  private static final String SECRET = "Ana Confidencial";
  private static final Map<String, Object> VALUES = Map.of("cliente", SECRET);
  private static final MessageTarget FIRST = target("r-1");
  private static final MessageTarget SECOND = target("r-2");

  private final List<RunId> delivered = new ArrayList<>();
  private final List<AddressedMessage> messages = new ArrayList<>();
  private final List<MessageTarget> waits = new ArrayList<>(
      List.of(FIRST, SECOND));
  private MessageVerdict answer = new Accepted(List.of());
  private final List<String> measures = new ArrayList<>();
  private final MetricLines metrics = new MetricLines("run-worker", CLOCK,
      measures::add);
  private final PublishMessage publishMessage = new PublishMessage(
      (workspace, name) -> Uni.createFrom().item(() -> List.copyOf(waits)),
      new FirstChoice(), this::deliver);
  private final InMemoryRuns runs = new InMemoryRuns();
  private final DeliverMessage deliverMessage = new DeliverMessage(runs,
      new InMemoryRunTimeline(), this::deliver, CLOCK);

  /** Nenhuma mensagem tem destino gravado: a escolha de agora vale. */
  private static final class FirstChoice implements MessageDestinations {

    @Override
    public Uni<Optional<MessageTarget>> of(WorkspaceId workspace,
        String messageId) {
      return Uni.createFrom().item(Optional.empty());
    }

    @Override
    public Uni<MessageTarget> settle(WorkspaceId workspace, String messageId,
        MessageTarget chosen) {
      return Uni.createFrom().item(chosen);
    }
  }

  private static MessageTarget target(String run) {
    return new MessageTarget(new RunId(run), new ActivationId("token-1"));
  }

  private Uni<MessageVerdict> deliver(RunId run, AddressedMessage message) {
    return Uni.createFrom().item(() -> {
      delivered.add(run);
      messages.add(message);
      return answer;
    });
  }

  private static InboxMessage message(String type, String origin,
      ObjectNode body) {
    ObjectNode content = InboxSamples.envelope(type, "evt-9", "p-ana")
        .put("origin", origin);
    body.putObject("values").put("cliente", SECRET);
    content.set("body", body);
    return InboxMessage.parse(JSON, InboxSamples.event(type, content));
  }

  private static InboxMessage sent() {
    return message(SENT, "run", JSON.createObjectNode().put("runId", "r-1")
        .put("step", "x").put("stepName", "Avisar")
        .put("messageName", "pagamento"));
  }

  private static InboxMessage published(String workspace) {
    return message(PUBLISHED, "integration",
        JSON.createObjectNode().put("workspaceId", workspace)
            .put("integrationId", "int-01").put("integrationName", "Gateway")
            .put("senderKey", "conta-7731").put("messageName", "pagamento"));
  }

  private static InboxMessage requested() {
    return message(REQUESTED, "run",
        JSON.createObjectNode().put("runId", "r-1")
            .put("activationId", "token-1").put("messageName", "pagamento")
            .put("messageId", "k-1"));
  }

  private void consume(InboxRoute route, InboxMessage message) {
    route.deliver(message).await().atMost(WAIT);
  }

  private void storeTheRun() {
    WorkspaceId workspace = new WorkspaceId("ws-1");
    ProcessRef process = new ProcessRef("p-buy", 2);
    runs.put(workspace, ProcessRun.start(
        new StartRequest(workspace, new RunId("r-1"), new CardId("c-1"),
            new BoardId("b-1"), new BindingRef("k-buy", 3), process,
            List.of(), Trigger.COLUMN, Optional.empty()),
        Optional.of(new PublishedVersion(process, "Compras", true)),
        new Authorship(workspace, Actor.system(),
            new IdempotencyKey("evt-start"), CLOCK.instant()))
        .state());
  }

  private JsonNode onlyMeasure() throws JsonProcessingException {
    assertEquals(1, measures.size());
    return JSON.readTree(measures.getFirst());
  }

  private void assertMeasured(String type, String result, int received)
      throws JsonProcessingException {
    JsonNode measure = onlyMeasure();
    assertEquals(received, measure.path("MessageDeliveries").asInt(-1));
    assertEquals(type, measure.path("messageType").asText());
    assertEquals("pagamento", measure.path("messageName").asText());
    assertEquals(result, measure.path("result").asText());
    assertEquals("ws-1", measure.path("workspaceId").asText());
    assertFalse(measures.getFirst().contains(SECRET), measures.getFirst());
  }

  private static String line(String type, String messageId, String result,
      String counts, String run, String activation, String origin) {
    return "Mensagem do processo consumida: tipo=" + type
        + " mensagem=pagamento messageId=" + messageId + " resultado="
        + result + " " + counts + " execução=" + run + " ativação="
        + activation + " " + origin + " eventId=evt-9";
  }

  @Test
  void theSentMessageReachesTheWaitOfAnotherRun() throws Exception {
    MessageSentRoute route = new MessageSentRoute(publishMessage, metrics);

    try (CapturedLog log = CapturedLog.of(MessageReport.class)) {
      InboxMessage message = sent();
      consume(route, message);

      log.assertCorrelated("Mensagem do processo consumida", "ws-1",
          message.context().correlationId());
      assertEquals(List.of(line(SENT, "evt-9", "delivered",
          "esperas=1 receberam=1", "r-2", "token-1",
          "origem=run remetente=r-1")), log.messages());
    }
    assertEquals(SENT, route.type());
    assertEquals(List.of(new RunId("r-2")), delivered);
    assertEquals(List.of(new AddressedMessage("evt-9", "evt-9", "token-1",
        "pagamento", VALUES)), messages);
    assertMeasured(SENT, "delivered", 1);
  }

  @Test
  void theMessageNobodyAwaitsIsLoggedAndMeasuredAsZero() throws Exception {
    waits.remove(SECOND);

    try (CapturedLog log = CapturedLog.of(MessageReport.class)) {
      consume(new MessageSentRoute(publishMessage, metrics), sent());

      assertEquals(List.of(line(SENT, "evt-9", "not_waiting",
          "esperas=0 receberam=0", "null", "null",
          "origem=run remetente=r-1")), log.messages());
    }
    assertMeasured(SENT, "not_waiting", 0);
  }

  @Test
  void theMessageWithTwoWaitsIsAmbiguousAndReachesNobody() throws Exception {
    MessagePublicationRequestedRoute route = new MessagePublicationRequestedRoute(
        publishMessage, metrics);

    try (CapturedLog log = CapturedLog.of(MessageReport.class)) {
      consume(route, published("ws-1"));

      assertEquals(List.of(line(PUBLISHED, "int-01:conta-7731", "ambiguous",
          "esperas=2 receberam=0", "null", "null",
          "origem=integration remetente=int-01")), log.messages());
    }
    assertEquals(PUBLISHED, route.type());
    assertEquals(List.of(), delivered);
    assertMeasured(PUBLISHED, "ambiguous", 0);
  }

  @Test
  void thePublishedMessageIsKnownByTheKeyOfTheSender() throws Exception {
    waits.remove(SECOND);
    answer = new Accepted(List.of("cliente"));

    consume(new MessagePublicationRequestedRoute(publishMessage, metrics),
        published("ws-1"));

    assertEquals("int-01:conta-7731", messages.getFirst().messageId());
    assertEquals("evt-9", messages.getFirst().deliveryId());
    assertMeasured(PUBLISHED, "mismatched", 1);
  }

  @Test
  void refusesAPublicationForAnotherWorkspace() {
    MessagePublicationRequestedRoute route = new MessagePublicationRequestedRoute(
        publishMessage, metrics);
    InboxMessage foreign = published("ws-2");

    assertThrows(MalformedMessage.class, () -> route.deliver(foreign));
    assertEquals(List.of(), delivered);
    assertEquals(List.of(), measures);
  }

  @Test
  void theRequestedMessageReachesTheActivationItAddresses()
      throws Exception {
    storeTheRun();
    MessageRequestedRoute route = new MessageRequestedRoute(deliverMessage,
        metrics);

    try (CapturedLog log = CapturedLog.of(MessageReport.class)) {
      consume(route, requested());

      assertEquals(List.of(line(REQUESTED, "k-1", "delivered",
          "esperas=1 receberam=1", "r-1", "token-1",
          "origem=screen remetente=-")), log.messages());
    }
    assertEquals(REQUESTED, route.type());
    assertEquals(List.of(new AddressedMessage("k-1", "evt-9", "token-1",
        "pagamento", VALUES)), messages);
    assertMeasured(REQUESTED, "delivered", 1);
  }

  @Test
  void theRequestedMessageRefusedByTheEngineLeavesTheFactAndTheMeasure()
      throws Exception {
    storeTheRun();
    answer = new Rejected(Rejected.Reason.ACTIVATION_NOT_WAITING);

    consume(new MessageRequestedRoute(deliverMessage, metrics), requested());

    assertEquals(List.of("run.message-rejected.v1"),
        runs.facts().stream().map(RunFact::type).toList());
    assertMeasured(REQUESTED, "not_waiting", 0);
  }

  @Test
  void theRoutesOfTheApplicationMeasureThroughTheSharedLines() {
    assertEquals(SENT, new MessageSentRoute(publishMessage).type());
    assertEquals(PUBLISHED,
        new MessagePublicationRequestedRoute(publishMessage).type());
    assertEquals(REQUESTED, new MessageRequestedRoute(deliverMessage).type());
  }
}
