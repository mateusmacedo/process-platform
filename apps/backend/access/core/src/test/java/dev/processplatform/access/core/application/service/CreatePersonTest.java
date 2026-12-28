package dev.processplatform.access.core.application.service;

import static dev.processplatform.access.core.application.service.LegalWorkspace.ANA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ROOT;
import static dev.processplatform.access.core.application.service.LegalWorkspace.actor;
import static dev.processplatform.access.core.application.service.LegalWorkspace.assertFails;
import static dev.processplatform.access.core.application.service.LegalWorkspace.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError.Code;
import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.Person;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.Profile;
import dev.processplatform.access.core.domain.port.out.People;
import io.smallrye.mutiny.Uni;

class CreatePersonTest {

  private static final PersonId NEW_ID = new PersonId("p-new");

  private final PlatformFixture fixture = new PlatformFixture();
  private final CreatePerson createPerson = new CreatePerson(
      fixture.identities, fixture.people, () -> NEW_ID);

  @Test
  void createsThePersonInTheProviderAndLinksItToTheNewInternalId() {
    Person created = await(
        createPerson.execute(ROOT, " Bia Lima ", " bia@example.com "));

    assertEquals(new Person(NEW_ID, new Profile("Bia Lima", "bia@example.com")),
        created);
    ExternalIdentity identity = await(fixture.people.identityOf(NEW_ID));
    assertNotNull(identity);
    assertEquals(created.profile(), fixture.identities.people.get(identity));
    assertEquals(created, await(fixture.people.findByIdentity(identity)));
  }

  @Test
  void refusesWhoDoesNotAdministerThePlatformBeforeCallingTheProvider() {
    assertFails(Code.FORBIDDEN,
        createPerson.execute(actor(ANA), "Bia", "bia@example.com"));
    assertTrue(fixture.identities.people.isEmpty());
  }

  @Test
  void rejectsAMissingNameOrEmail() {
    assertFails(Code.INVALID_INPUT,
        createPerson.execute(ROOT, " ", "bia@example.com"));
    assertFails(Code.INVALID_INPUT, createPerson.execute(ROOT, "Bia", null));
    assertFails(Code.INVALID_INPUT,
        createPerson.execute(ROOT, "x".repeat(81), "bia@example.com"));
    assertTrue(fixture.identities.people.isEmpty());
  }

  @Test
  void rejectsAnEmailWithoutTheAddressShape() {
    for (String email : new String[]{"bia", "bia@", "@example.com",
        "bia@example", "bia@example.", "bia@.com", "a@b@example.com",
        "bia lima@example.com", "a".repeat(250) + "@example.com"}) {
      assertFails(Code.INVALID_INPUT,
          createPerson.execute(ROOT, "Bia", email));
    }
    assertTrue(fixture.identities.people.isEmpty());
  }

  @Test
  void answersIdentityExistsWhenTheProviderAlreadyHasTheEmail() {
    await(createPerson.execute(ROOT, "Bia", "bia@example.com"));

    assertFails(Code.IDENTITY_EXISTS,
        createPerson.execute(ROOT, "Outra Bia", "BIA@example.com"));
  }

  @Test
  void answersIdentityUnavailableWhenTheProviderFailsAndRegistersNoOne() {
    fixture.identities.unavailable = true;

    assertFails(Code.IDENTITY_UNAVAILABLE,
        createPerson.execute(ROOT, "Bia", "bia@example.com"));
    assertNull(await(fixture.people.find(NEW_ID)));
  }

  @Test
  void leavesTheProviderPersonToBeRegisteredOnFirstAccessWhenSavingFails() {
    InMemoryPeople failing = new InMemoryPeople() {
      @Override
      public Uni<Person> register(Person person, ExternalIdentity identity) {
        return Uni.createFrom().failure(new IllegalStateException("tabela"));
      }
    };
    CreatePerson unlucky = new CreatePerson(fixture.identities, failing,
        () -> NEW_ID);

    Uni<Person> attempt = unlucky.execute(ROOT, "Bia", "bia@example.com");
    assertThrows(IllegalStateException.class, () -> await(attempt));

    ExternalIdentity identity = fixture.identities.people.keySet().iterator()
        .next();
    People people = fixture.people;
    InMemoryIdentityProfiles provider = new InMemoryIdentityProfiles();
    provider.profiles.put(identity, new Profile("Bia", "bia@example.com"));
    Person onFirstAccess = await(new IdentifyPerson(people,
        new InMemoryMemberships(), provider, () -> NEW_ID)
        .execute(identity));
    assertEquals(NEW_ID, onFirstAccess.id());
    assertEquals(identity, await(people.identityOf(NEW_ID)));
    assertFails(Code.IDENTITY_EXISTS,
        createPerson.execute(ROOT, "Bia", "bia@example.com"));
  }
}
