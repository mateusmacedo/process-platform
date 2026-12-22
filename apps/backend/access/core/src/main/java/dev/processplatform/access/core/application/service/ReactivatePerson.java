package dev.processplatform.access.core.application.service;

import java.util.Objects;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.port.out.IdentityAdministration;
import dev.processplatform.access.core.domain.port.out.People;
import io.smallrye.mutiny.Uni;

/**
 * Reativa a pessoa: reativa a identidade dela no provedor e a marca como ativa
 * no {@code access}.
 *
 * <p>
 * WHY: a ordem é o inverso da desativação. A marca no {@code access} é a
 * última a mudar, para a pessoa só voltar a agir depois de o provedor aceitar
 * a entrada dela. A chamada ao provedor é idempotente: se a marca falha,
 * repetir
 * o pedido converge, e o {@code already_active} só é devolvido depois de o
 * provedor confirmar a reativação. A pessoa reativada entra de novo pelo
 * login, porque as sessões dela foram encerradas.
 */
public final class ReactivatePerson {

  private final IdentityAdministration identities;
  private final People people;

  public ReactivatePerson(IdentityAdministration identities,
      People people) {
    this.identities = Objects.requireNonNull(identities, "identities");
    this.people = Objects.requireNonNull(people, "people");
  }

  public Uni<Void> execute(Actor actor, PersonId person) {
    Objects.requireNonNull(actor, "actor");
    Objects.requireNonNull(person, "person");
    return Uni.createFrom().voidItem()
        .invoke(actor::requirePlatformAdmin)
        .chain(() -> people.find(person)).onItem().ifNull()
        .failWith(() -> AccessError.notFound("Pessoa não encontrada"))
        .chain(() -> PlatformMember.identityAmongTheGroup(identities, people,
            person))
        .flatMap(identity -> reactivate(person, identity));
  }

  private Uni<Void> reactivate(PersonId person, ExternalIdentity identity) {
    return identities.reactivate(identity)
        .chain(() -> people.changeActive(person, true))
        .flatMap(ReactivatePerson::requireChanged);
  }

  private static Uni<Void> requireChanged(boolean changed) {
    if (changed) {
      return Uni.createFrom().voidItem();
    }
    return Uni.createFrom()
        .failure(AccessError.alreadyActive("A pessoa já está ativa"));
  }
}
