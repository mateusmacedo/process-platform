package dev.processplatform.access.adapters.out.persistence;

import static dev.processplatform.access.adapters.out.persistence.FreshReceipts.receipt;
import static dev.processplatform.access.adapters.out.persistence.MockedDynamo.await;
import static dev.processplatform.access.adapters.out.persistence.MockedDynamo.canceled;
import static dev.processplatform.access.adapters.out.persistence.MockedDynamo.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.AccessError.Code;
import dev.processplatform.access.core.domain.model.Agent;
import dev.processplatform.access.core.domain.model.AgentId;
import dev.processplatform.access.core.domain.model.AgentProfileChoice;
import dev.processplatform.access.core.domain.model.AgentScope;
import dev.processplatform.access.core.domain.model.AgentStatus;
import dev.processplatform.access.core.domain.model.ModelProvider;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.agent.profiles.domain.model.AgentAction;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;

class DynamoAgentsTest {

  private static final WorkspaceId LEGAL = new WorkspaceId("w-1");
  private static final PersonId ANA = new PersonId("p-ana");
  private static final PersonId BIA = new PersonId("p-bia");
  private static final Agent NEW = agent("Triador", ANA, 0);
  private static final Agent STORED = agent("Triador", ANA, 1);

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoAgents agents = new DynamoAgents(dynamo.enhanced,
      MockedDynamo.CONFIG);

  @Test
  void listsTheAgentsOfAWorkspaceWithAStrongRead() {
    dynamo.queries(List.of(row(AgentItem.class,
        AgentItem.of(LEGAL, STORED))));

    assertEquals(List.of(STORED), await(agents.in(LEGAL)));
    QueryRequest sent = dynamo.query();
    assertTrue(sent.consistentRead());
    assertTrue(sent.expressionAttributeValues().values().stream()
        .anyMatch(value -> "AGENT#".equals(value.s())));
  }

  @Test
  void findsAnAgentWithAStrongRead() {
    dynamo.reads(row(AgentItem.class, AgentItem.of(LEGAL, STORED)));

    assertEquals(STORED, await(agents.find(LEGAL, STORED.id())));
    assertTrue(dynamo.itemRead().consistentRead());
  }

  @Test
  void findsNothingForAnUnknownAgent() {
    dynamo.reads(Map.of());

    assertNull(await(agents.find(LEGAL, new AgentId("a-9"))));
  }

  @Test
  void addsTheAgentTheNameTheReceiptAndTheMarkTogether() {
    dynamo.acceptsWrites();

    assertEquals(STORED, await(agents.add(LEGAL, NEW, receipt())));

    List<TransactWriteItem> actions = dynamo.transaction().transactItems();
    assertEquals(4, actions.size());
    assertEquals("AGENT#a-1", actions.get(0).put().item().get("sk").s());
    assertEquals("AGENTNAME#triador",
        actions.get(1).put().item().get("sk").s());
    assertEquals("attribute_not_exists(pk)",
        actions.get(1).put().conditionExpression());
    assertEquals("MEMBER#p-ana", actions.get(3).update().key().get("sk").s());
    assertTrue(actions.get(3).update().conditionExpression()
        .startsWith("attribute_exists(pk) AND (attribute_not_exists("));
    assertTrue(actions.get(3).update().expressionAttributeValues()
        .containsValue(AttributeValue.fromS("ACTIVE")));
  }

  @Test
  void refusesANameAlreadyReserved() {
    dynamo.refusesWrites(
        canceled("None", "ConditionalCheckFailed", "None", "None"));

    assertRefused(Code.AGENT_NAME_TAKEN, agents.add(LEGAL, NEW, receipt()));
  }

  @Test
  void refusesASupervisorWhoLeftBeforeTheWrite() {
    dynamo.refusesWrites(
        canceled("None", "None", "None", "ConditionalCheckFailed"));

    Uni<?> adding = agents.add(LEGAL, NEW, receipt());
    AccessError refusal = assertThrows(AccessError.class, () -> await(adding));

    assertEquals(Code.INVALID_INPUT, refusal.code());
    assertEquals(Optional.of("supervisorId"), refusal.field());
  }

  @Test
  void replacesWithoutTouchingTheNameNorTheMarkThatDidNotChange() {
    dynamo.acceptsWrites();

    assertEquals(2,
        await(agents.replace(LEGAL, STORED, STORED, receipt())).version());

    assertEquals(2, dynamo.transaction().transactItems().size());
  }

  @Test
  void movesTheNameReservationAndMarksTheNewSupervisor() {
    dynamo.acceptsWrites();

    await(agents.replace(LEGAL, STORED, agent("Revisor", BIA, 1), receipt()));

    List<TransactWriteItem> actions = dynamo.transaction().transactItems();
    assertEquals(5, actions.size());
    assertEquals("AGENTNAME#revisor",
        actions.get(1).put().item().get("sk").s());
    assertEquals("AGENTNAME#triador", actions.get(2).delete().key().get("sk")
        .s());
    assertEquals("MEMBER#p-bia", actions.get(4).update().key().get("sk").s());
  }

  @Test
  void refusesTheNameTakenByTheRename() {
    dynamo.refusesWrites(
        canceled("None", "ConditionalCheckFailed", "None", "None"));

    assertRefused(Code.AGENT_NAME_TAKEN,
        agents.replace(LEGAL, STORED, agent("Revisor", ANA, 1), receipt()));
  }

  @Test
  void refusesASupervisorWhoLeftBeforeTheReplacement() {
    dynamo.refusesWrites(canceled("None", "None", "ConditionalCheckFailed"));

    Uni<?> replacing = agents.replace(LEGAL, STORED, agent("Triador", BIA, 1),
        receipt());
    AccessError refusal = assertThrows(AccessError.class,
        () -> await(replacing));

    assertEquals(Optional.of("supervisorId"), refusal.field());
  }

  @Test
  void failsOnAnActionThatTheCodeDoesNotKnow() {
    AgentItem item = AgentItem.of(LEGAL, STORED);
    item.setActions(List.of("fly"));
    dynamo.reads(row(AgentItem.class, item));

    Uni<?> finding = agents.find(LEGAL, STORED.id());
    assertThrows(IllegalStateException.class, () -> await(finding));
  }

  @Test
  void refusesAnAgentChangedSinceTheRead() {
    dynamo.refusesWrites(canceled("ConditionalCheckFailed", "None"));

    assertRefused(Code.PRECONDITION_FAILED,
        agents.replace(LEGAL, STORED, STORED, receipt()));
  }

  private static void assertRefused(Code code, Uni<?> write) {
    assertEquals(code,
        assertThrows(AccessError.class, () -> await(write)).code());
  }

  private static Agent agent(String name, PersonId supervisor, long version) {
    return new Agent(new AgentId("a-1"), name, supervisor,
        new AgentProfileChoice("purpose-triage", 1, "Triagem"),
        ModelProvider.ANTHROPIC,
        new AgentScope(List.of("justification"), List.of("purpose"),
            List.of(AgentAction.CONTRIBUTE)),
        AgentStatus.ACTIVE, version);
  }
}
