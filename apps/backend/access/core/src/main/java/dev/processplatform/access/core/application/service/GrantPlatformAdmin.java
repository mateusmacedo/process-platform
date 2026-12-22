package dev.processplatform.access.core.application.service;

import java.util.Objects;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.Person;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.port.out.IdentityAdministration;
import dev.processplatform.access.core.domain.port.out.People;
import io.smallrye.mutiny.Uni;

/**
 * Põe a pessoa no grupo que administra a plataforma.
 *
 * <p>
 * NOTE: idempotente: quem já administra continua administrando, sem erro. O
 * token da pessoa só traz o grupo na próxima renovação. Pessoa desativada não
 * recebe a administração: o erro é o mesmo {@code person_inactive} de quem
 * age desativada.
 */
public final class GrantPlatformAdmin {

  private final IdentityAdministration identities;
  private final People people;

  public GrantPlatformAdmin(IdentityAdministration identities,
      People people) {
    this.identities = Objects.requireNonNull(identities, "identities");
    this.people = Objects.requireNonNull(people, "people");
  }

  public Uni<Void> execute(Actor actor, PersonId person) {
    Objects.requireNonNull(actor, "actor");
    Objects.requireNonNull(person, "person");
    return Uni.createFrom().voidItem()
        .invoke(actor::requirePlatformAdmin)
        .chain(() -> requireActive(person))
        .chain(() -> PlatformMember.identityOf(people, person))
        .flatMap(identities::addToPlatformGroup);
  }

  private Uni<Void> requireActive(PersonId person) {
    return people.find(person).onItem().ifNull()
        .failWith(() -> AccessError.notFound("Pessoa não encontrada"))
        .invoke(Person::requireActive)
        .replaceWithVoid();
  }
}
