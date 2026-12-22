package dev.processplatform.outbox;

import static dev.processplatform.outbox.MockedClients.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemRequest;
import software.amazon.awssdk.services.eventbridge.model.PutEventsRequestEntry;

class OutboxPublisherTest {

  private static final ObjectMapper JSON = new ObjectMapper();

  private final MockedClients clients = new MockedClients();
  private final OutboxPublisher publisher = clients.publisher();

  @Test
  void publishesTheMessageWithTheTypeAsTheDetailType() throws Exception {
    clients.busAccepts();
    clients.tableAcceptsUpdates();

    Publication outcome = await(
        publisher.publish(Samples.pending(Samples.start())));

    assertEquals(Publication.PUBLISHED, outcome);
    PutEventsRequestEntry entry = clients.entry();
    assertEquals(Samples.SETTINGS.busArn(), entry.eventBusName());
    assertEquals("dev.processplatform.board", entry.source());
    assertEquals("run.start-requested.v1", entry.detailType());
    JsonNode detail = JSON.readTree(entry.detail());
    assertEquals("e-1", detail.path("eventId").asText());
    assertEquals(8, detail.path("aggregateVersion").asInt());
    assertEquals("contract-review",
        detail.path("body").path("bindingKey").asText());
  }

  @Test
  void marksTheItemAsSentTakingItOutOfThePendingIndex() {
    clients.busAccepts();
    clients.tableAcceptsUpdates();

    await(publisher.publish(Samples.pending(Samples.start())));

    UpdateItemRequest update = clients.update();
    assertEquals("board-test", update.tableName());
    assertEquals(ItemAttributes.keyOf("WS#w-1#OUTBOX#e-1", "EVENT"),
        update.key());
    assertEquals("REMOVE #pending, #pendingSort", update.updateExpression());
    assertEquals("attribute_exists(#pending)", update.conditionExpression());
    assertEquals(Map.of("#pending", "gsi3pk", "#pendingSort", "gsi3sk"),
        update.expressionAttributeNames());
  }

  @Test
  void publishesAnInternalCommandWithoutSchema() {
    clients.busAccepts();
    clients.tableAcceptsUpdates();

    Publication outcome = await(
        publisher.publish(Samples.pending(Samples.cancel())));

    assertEquals(Publication.PUBLISHED, outcome);
    assertEquals("run.cancel-requested.v1", clients.entry().detailType());
    assertEquals("dev.processplatform.run", clients.entry().source());
  }

  @Test
  void countsAsSentWhenTheOtherPathMarkedTheItemFirst() {
    clients.busAccepts();
    clients.tableFindsTheItemAlreadySettled();

    assertEquals(Publication.PUBLISHED,
        await(publisher.publish(Samples.pending(Samples.start()))));
  }

  @Test
  void readsAnAnswerWithoutTheCountAsAccepted() {
    clients.busAnswersWithoutTheCount();
    clients.tableAcceptsUpdates();

    assertEquals(Publication.PUBLISHED,
        await(publisher.publish(Samples.pending(Samples.start()))));
  }

  @Test
  void rejectsTheMessageThatTheSchemaRefuses() {
    clients.tableAcceptsUpdates();

    Publication outcome = await(publisher
        .publish(Samples.pending(Samples.start("{\"runId\":\"r-1\"}"))));

    assertEquals(Publication.REJECTED, outcome);
    clients.nothingWasPublished();
    UpdateItemRequest update = clients.update();
    assertEquals("REMOVE #pending, #pendingSort"
        + " SET #rejectedAt = :rejectedAt, #rejection = :rejection",
        update.updateExpression());
    assertEquals("attribute_exists(#pending)", update.conditionExpression());
    assertEquals("2026-12-10T12:00:00Z",
        update.expressionAttributeValues().get(":rejectedAt").s());
    assertTrue(update.expressionAttributeValues().get(":rejection").s()
        .contains("required at /body (cardId)"));
  }

  @Test
  void rejectsTheBodyThatIsNotAnObject() {
    clients.tableAcceptsUpdates();

    Publication outcome = await(
        publisher.publish(Samples.pending(Samples.start("\"text\""))));

    assertEquals(Publication.REJECTED, outcome);
    assertEquals("body is not a JSON object", clients.update()
        .expressionAttributeValues().get(":rejection").s());
  }

  @Test
  void rejectsAMalformedItemByItsKey() {
    clients.tableAcceptsUpdates();
    Map<String, AttributeValue> item = new HashMap<>(
        Samples.pending(Samples.start()));
    item.remove("type");

    Publication outcome = await(publisher.publish(item));

    assertEquals(Publication.REJECTED, outcome);
    clients.nothingWasPublished();
    UpdateItemRequest update = clients.update();
    assertEquals(ItemAttributes.keyOf("WS#w-1#OUTBOX#e-1", "EVENT"),
        update.key());
    assertEquals("malformed outbox item",
        update.expressionAttributeValues().get(":rejection").s());
  }

  @Test
  void failsWhenTheBusRefusesTheEntry() {
    clients.busRefusesTheEntry();
    Uni<Publication> publication = publisher
        .publish(Samples.pending(Samples.start()));

    IllegalStateException failure = assertThrows(IllegalStateException.class,
        () -> await(publication));

    assertTrue(failure.getMessage().contains("InternalFailure"));
  }

  @Test
  void failsWhenTheBusIsDown() {
    clients.busFails();
    Uni<Publication> publication = publisher
        .publish(Samples.pending(Samples.start()));

    assertThrows(IllegalStateException.class, () -> await(publication));
  }

  @Test
  void needsItsDependencies() {
    assertThrows(NullPointerException.class,
        () -> new OutboxPublisher(null, clients.events, Samples.SETTINGS,
            Samples.CLOCK));
  }
}
