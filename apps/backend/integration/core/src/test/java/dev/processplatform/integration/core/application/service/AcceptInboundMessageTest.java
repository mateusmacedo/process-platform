package dev.processplatform.integration.core.application.service;

import static dev.processplatform.integration.core.application.service.Scenario.ACTOR;
import static dev.processplatform.integration.core.application.service.Scenario.CLOCK;
import static dev.processplatform.integration.core.application.service.Scenario.NOW;
import static dev.processplatform.integration.core.application.service.Scenario.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.domain.model.InboundAcceptance;
import dev.processplatform.integration.core.domain.model.InboundDefinition;
import dev.processplatform.integration.core.domain.model.InboundIntegration;
import dev.processplatform.integration.core.domain.model.InboundKind;
import dev.processplatform.integration.core.domain.model.InboundReception;
import dev.processplatform.integration.core.domain.model.IntegrationId;
import dev.processplatform.integration.core.domain.model.WorkspaceId;

class AcceptInboundMessageTest {

  private static final IntegrationId INTEGRATION = new IntegrationId("int-1");
  private static final String CLIENT = "client-1";
  private static final String REQUEST = "req-1";

  private final InMemoryInboundIntegrations integrations = new InMemoryInboundIntegrations();
  private final InMemoryInboundReceptions receptions = new InMemoryInboundReceptions();
  private final InMemoryInboundAcceptances acceptances = new InMemoryInboundAcceptances();
  private AcceptInboundMessage accept;

  @BeforeEach
  void setUp() {
    integrations.seed(InboundIntegration.create(INTEGRATION, WORKSPACE,
        InboundDefinition.of("Formulário do site", InboundKind.CREATE_CARD,
            "board-1", "column-1", true),
        CLIENT, ACTOR, NOW));
    accept = new AcceptInboundMessage(
        new FindActiveInboundClient(integrations), receptions, acceptances,
        CLOCK);
  }

  private AcceptInboundMessage.Command command(String key,
      Map<String, ?> body) {
    return new AcceptInboundMessage.Command(WORKSPACE, INTEGRATION, CLIENT,
        key, REQUEST, body);
  }

  private List<InboundReception> receptionsOf() {
    return receptions.latest(WORKSPACE, INTEGRATION, 10, null)
        .await().indefinitely().items();
  }

  @Test
  void acceptsACardRequestAndRecordsTheReception() {
    InboundAcceptance acceptance = accept.execute(command("order-1",
        Map.of("title", "Novo contato"))).await().indefinitely();

    assertEquals(NOW, acceptance.receivedAt());
    assertEquals(1, acceptances.written().size());
    InboundReception reception = acceptances.written().get(0).reception();
    assertEquals(InboundReception.Outcome.ACCEPTED, reception.outcome());
    assertEquals(InboundKind.CREATE_CARD, reception.kind());
    assertEquals("Novo contato", reception.summary());
  }

  @Test
  void messageTakesBoardAndColumnFromTheRegistryNotFromTheBody() {
    accept.execute(command("order-1", Map.of("title", "Novo contato",
        "description", "Pelo site"))).await().indefinitely();

    var message = acceptances.written().get(0).message();
    assertEquals("Pelo site", message.body().get("description"));
    assertEquals("card.create-requested.v1", message.type());
    assertEquals("board-1", message.body().get("boardId"));
    assertEquals("column-1", message.body().get("columnId"));
    assertEquals("Formulário do site", message.body().get("integrationName"));
    assertEquals("order-1", message.body().get("senderKey"));
    assertEquals(INTEGRATION.value(), message.aggregateId());
  }

  @Test
  void replayWithTheSameBodyReturnsTheSameAcceptanceWithoutWritingAgain() {
    InboundAcceptance first = accept.execute(command("order-1",
        Map.of("title", "Novo contato"))).await().indefinitely();

    InboundAcceptance replay = accept.execute(command("order-1",
        Map.of("title", "Novo contato"))).await().indefinitely();

    assertEquals(first, replay);
    assertEquals(1, acceptances.written().size());
  }

  @Test
  void sameKeyWithAnotherBodyIsRefusedAsReused() {
    accept.execute(command("order-1", Map.of("title", "Novo contato")))
        .await().indefinitely();

    IntegrationError error = assertThrows(IntegrationError.class,
        () -> accept.execute(command("order-1",
            Map.of("title", "Outro contato"))).await().indefinitely());

    assertEquals(IntegrationError.Code.IDEMPOTENCY_KEY_REUSED, error.code());
  }

  @Test
  void refusesAnUnknownClientWithoutRecordingAnything() {
    AcceptInboundMessage.Command unknown = new AcceptInboundMessage.Command(
        WORKSPACE, INTEGRATION, "client-x", "order-1", REQUEST,
        Map.of("title", "Novo contato"));

    IntegrationError error = assertThrows(IntegrationError.class,
        () -> accept.execute(unknown).await().indefinitely());

    assertEquals(IntegrationError.Code.FORBIDDEN, error.code());
    assertTrue(receptionsOf().isEmpty());
  }

  @Test
  void refusesARouteOfAnotherWorkspaceWithTheSameError() {
    AcceptInboundMessage.Command otherWorkspace = new AcceptInboundMessage.Command(
        new WorkspaceId("w-2"), INTEGRATION,
        CLIENT, "order-1", REQUEST, Map.of("title", "Novo contato"));

    IntegrationError error = assertThrows(IntegrationError.class,
        () -> accept.execute(otherWorkspace).await().indefinitely());

    assertEquals(IntegrationError.Code.FORBIDDEN, error.code());
    assertTrue(acceptances.written().isEmpty());
  }

  @Test
  void refusesARouteOfAnotherIntegrationOfTheSameWorkspaceWithTheSameError() {
    AcceptInboundMessage.Command otherIntegration = new AcceptInboundMessage.Command(
        WORKSPACE, new IntegrationId("int-2"),
        CLIENT, "order-1", REQUEST, Map.of("title", "Novo contato"));

    IntegrationError error = assertThrows(IntegrationError.class,
        () -> accept.execute(otherIntegration).await().indefinitely());

    assertEquals(IntegrationError.Code.FORBIDDEN, error.code());
    assertTrue(acceptances.written().isEmpty());
  }

  @Test
  void cardWithoutDescriptionLeavesTheFieldOutOfTheMessage() {
    accept.execute(command("order-1", Map.of("title", "Novo contato")))
        .await().indefinitely();

    assertFalse(acceptances.written().get(0).message().body()
        .containsKey("description"));
  }

  @Test
  void refusesADisabledIntegrationWithTheSameError() {
    integrations.seed(InboundIntegration.create(INTEGRATION, WORKSPACE,
        InboundDefinition.of("Formulário do site", InboundKind.CREATE_CARD,
            "board-1", "column-1", false),
        CLIENT, ACTOR, NOW));

    IntegrationError error = assertThrows(IntegrationError.class,
        () -> accept.execute(command("order-1",
            Map.of("title", "Novo contato"))).await().indefinitely());

    assertEquals(IntegrationError.Code.FORBIDDEN, error.code());
    assertTrue(acceptances.written().isEmpty());
  }

  @Test
  void refusesAnInvalidBodyAndRecordsTheRejection() {
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> accept.execute(command("order-1", Map.of("title", " ")))
            .await().indefinitely());

    assertEquals(IntegrationError.Code.INBOUND_MESSAGE_INVALID, error.code());
    assertEquals(1, error.fields().size());
    InboundReception rejected = receptionsOf().get(0);
    assertEquals(InboundReception.Outcome.REJECTED, rejected.outcome());
    assertEquals("order-1", rejected.senderKey());
    assertTrue(acceptances.written().isEmpty());
  }

  @Test
  void rejectedBodyDoesNotBlockALaterValidRequestWithTheSameKey() {
    assertThrows(IntegrationError.class,
        () -> accept.execute(command("order-1", Map.of("title", "")))
            .await().indefinitely());

    InboundAcceptance accepted = accept.execute(command("order-1",
        Map.of("title", "Novo contato"))).await().indefinitely();

    assertEquals(NOW, accepted.receivedAt());
    assertEquals(1, acceptances.written().size());
  }

  @Test
  void invalidSenderKeyIsRefusedBeforeAnyLookup() {
    assertThrows(IntegrationError.class,
        () -> accept.execute(command("chave com espaço",
            Map.of("title", "Novo contato"))));

    assertTrue(receptionsOf().isEmpty());
  }

  @Test
  void signalRunRefusesTheDataField() {
    integrations.seed(InboundIntegration.create(INTEGRATION, WORKSPACE,
        InboundDefinition.of("Pagamentos", InboundKind.SIGNAL_RUN, null, null,
            true),
        CLIENT, ACTOR, NOW));

    IntegrationError error = assertThrows(IntegrationError.class,
        () -> accept.execute(command("conta-1", Map.of("runId", "run-1",
            "eventName", "pagamento-confirmado", "data", Map.of())))
            .await().indefinitely());

    assertEquals(IntegrationError.Code.INBOUND_MESSAGE_INVALID, error.code());
    assertEquals("data", error.fields().get(0).name());
    assertEquals(InboundReception.Outcome.REJECTED,
        receptionsOf().get(0).outcome());
  }

  @Test
  void signalRunAcceptsRunIdAndEventNameAndAimsAtTheRun() {
    integrations.seed(InboundIntegration.create(INTEGRATION, WORKSPACE,
        InboundDefinition.of("Pagamentos", InboundKind.SIGNAL_RUN, null, null,
            true),
        CLIENT, ACTOR, NOW));

    accept.execute(command("conta-1", Map.of("runId", "run-1",
        "eventName", "pagamento-confirmado"))).await().indefinitely();

    var message = acceptances.written().get(0).message();
    assertEquals("run.external-signal-requested.v1", message.type());
    assertEquals("run-1", message.aggregateId());
    assertEquals("pagamento-confirmado", message.body().get("eventName"));
  }
}
