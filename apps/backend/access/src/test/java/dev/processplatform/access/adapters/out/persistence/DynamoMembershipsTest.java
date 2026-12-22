package dev.processplatform.access.adapters.out.persistence;

import static dev.processplatform.access.adapters.out.persistence.MockedDynamo.await;
import static dev.processplatform.access.adapters.out.persistence.MockedDynamo.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.Membership;
import dev.processplatform.access.core.domain.model.MembershipStatus;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.RoleId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.DeleteItemRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;

class DynamoMembershipsTest {

  private static final WorkspaceId LEGAL = new WorkspaceId("w-1");
  private static final PersonId ANA = new PersonId("p-ana");
  private static final Membership ANA_IN_LEGAL = new Membership(LEGAL, ANA,
      Set.of(new RoleId("r-1"), new RoleId("r-2")), 2);

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoMemberships memberships = new DynamoMemberships(
      dynamo.enhanced, MockedDynamo.CONFIG);

  @Test
  void findsAMembership() {
    dynamo.reads(row(MembershipItem.class, MembershipItem.of(ANA_IN_LEGAL)));

    assertEquals(ANA_IN_LEGAL, await(memberships.find(LEGAL, ANA)));
  }

  @Test
  void findsAPendingMembershipWithTheDateOfTheInvitation() {
    Membership pending = Membership.invite(LEGAL, ANA,
        Set.of(new RoleId("r-1")), Instant.parse("2026-12-17T10:00:00Z"))
        .savedAs(1);
    dynamo.reads(row(MembershipItem.class, MembershipItem.of(pending)));

    assertEquals(pending, await(memberships.find(LEGAL, ANA)));
  }

  @Test
  void savesTheStatusAndTheDateOfTheInvitation() {
    Membership invited = Membership.invite(LEGAL, new PersonId("p-bia"),
        Set.of(new RoleId("r-1")), Instant.parse("2026-12-17T10:00:00Z"));
    dynamo.acceptsWrites();

    Membership saved = await(memberships.save(invited));

    assertTrue(saved.pending());
    assertEquals("PENDING", dynamo.put().item().get("status").s());
    assertEquals("2026-12-17T10:00:00Z",
        dynamo.put().item().get("invitedAt").s());
  }

  @Test
  void readsAMembershipStoredWithoutStatusAsActive() {
    Map<String, AttributeValue> legacy = new HashMap<>(
        row(MembershipItem.class, MembershipItem.of(ANA_IN_LEGAL)));
    legacy.remove("status");
    dynamo.reads(legacy);

    Membership found = await(memberships.find(LEGAL, ANA));

    assertEquals(MembershipStatus.ACTIVE, found.status());
    assertNull(found.invitedAt());
  }

  @Test
  void readsTheMembershipWithAStrongRead() {
    dynamo.reads(row(MembershipItem.class, MembershipItem.of(ANA_IN_LEGAL)));

    await(memberships.find(LEGAL, ANA));

    assertTrue(dynamo.itemRead().consistentRead());
  }

  @Test
  void findsNothingForANonMember() {
    dynamo.reads(Map.of());

    assertNull(await(memberships.find(LEGAL, ANA)));
  }

  @Test
  void listsTheMembersOfAWorkspace() {
    dynamo.queries(
        List.of(row(MembershipItem.class, MembershipItem.of(ANA_IN_LEGAL))));

    assertEquals(List.of(ANA_IN_LEGAL), await(memberships.in(LEGAL)));
    QueryRequest sent = dynamo.query();
    assertNull(sent.indexName());
    assertTrue(sent.expressionAttributeValues()
        .containsValue(AttributeValue.fromS("MEMBER#")));
  }

  @Test
  void listsTheWorkspacesOfAPersonFromTheIndex() {
    dynamo.queries(
        List.of(row(MembershipItem.class, MembershipItem.of(ANA_IN_LEGAL))));

    assertEquals(List.of(ANA_IN_LEGAL), await(memberships.of(ANA)));
    QueryRequest sent = dynamo.query();
    assertEquals("gsi1", sent.indexName());
    assertTrue(sent.expressionAttributeValues()
        .containsValue(AttributeValue.fromS("PERSON#p-ana")));
  }

  @Test
  void savesAMembershipBumpingItsVersion() {
    dynamo.acceptsWrites();

    assertEquals(3, await(memberships.save(ANA_IN_LEGAL)).version());
    assertEquals("3", dynamo.put().item().get("version").n());
  }

  @Test
  void savesANewMembershipAsItsFirstVersion() {
    Membership created = Membership.create(LEGAL, new PersonId("p-bia"),
        Set.of(new RoleId("r-1")));
    dynamo.acceptsWrites();

    assertEquals(1, await(memberships.save(created)).version());
    assertEquals("1", dynamo.put().item().get("version").n());
  }

  @Test
  void refusesAMembershipChangedSinceItWasRead() {
    dynamo.refusesWrites(
        ConditionalCheckFailedException.builder().message("stale").build());

    AccessError refused = assertThrows(AccessError.class,
        () -> await(memberships.save(ANA_IN_LEGAL)));
    assertEquals(AccessError.Code.CONFLICT, refused.code());
  }

  @Test
  void removesAMembershipOnlyIfItDidNotChange() {
    dynamo.acceptsWrites();

    await(memberships.remove(ANA_IN_LEGAL));

    DeleteItemRequest sent = dynamo.delete();
    assertEquals("#version = :version", sent.conditionExpression());
    assertEquals("2", sent.expressionAttributeValues().get(":version").n());
  }

  @Test
  void refusesRemovingAMembershipChangedSinceItWasRead() {
    dynamo.refusesWrites(
        ConditionalCheckFailedException.builder().message("stale").build());

    AccessError refused = assertThrows(AccessError.class,
        () -> await(memberships.remove(ANA_IN_LEGAL)));
    assertEquals(AccessError.Code.CONFLICT, refused.code());
  }
}
