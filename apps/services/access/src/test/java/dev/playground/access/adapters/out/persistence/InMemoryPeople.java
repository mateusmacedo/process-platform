package dev.playground.access.adapters.out.persistence;

import dev.playground.access.core.access.domain.model.ExternalIdentity;
import dev.playground.access.core.access.domain.model.Person;
import dev.playground.access.core.access.domain.model.PersonId;
import dev.playground.access.core.access.domain.port.out.People;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Substitui o adaptador do DynamoDB nos testes da aplicação. */
@Mock
@ApplicationScoped
public class InMemoryPeople implements People {

  private final Map<ExternalIdentity, Person> linked = new ConcurrentHashMap<>();

  @Override
  public Uni<Person> find(PersonId id) {
    return Uni.createFrom().item(() -> linked.values().stream()
        .filter(person -> person.id().equals(id)).findFirst().orElse(null));
  }

  @Override
  public Uni<Person> findByIdentity(ExternalIdentity identity) {
    return Uni.createFrom().item(() -> linked.get(identity));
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
          ? person
          : current);
      return person;
    });
  }
}
