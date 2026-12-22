package dev.processplatform.access.adapters.out.persistence;

import static dev.processplatform.access.adapters.out.persistence.MockedDynamo.await;
import static dev.processplatform.access.adapters.out.persistence.MockedDynamo.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.Permission;
import dev.processplatform.access.core.domain.model.Role;
import dev.processplatform.access.core.domain.model.RoleId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.DeleteItemRequest;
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

    assertEquals(3, await(roles.save(LEGAL, READER)).version());
    assertEquals("3", dynamo.put().item().get("version").n());
  }

  @Test
  void savesANewRoleAsItsFirstVersion() {
    Role created = Role.create(new RoleId("r-2"), "Execução",
        Set.of(Permission.EXECUTIONS_START));
    dynamo.acceptsWrites();

    assertEquals(1, await(roles.save(LEGAL, created)).version());
    assertEquals("1", dynamo.put().item().get("version").n());
  }

  @Test
  void refusesARoleChangedSinceItWasRead() {
    dynamo.refusesWrites(
        ConditionalCheckFailedException.builder().message("stale").build());

    AccessError refused = assertThrows(AccessError.class,
        () -> await(roles.save(LEGAL, READER)));
    assertEquals(AccessError.Code.CONFLICT, refused.code());
  }

  @Test
  void deletesARoleOnlyIfItDidNotChange() {
    dynamo.acceptsWrites();

    await(roles.delete(LEGAL, READER));

    DeleteItemRequest sent = dynamo.delete();
    assertEquals(AttributeValue.fromS("WORKSPACE#w-1"),
        sent.key().get("pk"));
    assertEquals(AttributeValue.fromS("ROLE#r-1"), sent.key().get("sk"));
    assertEquals("#version = :version", sent.conditionExpression());
    assertEquals("2", sent.expressionAttributeValues().get(":version").n());
  }

  @Test
  void refusesDeletingARoleChangedSinceItWasRead() {
    dynamo.refusesWrites(
        ConditionalCheckFailedException.builder().message("stale").build());

    AccessError refused = assertThrows(AccessError.class,
        () -> await(roles.delete(LEGAL, READER)));
    assertEquals(AccessError.Code.CONFLICT, refused.code());
  }
}
