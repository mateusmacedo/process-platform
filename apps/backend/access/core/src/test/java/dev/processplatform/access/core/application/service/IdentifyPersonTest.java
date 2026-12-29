package dev.processplatform.access.core.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.Person;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.Profile;
import io.smallrye.mutiny.Uni;
import io.smallrye.mutiny.groups.UniAwait;

class IdentifyPersonTest {

  private static final ExternalIdentity COGNITO_ANA = new ExternalIdentity(
      "https://cognito.example/pool", "sub-1");
  private static final Profile ANA = new Profile("Ana", "ana@example.com");
  private static final Duration TIMEOUT = Duration.ofSeconds(2);

  private final InMemoryPeople people = new InMemoryPeople();
  private final Queue<PersonId> ids = new ArrayDeque<>(
      List.of(new PersonId("person-1"), new PersonId("person-2")));
  private final InMemoryIdentityProfiles provider = new InMemoryIdentityProfiles();
  private final IdentifyPerson identifyPerson = new IdentifyPerson(people,
      new InMemoryMemberships(), provider, ids::remove);

  private Person identify(ExternalIdentity identity, Profile profile) {
    provider.profiles.put(identity, profile);
    return identifyPerson.execute(identity).await().atMost(TIMEOUT);
  }

  @Test
  void registersThePersonOnFirstAccess() {
    Person person = identify(COGNITO_ANA, ANA);

    assertEquals(new Person(new PersonId("person-1"), ANA), person);
    assertEquals(new PersonId("person-1"), people.links.get(COGNITO_ANA));
  }

  @Test
  void returnsTheSamePersonOnLaterAccesses() {
    identify(COGNITO_ANA, ANA);

    Person person = identify(COGNITO_ANA, ANA);

    assertEquals(new PersonId("person-1"), person.id());
    assertEquals(1, people.people.size());
    assertEquals(0, people.profileUpdates);
  }

  @Test
  void keepsTheInternalIdWhenTheSamePersonComesFromAnotherProvider() {
    Person first = identify(COGNITO_ANA, ANA);
    ExternalIdentity keycloakAna = new ExternalIdentity(
        "https://keycloak.example/realm", "kc-9");
    people.links.put(keycloakAna, first.id());

    Person person = identify(keycloakAna, ANA);

    assertEquals(first.id(), person.id());
  }

  @Test
  void doesNotAskTheProviderAboutAKnownPerson() {
    identify(COGNITO_ANA, ANA);

    Person person = identify(COGNITO_ANA,
        new Profile("Ana Maria", "ana@example.com"));

    assertEquals(ANA, person.profile());
    assertEquals(1, provider.reads);
    assertEquals(0, people.profileUpdates);
  }

  @Test
  void registersNobodyWhenTheProviderIsUnavailableOnFirstAccess() {
    provider.failure = AccessError.identityUnavailable("fora do ar");

    UniAwait<?> identifying = identifyPerson.execute(COGNITO_ANA).await();
    AccessError refused = assertThrows(AccessError.class,
        () -> identifying.atMost(TIMEOUT));

    assertEquals(AccessError.Code.IDENTITY_UNAVAILABLE, refused.code());
    assertTrue(people.people.isEmpty());
  }

  @Test
  void returnsThePersonAlreadyLinkedWhenAnotherRequestRegisteredFirst() {
    Person winner = new Person(new PersonId("person-0"), ANA);
    InMemoryPeople racing = new InMemoryPeople() {
      @Override
      public Uni<Person> findByIdentity(ExternalIdentity identity) {
        links.put(identity, winner.id());
        people.put(winner.id(), winner);
        return Uni.createFrom().nullItem();
      }
    };

    provider.profiles.put(COGNITO_ANA, ANA);

    Person person = new IdentifyPerson(racing, new InMemoryMemberships(),
        provider, ids::remove)
        .execute(COGNITO_ANA).await().atMost(TIMEOUT);

    assertEquals(winner, person);
  }

  @Test
  void rejectsMissingArguments() {
    InMemoryMemberships memberships = new InMemoryMemberships();
    assertThrows(NullPointerException.class,
        () -> identifyPerson.execute(null));
    assertThrows(NullPointerException.class,
        () -> new IdentifyPerson(null, memberships, provider, ids::remove));
    assertThrows(NullPointerException.class,
        () -> new IdentifyPerson(people, null, provider, ids::remove));
    assertThrows(NullPointerException.class,
        () -> new IdentifyPerson(people, memberships, null, ids::remove));
    assertThrows(NullPointerException.class,
        () -> new IdentifyPerson(people, memberships, provider, null));
  }

  @Test
  void refusesADeactivatedPersonOnEveryAccess() {
    Person person = identify(COGNITO_ANA, ANA);
    people.changeActive(person.id(), false).await().atMost(TIMEOUT);

    AccessError refused = assertThrows(AccessError.class,
        () -> identify(COGNITO_ANA, ANA));

    assertEquals(AccessError.Code.PERSON_INACTIVE, refused.code());
  }

  @Test
  void letsAReactivatedPersonInAgain() {
    Person person = identify(COGNITO_ANA, ANA);
    people.changeActive(person.id(), false).await().atMost(TIMEOUT);
    people.changeActive(person.id(), true).await().atMost(TIMEOUT);

    assertEquals(person.id(), identify(COGNITO_ANA, ANA).id());
  }
}
