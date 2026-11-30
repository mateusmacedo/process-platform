package dev.playground.access.core.access.application.service;

import dev.playground.access.core.access.domain.model.ExternalIdentity;
import dev.playground.access.core.access.domain.model.Person;
import dev.playground.access.core.access.domain.model.PersonId;
import dev.playground.access.core.access.domain.port.out.People;
import io.smallrye.mutiny.Uni;
import java.util.HashMap;
import java.util.Map;

public class InMemoryPeople implements People {

  final Map<ExternalIdentity, PersonId> links = new HashMap<>();
  final Map<PersonId, Person> people = new HashMap<>();
  int profileUpdates;

  @Override
  public Uni<Person> find(PersonId id) {
    return Uni.createFrom().item(() -> people.get(id));
  }

  @Override
  public Uni<Person> findByIdentity(ExternalIdentity identity) {
    return Uni.createFrom().item(() -> people.get(links.get(identity)));
  }

  @Override
  public Uni<Person> register(Person person, ExternalIdentity identity) {
    return Uni.createFrom().item(() -> {
      PersonId linked = links.putIfAbsent(identity, person.id());
      if (linked != null) {
        return people.get(linked);
      }
      people.put(person.id(), person);
      return person;
    });
  }

  @Override
  public Uni<Person> updateProfile(Person person) {
    return Uni.createFrom().item(() -> {
      profileUpdates++;
      people.put(person.id(), person);
      return person;
    });
  }
}
