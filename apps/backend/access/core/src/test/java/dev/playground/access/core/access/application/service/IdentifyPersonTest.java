package dev.playground.access.core.access.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.playground.access.core.access.domain.model.ExternalIdentity;
import dev.playground.access.core.access.domain.model.Person;
import dev.playground.access.core.access.domain.model.PersonId;
import dev.playground.access.core.access.domain.model.Profile;
import io.smallrye.mutiny.Uni;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;
import org.junit.jupiter.api.Test;

class IdentifyPersonTest {

  private static final ExternalIdentity COGNITO_ANA = new ExternalIdentity(
      "https://cognito.example/pool", "sub-1");
  private static final Profile ANA = new Profile("Ana", "ana@example.com");
  private static final Duration TIMEOUT = Duration.ofSeconds(2);

  private final InMemoryPeople people = new InMemoryPeople();
  private final Queue<PersonId> ids = new ArrayDeque<>(
      List.of(new PersonId("person-1"), new PersonId("person-2")));
  private final IdentifyPerson identifyPerson = new IdentifyPerson(people,
      ids::remove);

  private Person identify(ExternalIdentity identity, Profile profile) {
    return identifyPerson.execute(identity, profile).await().atMost(TIMEOUT);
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
  void updatesTheStoredProfileWhenTheProviderChangesIt() {
    identify(COGNITO_ANA, ANA);
    Profile renamed = new Profile("Ana Maria", "ana@example.com");

    Person person = identify(COGNITO_ANA, renamed);

    assertEquals(renamed, person.profile());
    assertEquals(renamed, people.people.get(person.id()).profile());
  }

  @Test
  void keepsTheStoredProfileWhenTheProviderSendsNone() {
    identify(COGNITO_ANA, ANA);

    Person person = identify(COGNITO_ANA, new Profile(null, " "));

    assertEquals(ANA, person.profile());
    assertEquals(0, people.profileUpdates);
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

    Person person = new IdentifyPerson(racing, ids::remove)
        .execute(COGNITO_ANA, ANA).await().atMost(TIMEOUT);

    assertEquals(winner, person);
  }

  @Test
  void rejectsMissingArguments() {
    assertThrows(NullPointerException.class,
        () -> identifyPerson.execute(null, ANA));
    assertThrows(NullPointerException.class,
        () -> identifyPerson.execute(COGNITO_ANA, null));
    assertThrows(NullPointerException.class,
        () -> new IdentifyPerson(null, ids::remove));
    assertThrows(NullPointerException.class,
        () -> new IdentifyPerson(people, null));
  }
}
