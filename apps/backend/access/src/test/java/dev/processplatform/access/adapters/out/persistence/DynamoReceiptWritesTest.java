package dev.processplatform.access.adapters.out.persistence;

import static dev.processplatform.access.adapters.out.persistence.MockedDynamo.assertFails;
import static dev.processplatform.access.adapters.out.persistence.MockedDynamo.await;
import static dev.processplatform.access.adapters.out.persistence.MockedDynamo.canceled;
import static dev.processplatform.access.adapters.out.persistence.MockedDynamo.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.DirectoryGroup;
import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.GroupId;
import dev.processplatform.access.core.domain.model.GroupKind;
import dev.processplatform.access.core.domain.model.Membership;
import dev.processplatform.access.core.domain.model.Permission;
import dev.processplatform.access.core.domain.model.Person;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.Profile;
import dev.processplatform.access.core.domain.model.Role;
import dev.processplatform.access.core.domain.model.RoleId;
import dev.processplatform.access.core.domain.model.Workspace;
import dev.processplatform.access.core.domain.model.WorkspaceDeleted;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.ReceiptContended;
import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.idempotency.NewReceipt;
import dev.processplatform.idempotency.ReceiptScope;
import dev.processplatform.outbox.IdempotencyRecord;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.Put;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;

/**
 * NOTE: cada gravação com recibo, pelo que sai na transação e pelo que cada
 * cancelamento vira. {@code versioned} são as ações que conferem a versão lida.
 */
class DynamoReceiptWritesTest {

  private static final Instant NOW = Instant.parse("2026-12-30T12:00:00Z");
  private static final WorkspaceId LEGAL = new WorkspaceId("w-1");
  private static final Workspace WORKSPACE = new Workspace(LEGAL, "Jurídico");
  private static final PersonId ANA = new PersonId("p-ana");
  private static final ExternalIdentity IDENTITY = new ExternalIdentity(
      "https://issuer.test/pool", "sub-ana");
  private static final Role READER = new Role(new RoleId("r-1"), "Leitura",
      Set.of(Permission.BOARDS_READ), 2);
  private static final Membership MEMBER = Membership.create(LEGAL, ANA,
      Set.of(READER.id()));
  private static final NewReceipt RECEIPT = new NewReceipt(
      new ReceiptScope("p-ana", new IdempotencyKey("key-1")), "hash-1", null);

  private record Write(String name, int actions, int receiptAt,
      List<Integer> versioned, Function<MockedDynamo, Uni<?>> call) {

    @Override
    public String toString() {
      return name;
    }

    String[] codes(String code, Integer... at) {
      List<Integer> chosen = Arrays.asList(at);
      return IntStream.range(0, actions)
          .mapToObj(action -> chosen.contains(action) ? code : "None")
          .toArray(String[]::new);
    }
  }

  private static List<Write> writes() {
    return List.of(
        new Write("createWorkspace", 3, 2, List.of(),
            dynamo -> workspaces(dynamo).create(WORKSPACE,
                Role.administrator(new RoleId("r-admin")), RECEIPT)),
        new Write("saveWorkspace", 2, 1, List.of(0),
            dynamo -> workspaces(dynamo).save(WORKSPACE, RECEIPT)),
        new Write("deleteWorkspace", 3, 2, List.of(0),
            dynamo -> workspaces(dynamo).delete(WORKSPACE,
                new WorkspaceDeleted(LEGAL, ANA, NOW, "req-1"), RECEIPT)),
        new Write("saveRole", 2, 1, List.of(0),
            dynamo -> roles(dynamo).save(LEGAL, READER, RECEIPT)),
        new Write("deleteRole", 2, 1, List.of(0),
            dynamo -> roles(dynamo).delete(LEGAL, READER, RECEIPT)),
        new Write("addGroup", 3, 2, List.of(),
            dynamo -> groups(dynamo).add(LEGAL, group("Fiscal"), RECEIPT)),
        new Write("replaceGroup", 2, 1, List.of(0),
            dynamo -> groups(dynamo).replace(LEGAL, group("Fiscal"),
                group("Fiscal"), RECEIPT)),
        new Write("renameGroup", 4, 3, List.of(0),
            dynamo -> groups(dynamo).replace(LEGAL, group("Fiscal"),
                group("Cobrança"), RECEIPT)),
        new Write("deleteGroup", 3, 2, List.of(0),
            dynamo -> groups(dynamo).delete(LEGAL, group("Fiscal"), RECEIPT)),
        new Write("saveMembership", 2, 1, List.of(0),
            dynamo -> memberships(dynamo).save(MEMBER, RECEIPT)),
        new Write("grantRole", 3, 1, List.of(0),
            dynamo -> memberships(dynamo).saveGranting(MEMBER,
                Set.of(READER.id()), RECEIPT)),
        new Write("removeMembership", 3, 2, List.of(0, 1),
            dynamo -> memberships(dynamo).remove(MEMBER,
                List.of(group("Fiscal")), RECEIPT)),
        new Write("registerPerson", 5, 4, List.of(),
            dynamo -> people(dynamo).register(person("ana@example.com"),
                IDENTITY, RECEIPT)),
        new Write("registerPersonWithoutEmail", 4, 3, List.of(),
            dynamo -> people(dynamo).register(person(""), IDENTITY, RECEIPT)),
        new Write("changeActive", 2, 1, List.of(),
            dynamo -> people(dynamo).changeActive(ANA, false, RECEIPT)));
  }

  private static Stream<Write> versionedWrites() {
    return writes().stream().filter(write -> !write.versioned().isEmpty());
  }

  @ParameterizedTest
  @MethodSource("writes")
  void putsTheReceiptInTheSameTransaction(Write write) {
    MockedDynamo dynamo = new MockedDynamo();
    dynamo.acceptsWrites();

    await(write.call().apply(dynamo));

    List<TransactWriteItem> sent = dynamo.transaction().transactItems();
    assertEquals(write.actions(), sent.size());
    assertEquals(List.of(write.receiptAt()), receiptPositions(sent));
    Put receipt = sent.get(write.receiptAt()).put();
    assertEquals(AttributeValue.fromS("RECEIPT#p-ana"),
        receipt.item().get("pk"));
    assertEquals(AttributeValue.fromS("KEY#key-1"), receipt.item().get("sk"));
    assertEquals(IdempotencyRecord.ABSENT_OR_EXPIRED,
        receipt.conditionExpression());
  }

  @ParameterizedTest
  @MethodSource("writes")
  void readsARefusedReceiptAsAnotherAttempt(Write write) {
    assertContended(write,
        write.codes("ConditionalCheckFailed", write.receiptAt()));
  }

  @ParameterizedTest
  @MethodSource("writes")
  void readsARefusedReceiptBeforeTheRefusedItems(Write write) {
    Integer[] every = IntStream.range(0, write.actions()).boxed()
        .toArray(Integer[]::new);

    assertContended(write, write.codes("ConditionalCheckFailed", every));
  }

  @ParameterizedTest
  @MethodSource("writes")
  void readsADisputeOnTheReceiptAsAnotherAttempt(Write write) {
    assertContended(write,
        write.codes("TransactionConflict", write.receiptAt()));
  }

  @ParameterizedTest
  @MethodSource("writes")
  void readsADisputeOnAnotherItem(Write write) {
    MockedDynamo dynamo = new MockedDynamo();
    dynamo.refusesWrites(canceled(write.codes("TransactionConflict", 0)));

    AccessError refused = assertFails(write.call().apply(dynamo));

    assertEquals(write.versioned().contains(0)
        ? AccessError.Code.PRECONDITION_FAILED
        : AccessError.Code.CONFLICT, refused.code());
  }

  @ParameterizedTest
  @MethodSource("versionedWrites")
  void readsAStaleItemAsAFailedPrecondition(Write write) {
    for (Integer action : write.versioned()) {
      MockedDynamo dynamo = new MockedDynamo();
      dynamo.refusesWrites(
          canceled(write.codes("ConditionalCheckFailed", action)));

      AccessError refused = assertFails(write.call().apply(dynamo));

      assertEquals(AccessError.Code.PRECONDITION_FAILED, refused.code());
    }
  }

  @Test
  void readsATakenGroupNameWhenTheReceiptIsFree() {
    MockedDynamo dynamo = new MockedDynamo();
    dynamo.refusesWrites(canceled("None", "ConditionalCheckFailed", "None"));

    AccessError refused = assertFails(
        groups(dynamo).add(LEGAL, group("Fiscal"), RECEIPT));

    assertEquals(AccessError.Code.GROUP_NAME_TAKEN, refused.code());
  }

  @Test
  void leavesAnInactivePersonUnchangedWhenOnlyTheUpdateIsRefused() {
    MockedDynamo dynamo = new MockedDynamo();
    dynamo.refusesWrites(canceled("ConditionalCheckFailed", "None"));

    assertFalse(await(people(dynamo).changeActive(ANA, false, RECEIPT)));
  }

  @Test
  void answersTheLinkedPersonWhenTheIdentityIsTakenAndTheReceiptIsFree() {
    MockedDynamo dynamo = new MockedDynamo();
    Person linked = person("ana@example.com");
    dynamo.refusesWrites(
        canceled("None", "ConditionalCheckFailed", "None", "None", "None"));
    dynamo.reads(
        row(IdentityLinkItem.class, IdentityLinkItem.of(IDENTITY, ANA)),
        row(PersonItem.class, PersonItem.of(linked)));

    Person answered = await(people(dynamo)
        .register(new Person(new PersonId("p-new"), linked.profile()), IDENTITY,
            RECEIPT));

    assertEquals(ANA, answered.id());
  }

  @Test
  void removesWithAsManyGroupsAsTheTransactionHolds() {
    MockedDynamo dynamo = new MockedDynamo();
    dynamo.acceptsWrites();

    await(memberships(dynamo).remove(MEMBER, groupsLeft(98), RECEIPT));

    assertEquals(100, dynamo.transaction().transactItems().size());
  }

  @Test
  void refusesTheRemovalThatLeavesNoRoomForTheReceipt() {
    MockedDynamo dynamo = new MockedDynamo();

    AccessError refused = assertFails(
        memberships(dynamo).remove(MEMBER, groupsLeft(99), RECEIPT));

    assertEquals(AccessError.Code.CONFLICT, refused.code());
    verify(dynamo.client, never())
        .transactWriteItems(any(TransactWriteItemsRequest.class));
  }

  private static void assertContended(Write write, String[] codes) {
    MockedDynamo dynamo = new MockedDynamo();
    dynamo.refusesWrites(canceled(codes));

    Uni<?> attempt = write.call().apply(dynamo);

    assertThrows(ReceiptContended.class, () -> await(attempt));
  }

  private static List<Integer> receiptPositions(List<TransactWriteItem> sent) {
    List<Integer> positions = new ArrayList<>();
    for (int action = 0; action < sent.size(); action++) {
      if (isReceipt(sent.get(action))) {
        positions.add(action);
      }
    }
    return positions;
  }

  private static boolean isReceipt(TransactWriteItem action) {
    if (action.put() == null) {
      return false;
    }
    Map<String, AttributeValue> item = action.put().item();
    return item.get("pk").s().startsWith("RECEIPT#");
  }

  private static DirectoryGroup group(String name) {
    return new DirectoryGroup(new GroupId("g-1"), GroupKind.GROUP, name,
        Set.of(ANA), 1);
  }

  private static List<DirectoryGroup> groupsLeft(int count) {
    return IntStream.range(0, count)
        .mapToObj(index -> new DirectoryGroup(new GroupId("g-" + index),
            GroupKind.GROUP, "Grupo " + index, Set.of(), 1))
        .toList();
  }

  private static Person person(String email) {
    return new Person(ANA, new Profile("Ana Souza", email));
  }

  private static DynamoWorkspaces workspaces(MockedDynamo dynamo) {
    return new DynamoWorkspaces(dynamo.enhanced, MockedDynamo.CONFIG,
        new WorkspaceOutbox(Clock.fixed(NOW, ZoneOffset.UTC), () -> "evt-1"));
  }

  private static DynamoRoles roles(MockedDynamo dynamo) {
    return new DynamoRoles(dynamo.enhanced, MockedDynamo.CONFIG);
  }

  private static DynamoGroups groups(MockedDynamo dynamo) {
    return new DynamoGroups(dynamo.enhanced, MockedDynamo.CONFIG);
  }

  private static DynamoMemberships memberships(MockedDynamo dynamo) {
    return new DynamoMemberships(dynamo.enhanced, MockedDynamo.CONFIG);
  }

  private static DynamoPeople people(MockedDynamo dynamo) {
    return new DynamoPeople(dynamo.enhanced, MockedDynamo.CONFIG);
  }
}
