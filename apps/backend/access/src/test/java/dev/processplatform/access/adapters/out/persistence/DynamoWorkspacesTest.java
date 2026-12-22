package dev.processplatform.access.adapters.out.persistence;

import static dev.processplatform.access.adapters.out.persistence.MockedDynamo.await;
import static dev.processplatform.access.adapters.out.persistence.MockedDynamo.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.Role;
import dev.processplatform.access.core.domain.model.RoleId;
import dev.processplatform.access.core.domain.model.Workspace;
import dev.processplatform.access.core.domain.model.WorkspaceDeleted;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Workspaces;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.CancellationReason;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.Put;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

class DynamoWorkspacesTest {

  private static final Workspace LEGAL = new Workspace(new WorkspaceId("w-1"),
      "Jurídico");
  private static final Workspace SALES = new Workspace(new WorkspaceId("w-2"),
      "Vendas");

  private static final Instant NOW = Instant.parse("2026-12-17T01:42:08Z");
  private static final WorkspaceDeleted FACT = new WorkspaceDeleted(
      LEGAL.id(), new PersonId("p-ana"), NOW, "req-1");

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoWorkspaces workspaces = new DynamoWorkspaces(
      dynamo.enhanced, MockedDynamo.CONFIG,
      new WorkspaceOutbox(Clock.fixed(NOW, ZoneOffset.UTC), () -> "evt-1"));

  private static TransactionCanceledException canceled(String... codes) {
    List<CancellationReason> reasons = Arrays.stream(codes)
        .map(code -> CancellationReason.builder().code(code).build())
        .toList();
    return TransactionCanceledException.builder().message("canceled")
        .cancellationReasons(reasons).build();
  }

  private static QueryResponse page(Map<String, AttributeValue> lastKey,
      Workspace... found) {
    List<Map<String, AttributeValue>> rows = Arrays.stream(found)
        .map(workspace -> row(WorkspaceItem.class, WorkspaceItem.of(workspace)))
        .toList();
    return QueryResponse.builder().items(rows).lastEvaluatedKey(lastKey)
        .build();
  }

  private static Map<String, AttributeValue> keyOf(Workspace workspace) {
    WorkspaceItem item = WorkspaceItem.of(workspace);
    return Map.of("gsi1pk", AttributeValue.fromS(item.getGsi1pk()), "gsi1sk",
        AttributeValue.fromS(item.getGsi1sk()), "pk",
        AttributeValue.fromS(item.getPk()), "sk",
        AttributeValue.fromS(item.getSk()));
  }

  private static String encoded(String text) {
    return Base64.getUrlEncoder().withoutPadding()
        .encodeToString(text.getBytes(StandardCharsets.UTF_8));
  }

  @Test
  void createsTheWorkspaceAndItsAdministratorTogether() {
    dynamo.acceptsWrites();

    await(workspaces.create(LEGAL, Role.administrator(new RoleId("r-admin"))));

    List<Put> written = dynamo.transaction().transactItems().stream()
        .map(TransactWriteItem::put).toList();
    assertEquals(List.of("META", "ROLE#r-admin"),
        written.stream().map(put -> put.item().get("sk").s()).toList());
    assertTrue(written.getFirst().conditionExpression()
        .contains("attribute_not_exists(pk)"));
    assertEquals("WORKSPACES", written.getFirst().item().get("gsi1pk").s());
    assertEquals("1", written.getLast().item().get("version").n());
  }

  @Test
  void ordersTheWorkspaceInTheIndexByItsNormalizedNameAndId() {
    dynamo.acceptsWrites();

    await(workspaces.create(LEGAL, Role.administrator(new RoleId("r-admin"))));

    assertEquals("NAME#jurídico#w-1", dynamo.transaction().transactItems()
        .getFirst().put().item().get("gsi1sk").s());
  }

  @Test
  void savesTheRenamedWorkspaceBumpingItsVersionAndItsIndexKey() {
    dynamo.acceptsWrites();
    Workspace read = new Workspace(LEGAL.id(), "Contencioso", 2);

    Workspace saved = await(workspaces.save(read));

    assertEquals(new Workspace(LEGAL.id(), "Contencioso", 3), saved);
    Map<String, AttributeValue> item = dynamo.put().item();
    assertEquals("3", item.get("version").n());
    assertEquals("Contencioso", item.get("name").s());
    assertEquals("NAME#contencioso#w-1", item.get("gsi1sk").s());
  }

  @Test
  void savesAWorkspaceWithoutAVersionAsItsFirstVersion() {
    dynamo.acceptsWrites();

    assertEquals(1, await(workspaces.save(LEGAL)).version());
    assertEquals("1", dynamo.put().item().get("version").n());
  }

  @Test
  void deletesInOneTransactionTheMarkedWorkspaceAndTheOutboxItem() {
    dynamo.acceptsWrites();
    Workspace read = new Workspace(LEGAL.id(), LEGAL.name(), 2);

    Workspace saved = await(workspaces.delete(read.markedDeleted(), FACT));

    assertEquals(new Workspace(LEGAL.id(), LEGAL.name(), 3, true), saved);
    List<Put> written = dynamo.transaction().transactItems().stream()
        .map(TransactWriteItem::put).toList();
    assertEquals(2, written.size());
    Map<String, AttributeValue> item = written.getFirst().item();
    assertEquals("WORKSPACE#w-1", item.get("pk").s());
    assertEquals("3", item.get("version").n());
    assertTrue(item.get("deleted").bool());
    assertFalse(item.containsKey("gsi1pk"));
    assertFalse(item.containsKey("gsi1sk"));
    assertTrue(written.getFirst().expressionAttributeValues().containsValue(
        AttributeValue.fromN("2")));
  }

  @Test
  void writesTheDeletionFactAsAPendingOutboxItemInTheEnvelope() {
    dynamo.acceptsWrites();
    Workspace read = new Workspace(LEGAL.id(), LEGAL.name(), 2);

    await(workspaces.delete(read.markedDeleted(), FACT));

    Put outbox = dynamo.transaction().transactItems().getLast().put();
    Map<String, AttributeValue> event = outbox.item();
    assertEquals("access-test", outbox.tableName());
    assertEquals("WS#w-1#OUTBOX#evt-1", event.get("pk").s());
    assertEquals("EVENT", event.get("sk").s());
    assertEquals("WS#w-1#OUTBOX", event.get("gsi3pk").s());
    assertEquals("workspace.deleted.v1", event.get("type").s());
    assertEquals("w-1", event.get("workspaceId").s());
    assertEquals("w-1", event.get("aggregateId").s());
    assertEquals("3", event.get("aggregateVersion").n());
    assertEquals("p-ana", event.get("actor").s());
    assertEquals("req-1", event.get("correlationId").s());
    assertEquals("req-1", event.get("causationId").s());
    assertEquals("access", event.get("origin").s());
    assertEquals("2026-12-17T01:42:08Z", event.get("occurredAt").s());
    assertEquals("{\"workspaceId\":\"w-1\",\"deletedBy\":\"p-ana\"}",
        event.get("body").s());
    assertEquals(Long.toString(NOW.plus(WorkspaceOutbox.LIFETIME)
        .getEpochSecond()), event.get("expiresAt").n());
    assertNull(outbox.conditionExpression());
  }

  @Test
  void refusesToDeleteAWorkspaceChangedSinceItWasRead() {
    dynamo.refusesWrites(canceled("ConditionalCheckFailed", "None"));

    AccessError refused = assertThrows(AccessError.class,
        () -> await(workspaces.delete(LEGAL.markedDeleted(), FACT)));
    assertEquals(AccessError.Code.CONFLICT, refused.code());
  }

  @Test
  void reportsADeletionDisputedByAnotherTransactionAsAConflict() {
    dynamo.refusesWrites(canceled("None", "TransactionConflict"));

    AccessError refused = assertThrows(AccessError.class,
        () -> await(workspaces.delete(LEGAL.markedDeleted(), FACT)));
    assertEquals(AccessError.Code.CONFLICT, refused.code());
  }

  @Test
  void letsAnotherCancellationOfTheDeletionThrough() {
    TransactionCanceledException other = canceled("None",
        "ConditionalCheckFailed");
    dynamo.refusesWrites(other);

    Uni<Workspace> deletion = workspaces.delete(LEGAL.markedDeleted(), FACT);

    TransactionCanceledException raised = assertThrows(
        TransactionCanceledException.class, () -> await(deletion));
    assertEquals(other.cancellationReasons(), raised.cancellationReasons());
  }

  @Test
  void findsNothingForADeletedWorkspace() {
    dynamo.reads(row(WorkspaceItem.class,
        WorkspaceItem.of(new Workspace(LEGAL.id(), LEGAL.name(), 3, true))));

    assertNull(await(workspaces.find(LEGAL.id())));
  }

  @Test
  void findsTheWorkspaceOfAnItemWrittenBeforeTheDeletedMarkExisted() {
    dynamo.reads(row(WorkspaceItem.class, WorkspaceItem.of(LEGAL)));

    assertFalse(await(workspaces.find(LEGAL.id())).deleted());
  }

  @Test
  void findsTheVersionOfAWorkspaceThatHasOne() {
    Workspace versioned = new Workspace(LEGAL.id(), LEGAL.name(), 4);
    dynamo.reads(row(WorkspaceItem.class, WorkspaceItem.of(versioned)));

    assertEquals(4, await(workspaces.find(LEGAL.id())).version());
  }

  @Test
  void refusesAWorkspaceChangedSinceItWasRead() {
    dynamo.refusesWrites(
        ConditionalCheckFailedException.builder().message("stale").build());

    AccessError refused = assertThrows(AccessError.class,
        () -> await(workspaces.save(LEGAL)));
    assertEquals(AccessError.Code.CONFLICT, refused.code());
  }

  @Test
  void findsAWorkspace() {
    dynamo.reads(row(WorkspaceItem.class, WorkspaceItem.of(LEGAL)));

    assertEquals(LEGAL, await(workspaces.find(LEGAL.id())));
  }

  @Test
  void findsNothingForAnUnknownId() {
    dynamo.reads(Map.of());

    assertNull(await(workspaces.find(LEGAL.id())));
  }

  @Test
  void listsEveryWorkspaceFromTheIndex() {
    dynamo.queries(List.of(row(WorkspaceItem.class, WorkspaceItem.of(LEGAL)),
        row(WorkspaceItem.class, WorkspaceItem.of(SALES))));

    assertEquals(List.of(LEGAL, SALES), await(workspaces.all()));
    QueryRequest sent = dynamo.query();
    assertEquals("gsi1", sent.indexName());
    assertTrue(sent.expressionAttributeValues()
        .containsValue(AttributeValue.fromS("WORKSPACES")));
  }

  @Test
  void readsOnePageOfTheIndex() {
    dynamo.queryPages(page(keyOf(SALES), LEGAL, SALES));

    Workspaces.Results found = await(
        workspaces.list(new Workspaces.Listing(null, 2)));

    assertEquals(List.of(LEGAL, SALES), found.workspaces());
    assertNotNull(found.nextCursor());
    QueryRequest sent = dynamo.queriesSent().getFirst();
    assertEquals("gsi1", sent.indexName());
    assertEquals(2, sent.limit());
    assertFalse(sent.hasExclusiveStartKey());
  }

  @Test
  void continuesFromTheCursor() {
    dynamo.queryPages(page(keyOf(SALES), LEGAL, SALES), page(null));
    String cursor = await(workspaces.list(new Workspaces.Listing(null, 2)))
        .nextCursor();

    await(workspaces.list(new Workspaces.Listing(cursor, 2)));

    assertEquals(keyOf(SALES),
        dynamo.queriesSent().getLast().exclusiveStartKey());
  }

  @Test
  void endsWithoutACursorOnTheLastPage() {
    dynamo.queryPages(page(null, LEGAL));

    assertNull(await(workspaces.list(new Workspaces.Listing(null, 20)))
        .nextCursor());
  }

  @Test
  void readsABlankCursorAsTheFirstPage() {
    dynamo.queryPages(page(Map.of(), LEGAL));

    Workspaces.Results found = await(
        workspaces.list(new Workspaces.Listing(" ", 20)));

    assertFalse(dynamo.queriesSent().getFirst().hasExclusiveStartKey());
    assertNull(found.nextCursor());
  }

  @Test
  void refusesACursorItDidNotWrite() {
    List<String> cursors = List.of("%%%", encoded("WORKSPACE#w-1"),
        encoded("NAME#vendas"), encoded("NAME##w-2"), encoded("NAME#vendas#"),
        encoded("NAME#vendas# "));
    for (String cursor : cursors) {
      AccessError error = assertThrows(AccessError.class, () -> await(
          workspaces.list(new Workspaces.Listing(cursor, 20))));
      assertEquals(AccessError.Code.INVALID_INPUT, error.code());
    }
  }
}
