package dev.processplatform.access.core.application.service;

import java.util.Objects;
import java.util.function.Supplier;

import dev.processplatform.access.core.domain.model.Person;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.Profile;
import dev.processplatform.access.core.domain.port.out.IdentityAdministration;
import dev.processplatform.access.core.domain.port.out.People;
import io.smallrye.mutiny.Uni;

/**
 * Cria a pessoa no provedor de identidade, que manda o convite, e a registra no
 * {@code access} já vinculada a ela.
 *
 * <p>
 * NOTE: não decide quem pode criar pessoas; cada caso de uso confere a própria
 * permissão antes de chamar. Se o provedor criou a pessoa e a gravação aqui
 * falhou, nada é desfeito: o convite já saiu, e no primeiro acesso o
 * {@code IdentifyPerson} a registra pela identidade do provedor.
 */
final class PersonProvisioning {

  private final IdentityAdministration identities;
  private final People people;
  private final Supplier<PersonId> newPersonId;

  PersonProvisioning(IdentityAdministration identities, People people,
      Supplier<PersonId> newPersonId) {
    this.identities = Objects.requireNonNull(identities, "identities");
    this.people = Objects.requireNonNull(people, "people");
    this.newPersonId = Objects.requireNonNull(newPersonId, "newPersonId");
  }

  Uni<Person> provision(Profile profile, boolean awaitingFirstLogin) {
    return identities.create(profile).flatMap(
        identity -> people.register(personOf(profile, awaitingFirstLogin),
            identity));
  }

  private Person personOf(Profile profile, boolean awaitingFirstLogin) {
    if (awaitingFirstLogin) {
      return Person.invited(newPersonId.get(), profile);
    }
    return new Person(newPersonId.get(), profile);
  }
}
