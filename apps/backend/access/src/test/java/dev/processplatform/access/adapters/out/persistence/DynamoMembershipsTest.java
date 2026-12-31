package dev.processplatform.access.adapters.out.persistence;

import software.amazon.awssdk.services.dynamodb.model.Update;
import static dev.processplatform.access.adapters.out.persistence.FreshReceipts.receipt;
import static dev.processplatform.access.adapters.out.persistence.MockedDynamo.assertFails;
import static dev.processplatform.access.adapters.out.persistence.MockedDynamo.await;
import static dev.processplatform.access.adapters.out.persistence.MockedDynamo.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.DirectoryGroup;
import dev.processplatform.access.core.domain.model.GroupId;
import dev.processplatform.access.core.domain.model.GroupKind;
import dev.processplatform.access.core.domain.model.MemberAttributes;
import dev.processplatform.access.core.domain.model.Membership;
import dev.processplatform.access.core.domain.model.MembershipStatus;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.RoleId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.Delete;
import software.amazon.awssdk.services.dynamodb.model.Put;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;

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
  void keepsTheAttributesOfTheMember() {
    Membership described = ANA_IN_LEGAL.withAttributes(
        new MemberAttributes(Map.of("regiao", "Sul", "filial", "Curitiba")));
    dynamo.reads(row(MembershipItem.class, MembershipItem.of(described)));
    dynamo.acceptsWrites();

    await(memberships.save(described));

    assertEquals(described, await(memberships.find(LEGAL, ANA)));
    assertEquals(Map.of("regiao", AttributeValue.fromS("Sul"), "filial",
        AttributeValue.fromS("Curitiba")),
        dynamo.put().item().get("attributes").m());
  }

  @Test
  void readsAMembershipStoredBeforeTheDirectoryAsHavingNoAttributes() {
    Map<String, AttributeValue> legacy = row(MembershipItem.class,
        MembershipItem.of(ANA_IN_LEGAL));
    dynamo.reads(legacy);

    assertFalse(legacy.containsKey("attributes"));
    assertEquals(MemberAttributes.none(),
        await(memberships.find(LEGAL, ANA)).attributes());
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

    AccessError refused = assertFails(memberships.save(ANA_IN_LEGAL));
    assertEquals(AccessError.Code.CONFLICT, refused.code());
  }

  @Test
  void removesAMembershipOnlyIfItDidNotChange() {
    dynamo.acceptsWrites();

    await(memberships.remove(ANA_IN_LEGAL, List.of(), receipt()));

    List<TransactWriteItem> sent = dynamo.transaction().transactItems();
    assertEquals(2, sent.size());
    Delete member = sent.getFirst().delete();
    assertEquals(AttributeValue.fromS("MEMBER#p-ana"), member.key().get("sk"));
    assertEquals(
        "#version = :version AND attribute_not_exists(supervisionMark)",
        member.conditionExpression());
    assertEquals("2", member.expressionAttributeValues().get(":version").n());
  }

  @Test
  void savesTheGroupsThePersonLeftInTheSameTransaction() {
    dynamo.acceptsWrites();

    await(memberships.remove(ANA_IN_LEGAL, groups(2), receipt()));

    List<TransactWriteItem> sent = dynamo.transaction().transactItems();
    assertEquals(4, sent.size());
    Put first = sent.get(1).put();
    assertEquals("WORKSPACE#w-1", first.item().get("pk").s());
    assertEquals("GROUP#g-0", first.item().get("sk").s());
    assertEquals("5", first.item().get("version").n());
    assertTrue(first.expressionAttributeValues()
        .containsValue(AttributeValue.fromN("4")));
    assertEquals("GROUP#g-1", sent.get(2).put().item().get("sk").s());
  }

  @Test
  void refusesRemovingAMembershipOrLeavingAGroupChangedSinceTheRead() {
    for (String[] reasons : List.of(
        new String[]{"ConditionalCheckFailed", "None", "None"},
        new String[]{"None", "ConditionalCheckFailed", "None"},
        new String[]{"None", "TransactionConflict", "None"})) {
      dynamo.refusesWrites(MockedDynamo.canceled(reasons));

      AccessError refused = assertFails(
          memberships.remove(ANA_IN_LEGAL, groups(1), receipt()));
      assertEquals(AccessError.Code.PRECONDITION_FAILED, refused.code());
    }
  }

  @Test
  void refusesToLeaveMoreGroupsThanATransactionHolds() {
    dynamo.acceptsWrites();
    List<DirectoryGroup> most = groups(DynamoMemberships.MAX_GROUPS_LEFT);
    List<DirectoryGroup> tooMany = groups(
        DynamoMemberships.MAX_GROUPS_LEFT + 1);

    AccessError refused = assertFails(
        memberships.remove(ANA_IN_LEGAL, tooMany, receipt()));
    await(memberships.remove(ANA_IN_LEGAL, most, receipt()));

    assertEquals(AccessError.Code.CONFLICT, refused.code());
    assertEquals(100, dynamo.transaction().transactItems().size());
  }

  private static List<DirectoryGroup> groups(int howMany) {
    return IntStream.range(0, howMany)
        .mapToObj(index -> new DirectoryGroup(new GroupId("g-" + index),
            GroupKind.GROUP, "Grupo " + index, Set.of(), 4))
        .toList();
  }

  @Test
  void marksEveryGrantedRoleInTheTransaction() {
    dynamo.acceptsWrites();

    await(memberships.saveGranting(ANA_IN_LEGAL,
        Set.of(new RoleId("r-9")), receipt()));

    Update mark = dynamo.transaction().transactItems().get(2).update();
    assertEquals(AttributeValue.fromS("ROLE#r-9"), mark.key().get("sk"));
    assertEquals("attribute_exists(pk)", mark.conditionExpression());
  }

  @Test
  void refusesGrantingARoleDeletedSinceItWasRead() {
    dynamo.refusesWrites(
        MockedDynamo.canceled("None", "None", "ConditionalCheckFailed"));

    AccessError refused = assertFails(memberships.saveGranting(ANA_IN_LEGAL,
        Set.of(new RoleId("r-9")), receipt()));

    assertEquals(AccessError.Code.CONFLICT, refused.code());
  }
}
