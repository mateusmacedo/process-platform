package dev.processplatform.access.adapters.out.persistence;

import static dev.processplatform.access.adapters.out.persistence.MockedDynamo.await;
import static dev.processplatform.access.adapters.out.persistence.MockedDynamo.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.Person;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.Profile;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.Put;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemRequest;

class DynamoPeopleInvitationTest {

  private static final ExternalIdentity LOGIN = new ExternalIdentity(
      "https://issuer.test/pool", "sub-bia");
  private static final Person BIA = new Person(new PersonId("p-bia"),
      new Profile("Bia", "Bia@Example.com"));
  private static final Person INVITED = Person.invited(new PersonId("p-bia"),
      new Profile("", "bia@example.com"));

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoPeople people = new DynamoPeople(dynamo.enhanced,
      MockedDynamo.CONFIG);

  private static Map<String, AttributeValue> emailLink(String email,
      String person) {
    return row(EmailLinkItem.class, EmailLinkItem.of(email,
        new PersonId(person)));
  }

  @Test
  void findsAPersonByTheEmailIgnoringCase() {
    dynamo.reads(emailLink("BIA@example.com", "p-bia"),
        row(PersonItem.class, PersonItem.of(BIA)));

    assertEquals(BIA, await(people.findByEmail("BIA@EXAMPLE.COM")));
  }

  @Test
  void findsNoOneForAnEmailWithoutLink() {
    dynamo.reads(Map.of());

    assertNull(await(people.findByEmail("ninguem@example.com")));
  }

  @Test
  void ignoresALinkOfAnEmailThePersonNoLongerHas() {
    Person moved = new Person(BIA.id(), new Profile("Bia", "nova@example.com"));
    dynamo.reads(emailLink("bia@example.com", "p-bia"),
        row(PersonItem.class, PersonItem.of(moved)));

    assertNull(await(people.findByEmail("bia@example.com")));
  }

  @Test
  void findsNoOneForABlankEmailWithoutReadingTheTable() {
    assertNull(await(people.findByEmail(" ")));
    assertNull(await(people.findByEmail(null)));
  }

  @Test
  void registersTheEmailPathInTheSameTransactionWithTheLowercaseKey() {
    dynamo.acceptsWrites();

    await(people.register(BIA, LOGIN));

    List<Put> written = dynamo.transaction().transactItems().stream()
        .map(TransactWriteItem::put).toList();
    Put email = written.get(3);
    assertEquals("EMAIL#bia@example.com", email.item().get("pk").s());
    assertEquals("p-bia", email.item().get("personId").s());
    assertNull(email.conditionExpression());
  }

  @Test
  void doesNotWriteAnEmailPathForAPersonWithoutEmail() {
    dynamo.acceptsWrites();

    await(people.register(new Person(new PersonId("p-x"), new Profile("X", "")),
        LOGIN));

    assertEquals(3, dynamo.transaction().transactItems().size());
  }

  @Test
  void marksAnInvitedPersonAsWaitingForTheFirstLoginOnlyWhenTheyAre() {
    dynamo.acceptsWrites();
    await(people.register(INVITED, LOGIN));
    Put invited = dynamo.transaction().transactItems().get(0).put();

    assertTrue(invited.item().get("awaitingFirstLogin").bool());
    assertNull(PersonItem.of(BIA).getAwaitingFirstLogin());
  }

  @Test
  void readsTheWaitForTheFirstLoginBack() {
    dynamo.reads(row(PersonItem.class, PersonItem.of(INVITED)));

    assertTrue(await(people.find(INVITED.id())).awaitingFirstLogin());
  }

  @Test
  void readsAPersonStoredWithoutTheMarkAsNotWaiting() {
    dynamo.reads(row(PersonItem.class, PersonItem.of(BIA)));

    assertFalse(await(people.find(BIA.id())).awaitingFirstLogin());
  }

  @Test
  void confirmsTheFirstLoginByWritingOnlyTheMark() {
    dynamo.acceptsUpdates();

    await(people.confirmFirstLogin(INVITED.id()));

    UpdateItemRequest sent = dynamo.update();
    assertTrue(sent.expressionAttributeNames().containsValue(
        "awaitingFirstLogin"));
    assertFalse(sent.expressionAttributeNames().containsValue("active"));
    assertEquals(false, sent.expressionAttributeValues().values().stream()
        .filter(value -> value.bool() != null).findFirst().orElseThrow()
        .bool());
  }

  @Test
  void linksTheNewEmailWhenTheProfileChanges() {
    dynamo.acceptsUpdates();
    dynamo.acceptsWrites();

    await(people.updateProfile(new Person(BIA.id(),
        new Profile("Bia", "Nova@Example.com"))));

    assertEquals("EMAIL#nova@example.com", dynamo.put().item().get("pk").s());
    assertNotNull(dynamo.update());
  }

  @Test
  void doesNotLinkAnEmailWhenTheProfileHasNone() {
    dynamo.acceptsUpdates();

    await(people.updateProfile(
        new Person(BIA.id(), new Profile("Bia Maria", ""))));

    assertNotNull(dynamo.update());
  }
}
