package dev.processplatform.access.adapters.out.persistence;

import static dev.processplatform.access.adapters.out.persistence.FreshReceipts.receipt;
import static dev.processplatform.access.adapters.out.persistence.MockedDynamo.await;
import static dev.processplatform.access.adapters.out.persistence.MockedDynamo.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.Person;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.Profile;
import dev.processplatform.access.core.domain.port.out.People;
import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.idempotency.NewReceipt;
import dev.processplatform.idempotency.ReceiptScope;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.model.Update;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.Put;
import software.amazon.awssdk.services.dynamodb.model.ScanRequest;
import software.amazon.awssdk.services.dynamodb.model.ScanResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemRequest;

class DynamoPeopleTest {

  private static final ExternalIdentity ANA_LOGIN = new ExternalIdentity(
      "https://issuer.test/pool", "sub-ana");
  private static final Person ANA = new Person(new PersonId("p-ana"),
      new Profile("Ana", "ana@example.com"));

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoPeople people = new DynamoPeople(dynamo.enhanced,
      MockedDynamo.CONFIG);

  @Test
  void findsAPersonById() {
    dynamo.reads(row(PersonItem.class, PersonItem.of(ANA)));

    assertEquals(ANA, await(people.find(ANA.id())));
  }

  @Test
  void findsNoOneForAnUnknownId() {
    dynamo.reads(Map.of());

    assertNull(await(people.find(ANA.id())));
  }

  @Test
  void findsAPersonByTheirIdentity() {
    dynamo.reads(
        row(IdentityLinkItem.class, IdentityLinkItem.of(ANA_LOGIN, ANA.id())),
        row(PersonItem.class, PersonItem.of(ANA)));

    assertEquals(ANA, await(people.findByIdentity(ANA_LOGIN)));
  }

  @Test
  void findsNoOneForAnUnlinkedIdentity() {
    dynamo.reads(Map.of());

    assertNull(await(people.findByIdentity(ANA_LOGIN)));
  }

  @Test
  void registersThePersonAndTheLinkOnlyIfBothAreNew() {
    dynamo.acceptsWrites();

    assertEquals(ANA, await(people.register(ANA, ANA_LOGIN)));
    List<Put> written = dynamo.transaction().transactItems().stream()
        .map(TransactWriteItem::put).toList();
    assertEquals(
        List.of("PERSON#p-ana", "IDENTITY#https://issuer.test/pool#sub-ana",
            "PERSON#p-ana", "EMAIL#ana@example.com"),
        written.stream().map(put -> put.item().get("pk").s()).toList());
    assertEquals(List.of("PROFILE", "LINK", "IDENTITY", "LINK"),
        written.stream().map(put -> put.item().get("sk").s()).toList());
    assertEquals(
        Arrays.asList("attribute_not_exists(pk)", "attribute_not_exists(pk)",
            "attribute_not_exists(pk)", null),
        written.stream().map(Put::conditionExpression).toList());
  }

  @Test
  void findsTheIdentityTheyAreLinkedTo() {
    dynamo.reads(row(PersonIdentityItem.class,
        PersonIdentityItem.of(ANA.id(), ANA_LOGIN)));

    assertEquals(ANA_LOGIN, await(people.identityOf(ANA.id())));
  }

  @Test
  void findsNoIdentityForAPersonWithoutTheWayBack() {
    dynamo.reads(Map.of());

    assertNull(await(people.identityOf(ANA.id())));
  }

  @Test
  void keepsWhoWasLinkedFirstWhenTwoRegistrationsRace() {
    Person newcomer = new Person(new PersonId("p-other"),
        new Profile("Ana", ""));
    dynamo.refusesWrites(TransactionCanceledException.builder()
        .message("ConditionalCheckFailed").build());
    dynamo.reads(
        row(IdentityLinkItem.class, IdentityLinkItem.of(ANA_LOGIN, ANA.id())),
        row(PersonItem.class, PersonItem.of(ANA)));

    assertEquals(ANA, await(people.register(newcomer, ANA_LOGIN)));
  }

  @Test
  void failsWhenARaceLeavesTheIdentityUnlinked() {
    dynamo.refusesWrites(TransactionCanceledException.builder()
        .message("ConditionalCheckFailed").build());
    dynamo.reads(Map.of());
    Uni<Person> registering = people.register(ANA, ANA_LOGIN);

    assertThrows(IllegalStateException.class, () -> await(registering));
  }

  @Test
  void findsThePersonLinkedAtTheSameInstantByAnotherPath() {
    dynamo.refusesWrites(TransactionCanceledException.builder()
        .message("ConditionalCheckFailed").build());
    dynamo.readsOnlyStrongly(
        row(IdentityLinkItem.class, IdentityLinkItem.of(ANA_LOGIN, ANA.id())),
        row(PersonItem.class, PersonItem.of(ANA)));

    assertEquals(ANA, await(people.register(ANA, ANA_LOGIN)));
  }

  @Test
  void findsThePersonLinkedAtTheSameInstantAsAKeyedRegistration() {
    dynamo.refusesWrites(MockedDynamo.canceled("None",
        "ConditionalCheckFailed", "None", "None", "None"));
    dynamo.readsOnlyStrongly(
        row(IdentityLinkItem.class, IdentityLinkItem.of(ANA_LOGIN, ANA.id())),
        row(PersonItem.class, PersonItem.of(ANA)));
    NewReceipt receipt = new NewReceipt(
        new ReceiptScope("p-root", new IdempotencyKey("key-1")),
        "hash", null);

    assertEquals(ANA, await(people.register(ANA, ANA_LOGIN, receipt)));
  }

  @Test
  void readsTheLatestStateOfAPersonWithAStrongRead() {
    dynamo.readsOnlyStrongly(row(PersonItem.class,
        PersonItem.of(new Person(ANA.id(), ANA.profile(), false))));

    assertFalse(await(people.findLatest(ANA.id())).active());
  }

  @Test
  void updatesTheProfile() {
    Person renamed = new Person(ANA.id(),
        new Profile("Ana Maria", "ana@example.com"));
    dynamo.acceptsUpdates();
    dynamo.acceptsWrites();

    assertEquals(renamed, await(people.updateProfile(renamed)));
    UpdateItemRequest sent = dynamo.update();
    assertEquals("Ana Maria", sent.expressionAttributeValues().values()
        .stream().filter(value -> "Ana Maria".equals(value.s())).findFirst()
        .orElseThrow().s());
    assertFalse(sent.expressionAttributeNames().containsValue("active"));
  }

  @Test
  void deactivatesAPersonOnlyWhenTheyAreStillActive() {
    dynamo.acceptsWrites();

    assertTrue(await(people.changeActive(ANA.id(), false, receipt())));

    Update sent = dynamo.transaction().transactItems().getFirst().update();
    assertTrue(sent.expressionAttributeNames().containsValue("active"));
    assertTrue(sent.conditionExpression().contains("attribute_exists(pk)"));
    assertTrue(sent.conditionExpression().contains("attribute_not_exists"));
    assertTrue(sent.expressionAttributeValues().values().stream()
        .anyMatch(value -> Boolean.FALSE.equals(value.bool())));
  }

  @Test
  void reactivatesAPersonOnlyWhenTheyAreInactive() {
    dynamo.acceptsWrites();

    assertTrue(await(people.changeActive(ANA.id(), true, receipt())));

    Update sent = dynamo.transaction().transactItems().getFirst().update();
    assertFalse(sent.conditionExpression().contains("attribute_not_exists"));
    assertTrue(sent.expressionAttributeValues().values().stream()
        .anyMatch(value -> Boolean.TRUE.equals(value.bool())));
  }

  @Test
  void reportsThatThePersonWasAlreadyInTheRequestedState() {
    dynamo.refusesWrites(
        MockedDynamo.canceled("ConditionalCheckFailed", "None"));

    assertFalse(await(people.changeActive(ANA.id(), false, receipt())));
  }

  @Test
  void failsWhenTheChangeOfStateFailsForAnotherReason() {
    dynamo.refusesWrites(new IllegalStateException("fora"));
    Uni<Boolean> changing = people.changeActive(ANA.id(), false, receipt());

    assertThrows(IllegalStateException.class, () -> await(changing));
  }

  @Test
  void readsAPersonStoredWithoutTheActiveStateAsActive() {
    Map<String, AttributeValue> legacy = new HashMap<>(
        row(PersonItem.class, PersonItem.of(ANA)));
    legacy.remove("active");
    dynamo.reads(legacy);

    assertTrue(await(people.find(ANA.id())).active());
  }

  @Test
  void readsAPersonStoredAsInactiveAsInactive() {
    dynamo.reads(row(PersonItem.class, PersonItem
        .of(new Person(ANA.id(), ANA.profile(), false))));

    assertFalse(await(people.find(ANA.id())).active());
  }

  private static final Person BIA = new Person(new PersonId("p-bia"),
      new Profile("Bia Lima", "bia@example.com"));
  private static final Person CAIO = new Person(new PersonId("p-caio"),
      new Profile("", "caio@example.com"));

  private static ScanResponse page(Map<String, AttributeValue> lastKey,
      Person... found) {
    List<Map<String, AttributeValue>> rows = Arrays.stream(found)
        .map(person -> row(PersonItem.class, PersonItem.of(person))).toList();
    return ScanResponse.builder().items(rows).lastEvaluatedKey(lastKey)
        .build();
  }

  private static Map<String, AttributeValue> key(String pk) {
    return Map.of("pk", AttributeValue.fromS(pk), "sk",
        AttributeValue.fromS("PROFILE"));
  }

  @Test
  void searchesTheProfilesPageByPageIgnoringCase() {
    dynamo.scans(page(key("PERSON#p-ana"), ANA, BIA), page(Map.of(), CAIO));

    People.Results found = await(
        people.search(new People.Search("EXAMPLE.COM", null, 20)));

    assertEquals(List.of(ANA, BIA, CAIO), found.people());
    assertNull(found.nextCursor());
    List<ScanRequest> sent = dynamo.scansSent();
    assertEquals(List.of(20, 18),
        sent.stream().map(ScanRequest::limit).toList());
    assertEquals("#sk = :profile", sent.get(0).filterExpression());
    assertEquals(key("PERSON#p-ana"), sent.get(1).exclusiveStartKey());
  }

  @Test
  void stopsWhenThePageIsFullAndContinuesFromTheCursor() {
    dynamo.scans(page(key("PERSON#p-bia"), ANA, BIA));

    People.Results first = await(
        people.search(new People.Search("example", null, 2)));

    assertEquals(List.of(ANA, BIA), first.people());
    assertNotNull(first.nextCursor());

    dynamo.scans(page(null, CAIO));
    await(people.search(new People.Search("caio", first.nextCursor(), 2)));

    assertEquals(key("PERSON#p-bia"),
        dynamo.scansSent().getLast().exclusiveStartKey());
  }

  @Test
  void keepsOnlyThePeopleWhoMatch() {
    dynamo.scans(page(null, ANA, BIA, CAIO));

    assertEquals(List.of(BIA),
        await(people.search(new People.Search("lima", null, 20))).people());
  }

  @Test
  void stopsAfterTheLastAllowedScanWithACursor() {
    ScanResponse[] empty = new ScanResponse[DynamoPeople.MAX_SCANS];
    Arrays.fill(empty, page(key("PERSON#p-zz")));
    dynamo.scans(empty);

    People.Results found = await(
        people.search(new People.Search("ninguém", null, 20)));

    assertEquals(List.of(), found.people());
    assertNotNull(found.nextCursor());
    assertEquals(DynamoPeople.MAX_SCANS, dynamo.scansSent().size());
  }

  @Test
  void refusesACursorItDidNotWrite() {
    for (String cursor : List.of("%%%", "c2VtLXNlcGFyYWRvcg", "Cg")) {
      People.Search search = new People.Search("ana", cursor, 20);
      AccessError error = assertThrows(AccessError.class,
          () -> people.search(search));
      assertEquals(AccessError.Code.INVALID_INPUT, error.code());
    }
  }
}
