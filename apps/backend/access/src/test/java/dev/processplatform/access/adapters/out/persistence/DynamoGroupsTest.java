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
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.DirectoryGroup;
import dev.processplatform.access.core.domain.model.GroupId;
import dev.processplatform.access.core.domain.model.GroupKind;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.Delete;
import software.amazon.awssdk.services.dynamodb.model.Put;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

class DynamoGroupsTest {

  private static final WorkspaceId LEGAL = new WorkspaceId("w-1");
  private static final PersonId ANA = new PersonId("p-ana");
  private static final PersonId BIA = new PersonId("p-bia");
  private static final DirectoryGroup BUYER = new DirectoryGroup(
      new GroupId("g-1"), GroupKind.POSITION, "Comprador", Set.of(ANA, BIA),
      2);
  private static final AccessError.Code NAME_TAKEN = AccessError.Code.GROUP_NAME_TAKEN;

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoGroups groups = new DynamoGroups(dynamo.enhanced,
      MockedDynamo.CONFIG);

  private static void assertRefused(AccessError.Code code, Uni<?> write) {
    assertEquals(code,
        assertThrows(AccessError.class, () -> await(write)).code());
  }

  @Test
  void listsTheGroupsOfAWorkspaceWithoutTheNameReservations() {
    dynamo.queries(List.of(row(GroupItem.class, GroupItem.of(LEGAL, BUYER))));

    assertEquals(List.of(BUYER), await(groups.in(LEGAL)));
    QueryRequest sent = dynamo.query();
    assertNull(sent.indexName());
    assertTrue(sent.expressionAttributeValues().values().containsAll(
        List.of(AttributeValue.fromS("WORKSPACE#w-1"),
            AttributeValue.fromS("GROUP#"))));
  }

  @Test
  void findsAGroupWithAStrongRead() {
    dynamo.reads(row(GroupItem.class, GroupItem.of(LEGAL, BUYER)));

    assertEquals(BUYER, await(groups.find(LEGAL, BUYER.id())));
    assertTrue(dynamo.itemRead().consistentRead());
  }

  @Test
  void findsNothingForAnUnknownGroup() {
    dynamo.reads(Map.of());

    assertNull(await(groups.find(LEGAL, new GroupId("g-unknown"))));
  }

  @Test
  void addsTheGroupAndReservesItsNameTogether() {
    dynamo.acceptsWrites();
    DirectoryGroup created = DirectoryGroup.create(new GroupId("g-2"),
        GroupKind.UNIT, "Filial Sul", Set.of());

    assertEquals(created.savedAs(1),
        await(groups.add(LEGAL, created, receipt())));

    List<Put> written = dynamo.transaction().transactItems().stream()
        .map(TransactWriteItem::put).limit(2).toList();
    assertEquals(List.of("GROUP#g-2", "GROUPNAME#unit#filial sul"),
        written.stream().map(put -> put.item().get("sk").s()).toList());
    assertEquals("1", written.getFirst().item().get("version").n());
    assertEquals("g-2", written.getLast().item().get("groupId").s());
    assertTrue(written.getLast().conditionExpression()
        .contains("attribute_not_exists(pk)"));
  }

  @Test
  void refusesANameThatIsReserved() {
    dynamo.refusesWrites(canceled("None", "ConditionalCheckFailed", "None"));

    assertRefused(NAME_TAKEN, groups.add(LEGAL, BUYER, receipt()));
    assertRefused(NAME_TAKEN, groups.replace(LEGAL, BUYER,
        BUYER.changedTo("Analista", Set.of()), receipt()));
  }

  @Test
  void renamesSwappingTheReservation() {
    dynamo.acceptsWrites();
    DirectoryGroup changed = BUYER.changedTo("Analista", Set.of(ANA));

    assertEquals(changed.savedAs(3),
        await(groups.replace(LEGAL, BUYER, changed, receipt())));

    List<TransactWriteItem> sent = dynamo.transaction().transactItems();
    assertEquals(4, sent.size());
    Put group = sent.getFirst().put();
    assertEquals("Analista", group.item().get("name").s());
    assertEquals("3", group.item().get("version").n());
    assertTrue(group.expressionAttributeValues()
        .containsValue(AttributeValue.fromN("2")));
    assertEquals("GROUPNAME#position#analista",
        sent.get(1).put().item().get("sk").s());
    assertEquals("GROUPNAME#position#comprador",
        sent.get(2).delete().key().get("sk").s());
  }

  @Test
  void changesOnlyThePeopleWithoutTouchingTheReservation() {
    dynamo.acceptsWrites();
    DirectoryGroup changed = BUYER.changedTo("COMPRADOR", Set.of(BIA));

    assertEquals(changed.savedAs(3),
        await(groups.replace(LEGAL, BUYER, changed, receipt())));

    List<TransactWriteItem> written = dynamo.transaction().transactItems();
    assertEquals(2, written.size());
    Put sent = written.getFirst().put();
    assertEquals(List.of(AttributeValue.fromS("p-bia")),
        sent.item().get("members").l());
    assertEquals("3", sent.item().get("version").n());
  }

  @Test
  void refusesAGroupChangedSinceItWasRead() {
    dynamo.refusesWrites(
        canceled("ConditionalCheckFailed", "None"));
    assertRefused(AccessError.Code.PRECONDITION_FAILED,
        groups.replace(LEGAL, BUYER,
            BUYER.changedTo("Comprador", Set.of()), receipt()));

    dynamo.refusesWrites(
        canceled("ConditionalCheckFailed", "None", "None", "None"));
    assertRefused(AccessError.Code.PRECONDITION_FAILED,
        groups.replace(LEGAL, BUYER,
            BUYER.changedTo("Analista", Set.of()), receipt()));
    assertRefused(AccessError.Code.PRECONDITION_FAILED,
        groups.delete(LEGAL, BUYER, receipt()));
  }

  @Test
  void deletesTheGroupAndItsReservationTogether() {
    dynamo.acceptsWrites();

    await(groups.delete(LEGAL, BUYER, receipt()));

    List<Delete> deleted = dynamo.transaction().transactItems().stream()
        .map(TransactWriteItem::delete).limit(2).toList();
    assertEquals(List.of("GROUP#g-1", "GROUPNAME#position#comprador"),
        deleted.stream().map(delete -> delete.key().get("sk").s()).toList());
    assertEquals("#version = :version",
        deleted.getFirst().conditionExpression());
    assertEquals("2", deleted.getFirst().expressionAttributeValues()
        .get(":version").n());
  }

  @Test
  void letsAnotherFailureThrough() {
    dynamo.refusesWrites(canceled("None", "ThrottlingError", "None"));
    Uni<DirectoryGroup> throttled = groups.add(LEGAL, BUYER, receipt());
    assertThrows(TransactionCanceledException.class, () -> await(throttled));

    dynamo.refusesWrites(new IllegalStateException("fora do ar"));
    Uni<DirectoryGroup> offline = groups.add(LEGAL, BUYER, receipt());
    assertThrows(IllegalStateException.class, () -> await(offline));
  }
}
