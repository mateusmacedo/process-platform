package dev.processplatform.access.core.application.service;

import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.Person;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.Profile;
import dev.processplatform.access.core.domain.port.out.IdentityAdministration;
import dev.processplatform.access.core.domain.port.out.People;
import dev.processplatform.idempotency.NewReceipt;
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

  /**
   * Cria a pessoa com o recibo na mesma gravação, adotando a conta que uma
   * tentativa interrompida tenha deixado no provedor.
   *
   * <p>
   * NOTE: a identidade já ligada a outra pessoa não grava recibo e é recusada
   * como conta existente.
   */
  Uni<Person> provision(Profile profile,
      Function<Person, NewReceipt> receipt) {
    return accountFor(profile).flatMap(identity -> {
      Person person = personOf(profile, false);
      return people.register(person, identity, receipt.apply(person))
          .invoke(registered -> requireSamePerson(registered, person));
    });
  }

  /** O convite, com a adoção; o recibo dele sai com o vínculo. */
  Uni<Person> invite(Profile profile) {
    return accountFor(profile).flatMap(
        identity -> people.register(personOf(profile, true), identity));
  }

  // WHY: só a conta com o e-mail confirmado é adotada, para quem se cadastrou
  // com o e-mail de outra pessoa não receber o vínculo dela.
  private Uni<ExternalIdentity> accountFor(Profile profile) {
    return identities.create(profile)
        .onFailure(PersonProvisioning::isIdentityExists).recoverWithUni(
            refused -> identities.findByEmail(profile.email())
                .flatMap(account -> account != null && account.emailVerified()
                    ? Uni.createFrom().item(account.identity())
                    : Uni.createFrom().failure(refused)));
  }

  private static boolean isIdentityExists(Throwable failure) {
    return failure instanceof AccessError error
        && error.code() == AccessError.Code.IDENTITY_EXISTS;
  }

  private static void requireSamePerson(Person registered, Person person) {
    if (!registered.id().equals(person.id())) {
      throw AccessError.identityExists("A pessoa já existe no provedor.");
    }
  }

  private Person personOf(Profile profile, boolean awaitingFirstLogin) {
    if (awaitingFirstLogin) {
      return Person.invited(newPersonId.get(), profile);
    }
    return new Person(newPersonId.get(), profile);
  }
}
