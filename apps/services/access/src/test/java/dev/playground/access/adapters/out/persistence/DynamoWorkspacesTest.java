package dev.playground.access.adapters.out.persistence;

import static dev.playground.access.adapters.out.persistence.MockedDynamo.await;
import static dev.playground.access.adapters.out.persistence.MockedDynamo.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.playground.access.core.access.domain.model.Role;
import dev.playground.access.core.access.domain.model.RoleId;
import dev.playground.access.core.access.domain.model.Workspace;
import dev.playground.access.core.access.domain.model.WorkspaceId;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.Put;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;

class DynamoWorkspacesTest {

  private static final Workspace LEGAL = new Workspace(new WorkspaceId("w-1"),
      "Jurídico");
  private static final Workspace SALES = new Workspace(new WorkspaceId("w-2"),
      "Vendas");

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoWorkspaces workspaces = new DynamoWorkspaces(
      dynamo.enhanced, MockedDynamo.CONFIG);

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
}
