package dev.processplatform.access.core.application.service;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.Person;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.port.out.People;
import dev.processplatform.idempotency.NewReceipt;
import io.smallrye.mutiny.Uni;

public class InMemoryPeople implements People {

  InMemoryReceipts receipts = new InMemoryReceipts();
  final Map<ExternalIdentity, PersonId> links = new HashMap<>();
  final Map<PersonId, Person> people = new HashMap<>();
  private final Map<PersonId, Person> lagging = new HashMap<>();
  int profileUpdates;

  @Override
  public Uni<Person> find(PersonId id) {
    return Uni.createFrom()
        .item(() -> lagging.getOrDefault(id, people.get(id)));
  }

  /** A leitura forte, que nunca vê uma versão atrasada. */
  @Override
  public Uni<Person> findLatest(PersonId id) {
    return Uni.createFrom().item(() -> people.get(id));
  }

  /** A leitura comum passa a devolver a versão anterior da pessoa. */
  void replicaStillSees(Person previous) {
    lagging.put(previous.id(), previous);
  }

  @Override
  public Uni<Person> findByIdentity(ExternalIdentity identity) {
    return Uni.createFrom().item(() -> people.get(links.get(identity)));
  }

  @Override
  public Uni<Person> findByEmail(String email) {
    return Uni.createFrom().item(() -> people.values().stream()
        .filter(person -> person.profile().email().equalsIgnoreCase(email))
        .findFirst().orElse(null));
  }

  @Override
  public Uni<ExternalIdentity> identityOf(PersonId id) {
    return Uni.createFrom().item(() -> links.entrySet().stream()
        .filter(link -> link.getValue().equals(id))
        .map(Map.Entry::getKey).findFirst().orElse(null));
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
      Person stored = people.get(person.id());
      boolean active = stored == null || stored.active();
      boolean waiting = stored != null && stored.awaitingFirstLogin();
      Person updated = new Person(person.id(), person.profile(), active,
          waiting);
      people.put(person.id(), updated);
      return updated;
    });
  }

  public Uni<Boolean> changeActive(PersonId id, boolean active) {
    return Uni.createFrom().item(() -> {
      Person stored = people.get(id);
      if (stored == null || stored.active() == active) {
        return false;
      }
      people.put(id, new Person(id, stored.profile(), active,
          stored.awaitingFirstLogin()));
      return true;
    });
  }

  @Override
  public Uni<Void> confirmFirstLogin(PersonId id) {
    return Uni.createFrom().item(() -> {
      Person stored = people.get(id);
      if (stored != null) {
        people.put(id, new Person(id, stored.profile(), stored.active()));
      }
      return null;
    });
  }

  @Override
  public Uni<Person> register(Person person, ExternalIdentity identity,
      NewReceipt receipt) {
    return receipts.commit(receipt, register(person, identity),
        registered -> registered.id().equals(person.id()));
  }

  @Override
  public Uni<Boolean> changeActive(PersonId id, boolean active,
      NewReceipt receipt) {
    return receipts.commit(receipt, changeActive(id, active),
        changed -> changed);
  }
}
