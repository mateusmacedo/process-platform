package dev.processplatform.access.adapters.out.persistence;

import java.util.Comparator;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.Person;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.port.out.People;
import dev.processplatform.idempotency.NewReceipt;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/** Substitui o adaptador do DynamoDB nos testes da aplicação. */
@Mock
@ApplicationScoped
public class InMemoryPeople implements People {

  @Inject
  InMemoryReceipts receipts;

  private final Map<ExternalIdentity, Person> linked = new ConcurrentHashMap<>();

  @Override
  public Uni<Person> find(PersonId id) {
    return Uni.createFrom().item(() -> linked.values().stream()
        .filter(person -> person.id().equals(id)).findFirst().orElse(null));
  }

  @Override
  public Uni<Person> findLatest(PersonId id) {
    return find(id);
  }

  @Override
  public Uni<Person> findByIdentity(ExternalIdentity identity) {
    return Uni.createFrom().item(() -> linked.get(identity));
  }

  @Override
  public Uni<Person> findByEmail(String email) {
    return Uni.createFrom().item(() -> linked.values().stream()
        .filter(person -> person.profile().email().equalsIgnoreCase(email))
        .findFirst().orElse(null));
  }

  @Override
  public Uni<ExternalIdentity> identityOf(PersonId id) {
    return Uni.createFrom().item(() -> linked.entrySet().stream()
        .filter(link -> link.getValue().id().equals(id))
        .map(Map.Entry::getKey).findFirst().orElse(null));
  }

  @Override
  public Uni<Person> register(Person person, ExternalIdentity identity) {
    return Uni.createFrom()
        .item(() -> linked.computeIfAbsent(identity, key -> person));
  }

  @Override
  public Uni<Person> updateProfile(Person person) {
    return Uni.createFrom().item(() -> {
      linked.replaceAll((identity, current) -> current.id().equals(person.id())
          ? new Person(person.id(), person.profile(), current.active(),
              current.awaitingFirstLogin())
          : current);
      return person;
    });
  }

  public Uni<Boolean> changeActive(PersonId id, boolean active) {
    return Uni.createFrom().item(() -> {
      boolean[] changed = {false};
      linked.replaceAll((identity, current) -> {
        if (!current.id().equals(id) || current.active() == active) {
          return current;
        }
        changed[0] = true;
        return new Person(id, current.profile(), active,
            current.awaitingFirstLogin());
      });
      return changed[0];
    });
  }

  @Override
  public Uni<Void> confirmFirstLogin(PersonId id) {
    return Uni.createFrom().item(() -> {
      linked.replaceAll((identity, current) -> current.id().equals(id)
          ? new Person(id, current.profile(), current.active())
          : current);
      return null;
    });
  }

  // NOTE: devolve tudo numa página só; a paginação é testada no núcleo e no
  // adaptador do DynamoDB.
  @Override
  public Uni<Results> search(Search search) {
    String text = search.text().toLowerCase(Locale.ROOT);
    return Uni.createFrom().item(() -> new Results(linked.values().stream()
        .filter(person -> person.profile().name().toLowerCase(Locale.ROOT)
            .contains(text)
            || person.profile().email().toLowerCase(Locale.ROOT)
                .contains(text))
        .sorted(Comparator.comparing(person -> person.id().value()))
        .toList(), null));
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
