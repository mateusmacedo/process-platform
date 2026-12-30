package dev.processplatform.integration.consumer.adapters.in.queue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import org.jboss.logging.MDC;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.integration.core.application.service.FanOutEvent;
import dev.processplatform.integration.consumer.CapturedLog;
import dev.processplatform.integration.core.application.service.InMemoryInboundIntegrations;
import dev.processplatform.integration.core.application.service.InMemoryMachineClients;
import dev.processplatform.integration.core.application.service.InMemoryWorkspaceClosures;
import dev.processplatform.integration.core.application.service.Scenario;
import dev.processplatform.integration.core.application.service.ShutDownWorkspace;
import dev.processplatform.integration.core.domain.model.DeliveryAttempt;
import dev.processplatform.integration.core.domain.model.InboundDefinition;
import dev.processplatform.integration.core.domain.model.InboundIntegration;
import dev.processplatform.integration.core.domain.model.InboundKind;
import dev.processplatform.integration.core.domain.model.IntegrationId;
import dev.processplatform.integration.core.domain.model.MachineClient;
import dev.processplatform.integration.core.domain.model.WebhookId;
import dev.processplatform.integration.core.domain.model.WebhookSubscription;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.outbox.LogContext;
import dev.processplatform.outbox.MetricLines;
import io.smallrye.mutiny.Uni;

class InboxHandlerTest {

  private static final String EVENT = "{\"detail-type\":\"card.created.v1\","
      + "\"detail\":{\"eventId\":\"evt-1\",\"workspaceId\":\"w-1\","
      + "\"correlationId\":\"corr-1\","
      + "\"occurredAt\":\"2026-12-17T11:59:00Z\",\"body\":{\"boardId\":\"b-1\","
      + "\"cardId\":\"c-1\"}}}";

  private static final Path DELETIONS = Path
      .of("../../../../packages/contracts/examples/workspace.deleted.v1");
  private static final IntegrationId INTEGRATION = new IntegrationId("int-1");

  private final InMemoryWorkspaceClosures closures = new InMemoryWorkspaceClosures();
  private final InMemoryInboundIntegrations integrations = new InMemoryInboundIntegrations();
  private final InMemoryMachineClients clients = new InMemoryMachineClients();
  private final ObjectMapper json = new ObjectMapper();
  private final Scenario scenario = new Scenario();
  private final List<DeliveryAttempt> queued = new ArrayList<>();
  private final Map<String, Object> seen = new HashMap<>();
  private boolean queueDown;
  private InboxHandler handler;

  @BeforeEach
  void subscribe() {
    scenario.store.seed(Scenario.subscription(new WebhookId("sub-1"), 1));
    integrations.refuseWritesWhen(
        workspace -> closures.stored(workspace) != null);
    scenario.store.refuseWritesWhen(
        workspace -> closures.stored(workspace) != null);
    handler = new InboxHandler(json, new FanOutEvent(scenario.store,
        scenario.store, this::publish, Scenario.CLOCK), shutDown());
  }

  private ShutDownWorkspace shutDown() {
    return new ShutDownWorkspace(closures, integrations, clients,
        scenario.store, Scenario.CLOCK);
  }

  @Test
  void measuresTheAgeOfTheEventWhenItArrives() throws Exception {
    List<String> lines = new ArrayList<>();
    Clock tenSecondsLater = Clock.fixed(
        Instant.parse("2026-12-17T11:59:10Z"), ZoneOffset.UTC);
    handler = new InboxHandler(json, new FanOutEvent(scenario.store,
        scenario.store, this::publish, Scenario.CLOCK), shutDown(),
        new MetricLines("integration-consumer", tenSecondsLater, lines::add),
        tenSecondsLater);

    run(sqsRecord("m-1", EVENT));

    assertEquals(1, lines.size());
    JsonNode age = json.readTree(lines.get(0));
    assertEquals(10000, age.path("MessageAge").asLong());
    assertEquals("card.created.v1", age.path("messageType").asText());
  }

  @Test
  void leavesNoMeasureForAMessageThatIsNotABusEvent() throws Exception {
    List<String> lines = new ArrayList<>();
    handler = new InboxHandler(json, new FanOutEvent(scenario.store,
        scenario.store, this::publish, Scenario.CLOCK), shutDown(),
        new MetricLines("integration-consumer", Scenario.CLOCK, lines::add),
        Scenario.CLOCK);

    run(sqsRecord("m-1", "{\"detail-type\":\"card.created.v1\"}"));

    assertEquals(List.of(), lines);
  }

  @Test
  void fansAValidEventOutAndReportsNoFailure() throws Exception {
    assertEquals(List.of(), failures(run(sqsRecord("m-1", EVENT))));
    assertEquals(1, queued.size());
  }

  @Test
  void reportsAMessageThatIsNotABusEventAsFailedSoItGoesToTheDlq()
      throws Exception {
    assertEquals(List.of("m-2"), failures(run(sqsRecord("m-2", "{}"))));
  }

  @Test
  void reportsAMessageWhoseBodyIsNotJsonAsFailed() throws Exception {
    assertEquals(List.of("m-3"), failures(run(sqsRecord("m-3", "não é json"))));
  }

  @Test
  void reportsAMessageWhoseFanOutFailsSoItIsDeliveredAgain() throws Exception {
    queueDown = true;

    assertEquals(List.of("m-1"), failures(run(sqsRecord("m-1", EVENT))));
  }

  @Test
  void acknowledgesAnEventTheServiceDoesNotSubscribe() throws Exception {
    String other = EVENT.replace("card.created.v1", "invoice.paid.v1");

    assertEquals(List.of(), failures(run(sqsRecord("m-4", other))));
    assertTrue(queued.isEmpty());
  }

  @Test
  void keepsGoingAfterAFailedRecord() throws Exception {
    assertEquals(List.of("m-5"), failures(run(sqsRecord("m-5", "{}"),
        sqsRecord("m-6", EVENT))));
    assertEquals(1, queued.size());
  }

  @Test
  void keepsTheKeysOfTheEventInTheLogOnlyWhileItIsHandled() throws Exception {
    run(sqsRecord("m-1", EVENT));

    assertEquals(Map.of(LogContext.WORKSPACE_ID, "w-1",
        LogContext.OPERATION_ID, "corr-1", LogContext.CARD_ID, "c-1"), seen);
    assertNull(MDC.get(LogContext.OPERATION_ID));
  }

  @ParameterizedTest
  @ValueSource(strings = {"deleted-by-person.json",
      "deleted-without-fraction.json", "with-traceparent.json"})
  void closesTheWorkspaceOfEveryValidDeletion(String example) throws Exception {
    ObjectNode detail = example("valid/" + example);
    WorkspaceId workspace = workspaceOf(detail);
    InboundIntegration seeded = seedIntegration(workspace);
    WebhookSubscription subscription = seedSubscription(workspace);

    assertEquals(List.of(),
        failures(run(sqsRecord("m-1", deletion(detail)))));

    assertNotNull(closures.stored(workspace));
    assertFalse(clients.contains(seeded.clientId()));
    assertFalse(integrations.stored(INTEGRATION).definition().enabled());
    assertFalse(scenario.store.subscription(workspace, subscription.id())
        .orElseThrow().definition().enabled());
    assertTrue(queued.isEmpty());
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
      throws Exception {
    ObjectNode detail = example("invalid/" + name);
    WorkspaceId workspace = workspaceOf(detail);
    InboundIntegration seeded = seedIntegration(workspace);
    WebhookSubscription subscription = seedSubscription(workspace);

    assertEquals(List.of("m-1"),
        failures(run(sqsRecord("m-1", deletion(detail)))));

    assertEquals(0, closures.size());
    assertTrue(clients.contains(seeded.clientId()));
    assertEquals(seeded, integrations.stored(INTEGRATION));
    assertEquals(Optional.of(subscription),
        scenario.store.subscription(workspace, subscription.id()));
    assertTrue(queued.isEmpty());
  }

  @Test
  void refusesABodyOfAnotherWorkspaceThanTheEnvelope() throws Exception {
    ObjectNode detail = deletionOfTheScenario();
    ((ObjectNode) detail.path("body")).put("workspaceId", "w-2");

    assertEquals(List.of("m-1"),
        failures(run(sqsRecord("m-1", deletion(detail)))));

    assertEquals(0, closures.size());
  }

  @Test
  void aRepeatedDeletionChangesNothing() throws Exception {
    InboundIntegration seeded = seedIntegration();
    String event = deletion(deletionOfTheScenario());
    run(sqsRecord("m-1", event));
    long revision = integrations.stored(INTEGRATION).revision();

    assertEquals(List.of(), failures(run(sqsRecord("m-2", event))));

    assertEquals(revision, integrations.stored(INTEGRATION).revision());
    assertFalse(clients.contains(seeded.clientId()));
    assertEquals(1, closures.size());
  }

  @Test
  void finishesTheShutDownThatFellAfterTheMark() throws Exception {
    seedIntegration();
    clients.failDelete();
    String event = deletion(deletionOfTheScenario());

    try (CapturedLog log = CapturedLog.of(InboxHandler.class)) {
      assertEquals(List.of("m-1"),
          failures(run(sqsRecord("m-1", event))));

      assertNotNull(closures.stored(Scenario.WORKSPACE));
      assertTrue(integrations.stored(INTEGRATION).definition().enabled());
      assertTrue(log.messages().contains("Workspace shutdown progressed"
          + " workspaceId=" + Scenario.WORKSPACE.value()
          + " erased=0 disabled=0"));
    }

    clients.stopFailing();
    assertEquals(List.of(), failures(run(sqsRecord("m-1", event))));
    assertFalse(integrations.stored(INTEGRATION).definition().enabled());
  }

  @Test
  void logsWhatTheDeletionShutDownWithoutCredentials() throws Exception {
    InboundIntegration seeded = seedIntegration();

    try (CapturedLog log = CapturedLog.of(InboxHandler.class)) {
      run(sqsRecord("m-1", deletion(deletionOfTheScenario())));

      String workspace = Scenario.WORKSPACE.value();
      assertTrue(log.messages().contains("Workspace closed workspaceId="
          + workspace + " eventId=evt-9 integrations=1 subscriptions=1"));
      assertTrue(log.messages().contains("Workspace shutdown progressed"
          + " workspaceId=" + workspace + " erased=1 disabled=2"));
      assertFalse(String.join("\n", log.messages())
          .contains(seeded.clientId()));
    }
  }

  private InboundIntegration seedIntegration() {
    return seedIntegration(Scenario.WORKSPACE);
  }

  private static WorkspaceId workspaceOf(ObjectNode detail) {
    return new WorkspaceId(detail.path("workspaceId").asText());
  }

  private WebhookSubscription seedSubscription(WorkspaceId workspace) {
    WebhookSubscription subscription = WebhookSubscription.create(workspace,
        new WebhookId("sub-9"), Scenario.definition(), "secret-ref",
        Scenario.ACTOR, Scenario.NOW);
    scenario.store.seed(subscription);
    return subscription;
  }

  private InboundIntegration seedIntegration(WorkspaceId workspace) {
    MachineClient client = clients.create("int-1", "scope").await()
        .indefinitely();
    InboundIntegration integration = InboundIntegration.create(INTEGRATION,
        workspace,
        InboundDefinition.of("Formulário", InboundKind.CREATE_CARD, "board-1",
            "column-1", true),
        client.clientId(), Scenario.ACTOR, Scenario.NOW);
    integrations.seed(integration);
    return integration;
  }

  private ObjectNode example(String name) throws Exception {
    return (ObjectNode) json
        .readTree(Files.readString(DELETIONS.resolve(name)));
  }

  private ObjectNode deletionOfTheScenario() throws Exception {
    ObjectNode detail = example("valid/deleted-by-person.json");
    detail.put("eventId", "evt-9");
    detail.put("workspaceId", Scenario.WORKSPACE.value());
    ((ObjectNode) detail.path("body")).put("workspaceId",
        Scenario.WORKSPACE.value());
    return detail;
  }

  private String deletion(ObjectNode detail) {
    ObjectNode event = json.createObjectNode();
    event.put("detail-type", "workspace.deleted.v1");
    event.set("detail", detail);
    return event.toString();
  }

  private Uni<Void> publish(DeliveryAttempt attempt) {
    for (String key : List.of(LogContext.WORKSPACE_ID,
        LogContext.OPERATION_ID, LogContext.CARD_ID)) {
      seen.put(key, MDC.get(key));
    }
    if (queueDown) {
      return Uni.createFrom().failure(new IllegalStateException("fila fora"));
    }
    queued.add(attempt);
    return Uni.createFrom().voidItem();
  }

  private ObjectNode sqsRecord(String messageId, String body) {
    ObjectNode sqsEntry = json.createObjectNode();
    sqsEntry.put("messageId", messageId);
    sqsEntry.put("body", body);
    return sqsEntry;
  }

  private JsonNode run(ObjectNode... records) throws Exception {
    ArrayNode array = json.createArrayNode();
    for (ObjectNode sqsEntry : records) {
      array.add(sqsEntry);
    }
    ObjectNode batch = json.createObjectNode();
    batch.set("Records", array);
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    handler.handleRequest(new ByteArrayInputStream(
        json.writeValueAsBytes(batch)), out, null);
    return json.readTree(out.toString(StandardCharsets.UTF_8));
  }

  private static List<String> failures(JsonNode response) {
    List<String> ids = new ArrayList<>();
    response.path("batchItemFailures")
        .forEach(item -> ids.add(item.path("itemIdentifier").asText()));
    return ids;
  }
}
