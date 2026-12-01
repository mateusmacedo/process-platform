package dev.playground.access.adapters.out.persistence;

import static dev.playground.access.adapters.out.persistence.MockedDynamo.await;
import static dev.playground.access.adapters.out.persistence.MockedDynamo.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.playground.access.core.AccessError;
import dev.playground.access.core.access.domain.model.Role;
import dev.playground.access.core.access.domain.model.RoleId;
import dev.playground.access.core.access.domain.model.Workspace;
import dev.playground.access.core.access.domain.model.WorkspaceId;
import dev.playground.access.core.access.domain.port.out.Workspaces;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.Put;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;

class DynamoWorkspacesTest {

  private static final Workspace LEGAL = new Workspace(new WorkspaceId("w-1"),
      "Jurídico");
  private static final Workspace SALES = new Workspace(new WorkspaceId("w-2"),
      "Vendas");

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoWorkspaces workspaces = new DynamoWorkspaces(
      dynamo.enhanced, MockedDynamo.CONFIG);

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
    assertEquals("attribute_not_exists(pk)",
        written.getFirst().conditionExpression());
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
