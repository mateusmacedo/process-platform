package dev.processplatform.integration.floci;

import static dev.processplatform.integration.core.application.service.Scenario.ACTOR;
import static dev.processplatform.integration.core.support.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.domain.model.ActiveInboundClient;
import dev.processplatform.integration.core.domain.model.InboundAcceptance;
import dev.processplatform.integration.core.domain.model.InboundDefinition;
import dev.processplatform.integration.core.domain.model.InboundIntake;
import dev.processplatform.integration.core.domain.model.InboundIntegration;
import dev.processplatform.integration.core.domain.model.InboundKind;
import dev.processplatform.integration.core.domain.model.InboundMessage;
import dev.processplatform.integration.core.domain.model.InboundPayload;
import dev.processplatform.integration.core.domain.model.InboundReception;
import dev.processplatform.integration.core.domain.model.IntegrationId;
import dev.processplatform.integration.core.domain.model.SenderKey;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.integration.persistence.DynamoInboundAcceptances;
import dev.processplatform.integration.persistence.DynamoInboundReceptions;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.smallrye.mutiny.Uni;
import jakarta.inject.Inject;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.DeleteItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;

/**
 * A aceitação de uma mensagem de entrada contra a tabela do Floci: a outbox, a
 * recepção e a chave do remetente na mesma transação, e a repetição
 * idempotente.
 * Workspace, integração e remetente são deste teste; a limpeza apaga só o que
 * ele
 * gravou.
 */
@QuarkusTest
@Tag("floci")
@TestProfile(FlociIntegrationProfile.class)
class FlociInboundAcceptancesTest {

  private static final String TABLE = "process-platform-local-integration";
  private static final ObjectMapper JSON = new ObjectMapper();

  @Inject
  DynamoInboundAcceptances acceptances;

  @Inject
  DynamoInboundReceptions receptions;

  @Inject
  DynamoDbAsyncClient dynamo;

  private final String run = UUID.randomUUID().toString();
  private final WorkspaceId workspace = new WorkspaceId("floci-acc-" + run);
  private final Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
  private final IntegrationId integrationId = new IntegrationId(
      "int-" + run.substring(0, 8));
  private final SenderKey sender = new SenderKey(
      "pedido-" + run.substring(0, 8));
  private final InboundIntegration card = InboundIntegration.create(
      integrationId, workspace, InboundDefinition.of("Formulário",
          InboundKind.CREATE_CARD, "board-1", "column-1", true),
      "client-" + run, ACTOR, now);

  private final IntegrationId signalId = new IntegrationId(
      "sig-" + run.substring(0, 8));
  private final SenderKey signalSender = new SenderKey(
      "conta-" + run.substring(0, 8));

  @AfterEach
  void removeWhatThisRunWrote() {
    deleteAcceptedUnder(integrationId, sender);
    deleteAcceptedUnder(signalId, signalSender);
  }

  private void deleteAcceptedUnder(IntegrationId integration, SenderKey key) {
    String partition = "WS#" + workspace.value() + "#IN#" + integration.value();
    delete("WS#" + workspace.value() + "#OUTBOX#"
        + InboundMessage.eventIdOf(integration, key), "EVENT");
    for (Map<String, AttributeValue> item : query(partition)) {
      delete(item.get("pk").s(), item.get("sk").s());
    }
  }

  @Test
  void acceptWritesTheOutboxItemTheReceptionAndTheSenderKeyTogether() {
    InboundAcceptance accepted = accept(intake("Novo contato", "req-1"));

    Map<String, AttributeValue> outbox = getItem(
        "WS#" + workspace.value() + "#OUTBOX#" + accepted.messageId(), "EVENT");
    assertNotNull(outbox);
    assertEquals("card.create-requested.v1", outbox.get("type").s());
    assertEquals("integration", outbox.get("actor").s());
    assertEquals("integration", outbox.get("origin").s());
    assertEquals("1", outbox.get("aggregateVersion").n());
    assertEquals("req-1", outbox.get("correlationId").s());
    assertEquals("WS#" + workspace.value() + "#OUTBOX",
        outbox.get("gsi3pk").s());
    JsonNode body = bodyOf(outbox);
    assertEquals("board-1", body.get("boardId").asText());
    assertEquals("column-1", body.get("columnId").asText());
    assertEquals("Novo contato", body.get("title").asText());
    assertEquals("pedido-" + run.substring(0, 8),
        body.get("senderKey").asText());

    assertEquals(1, partition().stream()
        .filter(item -> item.get("sk").s().startsWith("REC#")).count());
    Map<String, AttributeValue> key = getItem(partitionKey(),
        "KEY#" + sender.value());
    assertNotNull(key);
    assertEquals(accepted.messageId(), key.get("messageId").s());
  }

  @Test
  void aSignalRunAcceptanceCarriesTheRunAsItsAggregate() {
    InboundIntegration signal = InboundIntegration.create(signalId, workspace,
        InboundDefinition.of("Pagamentos", InboundKind.SIGNAL_RUN, null, null,
            true),
        "client-s-" + run, ACTOR, now);
    InboundPayload payload = InboundPayload.parse(InboundKind.SIGNAL_RUN,
        Map.of("runId", "run-" + run, "eventName", "pagamento-confirmado"));
    InboundIntake intake = new InboundIntake(workspace, signalId, signalSender,
        payload.fingerprint(), InboundMessage.of(ActiveInboundClient.of(signal),
            signalSender, payload, "req-s", now),
        new InboundReception(now, signalSender.value(),
            InboundReception.Outcome.ACCEPTED, null, InboundKind.SIGNAL_RUN,
            payload.summary()));

    InboundAcceptance accepted = acceptances.accept(intake)
        .await().indefinitely();

    Map<String, AttributeValue> outbox = getItem(
        "WS#" + workspace.value() + "#OUTBOX#" + accepted.messageId(), "EVENT");
    assertEquals("run.external-signal-requested.v1", outbox.get("type").s());
    assertEquals("run-" + run, outbox.get("aggregateId").s());
    assertEquals("pagamento-confirmado",
        bodyOf(outbox).get("eventName").asText());
    String signalPartition = "WS#" + workspace.value() + "#IN#"
        + signalId.value();
    assertNotNull(getItem(signalPartition, "KEY#" + signalSender.value()));
  }

  @Test
  void replayWithTheSameBodyReturnsTheSameReceiptAndWritesNothingNew() {
    InboundAcceptance first = accept(intake("Novo contato", "req-1"));

    InboundAcceptance replay = accept(intake("Novo contato", "req-2"));

    assertEquals(first, replay);
    assertEquals(1, partition().stream()
        .filter(item -> item.get("sk").s().startsWith("REC#")).count());
    Map<String, AttributeValue> outbox = getItem(
        "WS#" + workspace.value() + "#OUTBOX#" + first.messageId(), "EVENT");
    assertEquals("req-1", outbox.get("correlationId").s());
  }

  @Test
  void sameKeyWithAnotherBodyIsRefusedAndNothingIsWritten() {
    InboundAcceptance first = accept(intake("Novo contato", "req-1"));

    Uni<?> pending = acceptances.accept(intake("Outro contato", "req-3"));
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.IDEMPOTENCY_KEY_REUSED, error.code());
    assertEquals(1, partition().stream()
        .filter(item -> item.get("sk").s().startsWith("REC#")).count());
    Map<String, AttributeValue> key = getItem(partitionKey(),
        "KEY#" + sender.value());
    assertEquals(first.messageId(), key.get("messageId").s());
    assertEquals("Novo contato",
        bodyOf(getItem("WS#" + workspace.value() + "#OUTBOX#"
            + first.messageId(), "EVENT")).get("title").asText());
    assertEquals(1, receptions.latest(workspace, integrationId, 10, null)
        .await().indefinitely().items().size());
  }

  private InboundAcceptance accept(InboundIntake intake) {
    return acceptances.accept(intake).await().indefinitely();
  }

  private InboundIntake intake(String title, String requestId) {
    InboundPayload payload = InboundPayload.parse(InboundKind.CREATE_CARD,
        Map.of("title", title));
    InboundMessage message = InboundMessage.of(ActiveInboundClient.of(card),
        sender, payload, requestId, now);
    return new InboundIntake(workspace, integrationId, sender,
        payload.fingerprint(), message,
        new InboundReception(now, sender.value(),
            InboundReception.Outcome.ACCEPTED, null, InboundKind.CREATE_CARD,
            payload.summary()));
  }

  private String partitionKey() {
    return "WS#" + workspace.value() + "#IN#" + integrationId.value();
  }

  private List<Map<String, AttributeValue>> partition() {
    return query(partitionKey());
  }

  private List<Map<String, AttributeValue>> query(String partition) {
    return dynamo.query(QueryRequest.builder().tableName(TABLE)
        .keyConditionExpression("pk = :pk")
        .expressionAttributeValues(Map.of(":pk",
            AttributeValue.builder().s(partition).build()))
        .build()).join().items();
  }

  private Map<String, AttributeValue> getItem(String partition, String sort) {
    Map<String, AttributeValue> item = dynamo.getItem(GetItemRequest.builder()
        .tableName(TABLE).consistentRead(true)
        .key(Map.of("pk", text(partition), "sk", text(sort))).build())
        .join().item();
    return item == null || item.isEmpty() ? null : new HashMap<>(item);
  }

  private void delete(String partition, String sort) {
    dynamo.deleteItem(DeleteItemRequest.builder().tableName(TABLE)
        .key(Map.of("pk", text(partition), "sk", text(sort))).build()).join();
  }

  private static AttributeValue text(String value) {
    return AttributeValue.builder().s(value).build();
  }

  private static JsonNode bodyOf(Map<String, AttributeValue> outbox) {
    try {
      return JSON.readTree(outbox.get("body").s());
    } catch (Exception unreadable) {
      throw new IllegalStateException(unreadable);
    }
  }
}
