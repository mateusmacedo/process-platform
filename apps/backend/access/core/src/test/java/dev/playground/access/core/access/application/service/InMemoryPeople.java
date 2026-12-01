package dev.playground.access.core.access.application.service;

import dev.playground.access.core.access.domain.model.ExternalIdentity;
import dev.playground.access.core.access.domain.model.Person;
import dev.playground.access.core.access.domain.model.PersonId;
import dev.playground.access.core.access.domain.port.out.People;
import io.smallrye.mutiny.Uni;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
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

  // NOTE: o cursor é a posição da próxima pessoa na lista ordenada por id.
  @Override
  public Uni<Results> search(Search search) {
    return Uni.createFrom().item(() -> {
      String text = search.text().toLowerCase(Locale.ROOT);
      List<Person> found = people.values().stream()
          .filter(person -> matches(person, text))
          .sorted(Comparator.comparing(person -> person.id().value()))
          .toList();
      int from = search.cursor() == null
          ? 0
          : Integer.parseInt(search.cursor());
      int to = Math.min(found.size(), from + search.limit());
      String next = to < found.size() ? Integer.toString(to) : null;
      return new Results(found.subList(from, to), next);
    });
  }

  private static boolean matches(Person person, String text) {
    return person.profile().name().toLowerCase(Locale.ROOT).contains(text)
        || person.profile().email().toLowerCase(Locale.ROOT).contains(text);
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
