package dev.playground.access.adapters.out.persistence;

import static dev.playground.access.adapters.out.persistence.MockedDynamo.await;
import static dev.playground.access.adapters.out.persistence.MockedDynamo.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.playground.access.core.access.domain.model.ExternalIdentity;
import dev.playground.access.core.access.domain.model.Person;
import dev.playground.access.core.access.domain.model.PersonId;
import dev.playground.access.core.access.domain.model.Profile;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.dynamodb.model.Put;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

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
        List.of("PERSON#p-ana", "IDENTITY#https://issuer.test/pool#sub-ana"),
        written.stream().map(put -> put.item().get("pk").s()).toList());
    assertEquals(
        List.of("attribute_not_exists(pk)", "attribute_not_exists(pk)"),
        written.stream().map(Put::conditionExpression).toList());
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

    assertThrows(IllegalStateException.class,
        () -> await(people.register(ANA, ANA_LOGIN)));
  }

  @Test
  void updatesTheProfile() {
    Person renamed = new Person(ANA.id(),
        new Profile("Ana Maria", "ana@example.com"));
    dynamo.acceptsWrites();

    assertEquals(renamed, await(people.updateProfile(renamed)));
    assertEquals("Ana Maria", dynamo.put().item().get("name").s());
  }
}
