package dev.processplatform.access.adapters.out.persistence;

import static dev.processplatform.access.adapters.out.persistence.FreshReceipts.receipt;
import static dev.processplatform.access.adapters.out.persistence.MockedDynamo.assertFails;
import static dev.processplatform.access.adapters.out.persistence.MockedDynamo.await;
import static dev.processplatform.access.adapters.out.persistence.MockedDynamo.canceled;
import static dev.processplatform.access.adapters.out.persistence.MockedDynamo.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError.Code;
import dev.processplatform.access.core.domain.model.AgentOperators;
import dev.processplatform.access.core.domain.model.WorkspaceId;

class DynamoAgentOperatorsSettingsTest {

  private static final WorkspaceId LEGAL = new WorkspaceId("w-1");

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoAgentOperatorsSettings settings = new DynamoAgentOperatorsSettings(
      dynamo.enhanced, MockedDynamo.CONFIG);

  @Test
  void readsTheSwitchStrongly() {
    AgentOperators saved = new AgentOperators(true, 2);
    dynamo.reads(row(AgentOperatorsItem.class,
        AgentOperatorsItem.of(LEGAL, saved)));

    assertEquals(saved, await(settings.find(LEGAL)));
    assertTrue(dynamo.itemRead().consistentRead());
  }

  @Test
  void isOffWhileNeverSaved() {
    dynamo.reads(Map.of());

    assertEquals(AgentOperators.neverSaved(), await(settings.find(LEGAL)));
  }

  @Test
  void savesTheSwitchWithTheReceipt() {
    dynamo.acceptsWrites();

    AgentOperators saved = await(settings.save(LEGAL,
        new AgentOperators(true, 0), receipt()));

    assertEquals(new AgentOperators(true, 1), saved);
    assertEquals("AGENT_OPERATORS", dynamo.transaction().transactItems()
        .getFirst().put().item().get("sk").s());
    assertEquals(2, dynamo.transaction().transactItems().size());
  }

  @Test
  void refusesASwitchChangedSinceTheRead() {
    dynamo.refusesWrites(canceled("ConditionalCheckFailed", "None"));

    assertEquals(Code.PRECONDITION_FAILED, assertFails(
        settings.save(LEGAL, new AgentOperators(true, 1), receipt())).code());
  }
}
