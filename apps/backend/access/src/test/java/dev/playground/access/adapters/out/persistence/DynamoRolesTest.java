package dev.playground.access.adapters.out.persistence;

import static dev.playground.access.adapters.out.persistence.MockedDynamo.await;
import static dev.playground.access.adapters.out.persistence.MockedDynamo.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.playground.access.core.AccessError;
import dev.playground.access.core.access.domain.model.Permission;
import dev.playground.access.core.access.domain.model.Role;
import dev.playground.access.core.access.domain.model.RoleId;
import dev.playground.access.core.access.domain.model.WorkspaceId;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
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
}
