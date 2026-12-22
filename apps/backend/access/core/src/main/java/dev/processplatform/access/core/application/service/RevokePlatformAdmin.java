package dev.processplatform.access.core.application.service;

import java.util.List;
import java.util.Objects;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.port.out.IdentityAdministration;
import dev.processplatform.access.core.domain.port.out.People;
import io.smallrye.mutiny.Uni;

/**
 * Tira a pessoa do grupo que administra a plataforma, recusando o último
 * administrador.
 *
 * <p>
 * NOTE: a identidade da pessoa é achada pelo próprio grupo, e não pelo caminho
 * de volta da pessoa ao provedor: quem se registrou antes de esse caminho
 * existir também pode ser retirado, e a regra do último administrador vale para
 * todos. Quem retira a si mesmo pode, desde que sobre outro administrador. A
 * pessoa desativada não conta como administrador que age. O provedor não
 * confere a contagem junto com a retirada: duas retiradas ao mesmo tempo, de
 * duas pessoas, podem esvaziar o grupo.
 */
public final class RevokePlatformAdmin {

  private final IdentityAdministration identities;
  private final People people;

  public RevokePlatformAdmin(IdentityAdministration identities,
      People people) {
    this.identities = Objects.requireNonNull(identities, "identities");
    this.people = Objects.requireNonNull(people, "people");
  }

  public Uni<Void> execute(Actor actor, PersonId person) {
    Objects.requireNonNull(actor, "actor");
    Objects.requireNonNull(person, "person");
    return Uni.createFrom().voidItem()
        .invoke(actor::requirePlatformAdmin)
        .chain(identities::platformMembers)
        .flatMap(members -> PlatformMember.inGroup(people, members, person)
            .flatMap(found -> found
                .map(identity -> removeUnlessLast(members, identity))
                .orElseGet(() -> requireKnown(person))));
  }

  private Uni<Void> removeUnlessLast(List<ExternalIdentity> members,
      ExternalIdentity identity) {
    return PlatformMember.adminsOf(people, members)
        .invoke(admins -> admins.requireRevocable(identity))
        .chain(() -> identities.removeFromPlatformGroup(identity));
  }

  private Uni<Void> requireKnown(PersonId person) {
    return people.find(person).onItem().ifNull()
        .failWith(() -> AccessError.notFound("Pessoa não encontrada"))
        .replaceWithVoid();
  }
}
