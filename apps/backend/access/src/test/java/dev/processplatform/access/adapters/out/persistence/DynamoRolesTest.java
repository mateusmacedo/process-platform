package dev.processplatform.access.adapters.out.persistence;

import java.util.Map;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;
import software.amazon.awssdk.services.dynamodb.model.CancellationReason;
import static dev.processplatform.access.adapters.out.persistence.FreshReceipts.receipt;
import static dev.processplatform.access.adapters.out.persistence.MockedDynamo.assertFails;
import static dev.processplatform.access.adapters.out.persistence.MockedDynamo.await;
import static dev.processplatform.access.adapters.out.persistence.MockedDynamo.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.Permission;
import dev.processplatform.access.core.domain.model.Role;
import dev.processplatform.access.core.domain.model.RoleId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.Delete;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;

class DynamoRolesTest {

  private static final WorkspaceId LEGAL = new WorkspaceId("w-1");
  private static final Role READER = new Role(new RoleId("r-1"), "Leitura",
      Set.of(Permission.BOARDS_READ, Permission.TASKS_READ), 2);

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoRoles roles = new DynamoRoles(dynamo.enhanced,
      MockedDynamo.CONFIG);

  @Test
  void listsTheRolesOfAWorkspace() {
    dynamo.queries(List.of(row(RoleItem.class, RoleItem.of(LEGAL, READER))));

    assertEquals(List.of(READER), await(roles.in(LEGAL)));
    QueryRequest sent = dynamo.query();
    assertNull(sent.indexName());
    assertTrue(sent.expressionAttributeValues().values().containsAll(
        List.of(AttributeValue.fromS("WORKSPACE#w-1"),
            AttributeValue.fromS("ROLE#"))));
  }

  @Test
  void savesARoleBumpingItsVersion() {
    dynamo.acceptsWrites();

    assertEquals(3, await(roles.save(LEGAL, READER, receipt())).version());
    assertEquals("3", dynamo.transaction().transactItems().getFirst().put()
        .item().get("version").n());
  }

  @Test
  void savesANewRoleAsItsFirstVersion() {
    Role created = Role.create(new RoleId("r-2"), "Execução",
        Set.of(Permission.EXECUTIONS_START));
    dynamo.acceptsWrites();

    assertEquals(1, await(roles.save(LEGAL, created, receipt())).version());
    assertEquals("1", dynamo.transaction().transactItems().getFirst().put()
        .item().get("version").n());
  }

  @Test
  void refusesARoleChangedSinceItWasRead() {
    dynamo.refusesWrites(
        MockedDynamo.canceled("ConditionalCheckFailed", "None"));

    AccessError refused = assertFails(roles.save(LEGAL, READER, receipt()));
    assertEquals(AccessError.Code.PRECONDITION_FAILED, refused.code());
  }

  @Test
  void deletesARoleOnlyIfItDidNotChange() {
    dynamo.acceptsWrites();

    await(roles.delete(LEGAL, READER, receipt()));

    Delete sent = dynamo.transaction().transactItems().getFirst().delete();
    assertEquals(AttributeValue.fromS("WORKSPACE#w-1"),
        sent.key().get("pk"));
    assertEquals(AttributeValue.fromS("ROLE#r-1"), sent.key().get("sk"));
    assertEquals("#version = :version AND attribute_not_exists(assignmentMark)",
        sent.conditionExpression());
    assertEquals("2", sent.expressionAttributeValues().get(":version").n());
  }

  @Test
  void refusesDeletingARoleChangedSinceItWasRead() {
    dynamo.refusesWrites(
        MockedDynamo.canceled("ConditionalCheckFailed", "None"));

    AccessError refused = assertFails(roles.delete(LEGAL, READER, receipt()));
    assertEquals(AccessError.Code.PRECONDITION_FAILED, refused.code());
  }

  @Test
  void refusesDeletingARoleAssignedSinceItWasRead() {
    CancellationReason assigned = CancellationReason.builder()
        .code("ConditionalCheckFailed")
        .item(Map.of("version", AttributeValue.fromN("2"))).build();
    CancellationReason untouched = CancellationReason.builder().code("None")
        .build();
    dynamo.refusesWrites(TransactionCanceledException.builder()
        .message("canceled").cancellationReasons(assigned, untouched).build());

    AccessError refused = assertFails(roles.delete(LEGAL, READER, receipt()));

    assertEquals(AccessError.Code.ROLE_IN_USE, refused.code());
  }
}
