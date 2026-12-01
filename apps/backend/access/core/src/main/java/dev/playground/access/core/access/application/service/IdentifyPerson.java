package dev.playground.access.core.access.application.service;

import dev.playground.access.core.access.domain.model.ExternalIdentity;
import dev.playground.access.core.access.domain.model.Person;
import dev.playground.access.core.access.domain.model.PersonId;
import dev.playground.access.core.access.domain.model.Profile;
import dev.playground.access.core.access.domain.port.out.People;
import io.smallrye.mutiny.Uni;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * NOTE: registra a pessoa no primeiro acesso; nos seguintes, só atualiza o
 * perfil quando o provedor de identidade informa algo diferente.
 */
public final class IdentifyPerson {

  private final People people;
  private final Supplier<PersonId> newPersonId;

  public IdentifyPerson(People people, Supplier<PersonId> newPersonId) {
    this.people = Objects.requireNonNull(people, "people");
    this.newPersonId = Objects.requireNonNull(newPersonId, "newPersonId");
  }

  public Uni<Person> execute(ExternalIdentity identity, Profile profile) {
    Objects.requireNonNull(identity, "identity");
    Objects.requireNonNull(profile, "profile");
    return people.findByIdentity(identity)
        .onItem().ifNotNull()
        .transformToUni(person -> keepInSync(person, profile))
        .onItem().ifNull().switchTo(() -> register(identity, profile));
  }

  private Uni<Person> register(ExternalIdentity identity, Profile profile) {
    Person person = new Person(newPersonId.get(), profile);
    return people.register(person, identity);
  }

  private Uni<Person> keepInSync(Person person, Profile profile) {
    Person synced = person.syncedWith(profile);
    if (synced.equals(person)) {
      return Uni.createFrom().item(person);
    }
    return people.updateProfile(synced);
  }
}
