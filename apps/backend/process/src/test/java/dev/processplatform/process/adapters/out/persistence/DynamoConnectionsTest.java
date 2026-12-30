package dev.processplatform.process.adapters.out.persistence;

import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.CLOCK;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.CONDITION_FAILED;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.CONFLICT;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.NONE;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.NOW;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.TABLE;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.WS;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.await;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.canceled;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.page;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.receiptImage;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.Connection;
import dev.processplatform.process.core.domain.model.ConnectionChanges;
import dev.processplatform.process.core.domain.model.ConnectionId;
import dev.processplatform.process.core.domain.model.ConnectionSettings;
import dev.processplatform.process.core.domain.model.ConnectionType;
import dev.processplatform.process.core.domain.model.RecipientDomains;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;

class DynamoConnectionsTest {

  private static final ConnectionId ID = new ConnectionId("c-1");
  private static final Instant LATER = Instant.parse("2026-12-08T13:00:00Z");

  private final MockedDynamo dynamo = new MockedDynamo();
  private DynamoConnections connections;

  @BeforeEach
  void connect() {
    DynamoReceipts receipts = new DynamoReceipts(dynamo.client, TABLE, CLOCK);
    connections = new DynamoConnections(dynamo.client, TABLE,
        new DynamoTransactions(dynamo.client, receipts));
  }

  private static Connection authenticated() {
    return Connection.create(ID, WS, new ConnectionSettings("Pedidos",
        ConnectionType.HTTP, "https://api.example.com", 5, "Idempotency-Key",
        "Authorization", 60, RecipientDomains.none()), true, NOW);
  }

  private static ProcessError.Code codeOf(Runnable failing) {
    return assertThrows(ProcessError.class, failing::run).code();
  }

  private static ConnectionChanges rename(String name) {
    return new ConnectionChanges(name, null, null, null, null, null, null, null,
        false);
  }

  /**
   * NOTE: a imagem é o item da conexão e nada além dele; o segredo mora no
   * cofre, e um atributo a mais aqui derruba a igualdade.
   */
  private static void assertImageWithoutSecret(Connection connection,
      Map<String, AttributeValue> image) {
    assertEquals(ConnectionItems.connection(connection), image);
    assertFalse(image.containsKey("secret"));
  }

  @Test
  void addsTheConnectionAndReservesItsName() {
    dynamo.acceptsWrites();

    await(connections.add(authenticated(), MockedDynamo.CONTEXT));

    List<TransactWriteItem> actions = dynamo.transaction().transactItems();
    assertEquals(3, actions.size());
    assertImageWithoutSecret(authenticated(),
        receiptImage(actions, "connection"));
    var item = actions.get(0).put().item();
    assertEquals("WS#w-1#CONNECTION#c-1", item.get("pk").s());
    assertEquals("CONNECTION", item.get("sk").s());
    assertEquals("WS#w-1#CONNECTIONS", item.get("gsi1pk").s());
    assertEquals("NAME#pedidos#c-1", item.get("gsi1sk").s());
    assertTrue(item.get("secretConfigured").bool());
    assertEquals("attribute_not_exists(pk)",
        actions.get(0).put().conditionExpression());
    assertEquals("WS#w-1#CONNECTIONNAME#pedidos",
        actions.get(1).put().item().get("pk").s());
  }

  @Test
  void refusesANameAnotherConnectionReserved() {
    dynamo.refusesWrites(canceled(NONE, CONDITION_FAILED));

    assertEquals(ProcessError.Code.CONNECTION_NAME_TAKEN,
        codeOf(() -> await(
            connections.add(authenticated(), MockedDynamo.CONTEXT))));
  }

  @Test
  void refusesAConnectionThatAlreadyExists() {
    dynamo.refusesWrites(canceled(CONDITION_FAILED, NONE));

    assertEquals(ProcessError.Code.CONFLICT,
        codeOf(() -> await(
            connections.add(authenticated(), MockedDynamo.CONTEXT))));
  }

  @Test
  void answersConflictWhenTheCreationOfTheConnectionIsDisputed() {
    dynamo.refusesWrites(canceled(NONE, CONFLICT));

    assertEquals(ProcessError.Code.CONFLICT,
        codeOf(() -> await(
            connections.add(authenticated(), MockedDynamo.CONTEXT))));
  }

  @Test
  void readsTheConnectionBackFromItsItem() {
    Connection stored = authenticated();
    dynamo.reads(ConnectionItems.connection(stored));

    Connection found = await(connections.find(WS, ID));

    assertEquals(stored, found);
    assertTrue(dynamo.get().consistentRead());
  }

  @Test
  void keepsTheRateLimitAndTheRecipientDomainsInTheItem() {
    Connection email = Connection.create(ID, WS, new ConnectionSettings(
        "Avisos", ConnectionType.EMAIL, "atendimento@example.com", 2, null,
        null, 30, RecipientDomains.of(List.of("example.com", "parceiro.com"))),
        false, NOW);
    var item = ConnectionItems.connection(email);
    dynamo.reads(item);

    Connection found = await(connections.find(WS, ID));

    assertEquals("30", item.get("ratePerMinute").n());
    assertEquals(List.of("example.com", "parceiro.com"),
        item.get("allowedRecipientDomains").l().stream()
            .map(AttributeValue::s).toList());
    assertEquals(email, found);
  }

  @Test
  void readsTheDefaultRateLimitFromAnItemWrittenBeforeIt() {
    var item = new HashMap<>(ConnectionItems.connection(authenticated()));
    item.remove("ratePerMinute");
    dynamo.reads(item);

    Connection found = await(connections.find(WS, ID));

    assertEquals(ConnectionSettings.DEFAULT_RATE_PER_MINUTE,
        found.settings().ratePerMinute());
    assertTrue(found.settings().allowedRecipientDomains().isEmpty());
  }

  @Test
  void dropsTheRecipientDomainsThatAChangeClears() {
    dynamo.acceptsWrites();
    Connection read = Connection.create(ID, WS, new ConnectionSettings(
        "Avisos", ConnectionType.EMAIL, "atendimento@example.com", 2, null,
        null, 60, RecipientDomains.of(List.of("example.com"))), false, NOW);
    Connection changed = read.change(new ConnectionChanges(null, null, null,
        null, null, null, List.of(), null, false), LATER);

    await(connections.replace(read, changed, MockedDynamo.CONTEXT));

    String expression = dynamo.transaction().transactItems().get(0).update()
        .updateExpression();
    String removed = expression.substring(expression.indexOf("REMOVE"));
    assertTrue(removed.contains("#allowedRecipientDomains"));
  }

  @Test
  void answersNullForAMissingConnection() {
    dynamo.reads(null);

    assertNull(await(connections.find(WS, ID)));
  }

  @Test
  void listsTheConnectionsOfTheWorkspaceByTheNameIndex() {
    dynamo.queryPages(
        page(List.of(ConnectionItems.connection(authenticated()))));

    List<Connection> listed = await(connections.list(WS));

    assertEquals(List.of(authenticated()), listed);
    var query = dynamo.queries().get(0);
    assertEquals("gsi1", query.indexName());
    assertEquals("WS#w-1#CONNECTIONS",
        query.expressionAttributeValues().get(":listing").s());
  }

  @Test
  void replacesTheConnectionOverTheReadRevisionAndDropsAbsentHeaders() {
    dynamo.acceptsWrites();
    Connection read = authenticated();
    Connection changed = read.change(new ConnectionChanges(null, null, 8, "",
        null, null, null, null, false), LATER);

    await(connections.replace(read, changed, MockedDynamo.CONTEXT));

    List<TransactWriteItem> actions = dynamo.transaction().transactItems();
    assertEquals(2, actions.size());
    assertImageWithoutSecret(changed, receiptImage(actions, "connection"));
    var update = actions.get(0).update();
    assertEquals("1",
        update.expressionAttributeValues().get(":was_revision").n());
    assertEquals("2", update.expressionAttributeValues().get(":revision").n());
    assertTrue(update.updateExpression().contains("REMOVE #idempotencyHeader"));
    assertFalse(update.updateExpression().contains("#inUse"));
  }

  @Test
  void movesTheNameReservationOnRename() {
    dynamo.acceptsWrites();
    Connection read = authenticated();

    Connection renamed = read.change(rename("Clientes"), LATER);

    await(connections.replace(read, renamed, MockedDynamo.CONTEXT));

    List<TransactWriteItem> actions = dynamo.transaction().transactItems();
    assertEquals(4, actions.size());
    assertImageWithoutSecret(renamed, receiptImage(actions, "connection"));
    assertEquals("WS#w-1#CONNECTIONNAME#clientes",
        actions.get(1).put().item().get("pk").s());
    assertEquals("WS#w-1#CONNECTIONNAME#pedidos",
        actions.get(2).delete().key().get("pk").s());
  }

  @Test
  void refusesARenameToATakenNameAndAChangeOverAnOldRevision() {
    Connection read = authenticated();
    Connection renamed = read.change(rename("Clientes"), LATER);
    dynamo.refusesWrites(canceled(NONE, CONDITION_FAILED, NONE));

    assertEquals(ProcessError.Code.CONNECTION_NAME_TAKEN,
        codeOf(() -> await(
            connections.replace(read, renamed, MockedDynamo.CONTEXT))));

    dynamo.refusesWrites(canceled(CONDITION_FAILED, NONE, NONE));

    assertEquals(ProcessError.Code.PRECONDITION_FAILED,
        codeOf(() -> await(
            connections.replace(read, renamed, MockedDynamo.CONTEXT))));
  }

  @Test
  void removesTheConnectionAndItsNameOnlyWhenNoVersionUsesIt() {
    dynamo.acceptsWrites();

    await(connections.remove(authenticated(), MockedDynamo.CONTEXT));

    List<TransactWriteItem> actions = dynamo.transaction().transactItems();
    assertEquals(3, actions.size());
    assertEquals(Map.of(), receiptImage(actions, "empty"));
    var delete = actions.get(0).delete();
    assertEquals("attribute_exists(pk) AND #revision = :revision"
        + " AND attribute_not_exists(#inUse)", delete.conditionExpression());
    assertEquals("inUse", delete.expressionAttributeNames().get("#inUse"));
    assertEquals("1", delete.expressionAttributeValues().get(":revision").n());
    assertEquals("WS#w-1#CONNECTIONNAME#pedidos",
        actions.get(1).delete().key().get("pk").s());
  }

  @Test
  void explainsARefusedRemovalOfAConnectionThatStillExistsAsInUse() {
    Connection read = authenticated();
    dynamo.refusesWrites(canceled(CONDITION_FAILED, NONE));
    dynamo.reads(ConnectionItems.connection(read));

    assertEquals(ProcessError.Code.CONNECTION_IN_USE,
        codeOf(() -> await(connections.remove(read, MockedDynamo.CONTEXT))));
  }

  @Test
  void explainsARefusedRemovalOfAConnectionChangedSinceTheReadAsStale() {
    Connection read = authenticated();
    dynamo.refusesWrites(canceled(CONDITION_FAILED, NONE));
    dynamo.reads(ConnectionItems
        .connection(read.change(rename("Clientes"), LATER)));

    assertEquals(ProcessError.Code.PRECONDITION_FAILED,
        codeOf(() -> await(connections.remove(read, MockedDynamo.CONTEXT))));
  }

  @Test
  void explainsARefusedRemovalOfAConnectionThatIsGoneAsNotFound() {
    dynamo.refusesWrites(canceled(CONDITION_FAILED, NONE));
    dynamo.reads(null);

    assertEquals(ProcessError.Code.CONNECTION_NOT_FOUND,
        codeOf(() -> await(
            connections.remove(authenticated(), MockedDynamo.CONTEXT))));
  }
}
