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
 * Desativa a pessoa: a marca como inativa no {@code access}, desativa a
 * identidade dela no provedor e encerra as sessões.
 *
 * <p>
 * WHY: a ordem é marcar no {@code access}, desativar no provedor e encerrar as
 * sessões. A marca vem primeiro porque é ela que barra a pessoa a cada
 * requisição (ADR 0033), mesmo com o token ainda válido, então nenhuma falha
 * do provedor deixa a pessoa agindo. As duas chamadas ao provedor são
 * idempotentes: se uma falha, a resposta é {@code identity_unavailable} e
 * repetir o pedido as refaz. Por isso o {@code already_inactive} só é devolvido
 * depois de o provedor confirmar as duas: ele quer dizer que a pessoa já
 * estava marcada e que o provedor foi reaplicado.
 *
 * <p>
 * NOTE: a última pessoa ativa que administra a plataforma não pode ser
 * desativada. Duas desativações ao mesmo tempo, de duas pessoas, podem
 * esvaziar o grupo, como na retirada da administração.
 */
public final class DeactivatePerson {

  private final IdentityAdministration identities;
  private final People people;

  public DeactivatePerson(IdentityAdministration identities,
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
        .flatMap(identity -> requireNotTheLastAdmin(identity)
            .chain(() -> deactivate(person, identity)));
  }

  private Uni<Void> requireNotTheLastAdmin(ExternalIdentity identity) {
    return identities.platformMembers()
        .flatMap(members -> PlatformMember.adminsOf(people, members))
        .invoke(admins -> admins.requireDeactivatable(identity))
        .replaceWithVoid();
  }

  private Uni<Void> deactivate(PersonId person, ExternalIdentity identity) {
    return people.changeActive(person, false)
        .flatMap(changed -> identities.deactivate(identity)
            .chain(() -> identities.endSessions(identity))
            .chain(() -> requireChanged(changed)));
  }

  private static Uni<Void> requireChanged(boolean changed) {
    if (changed) {
      return Uni.createFrom().voidItem();
    }
    return Uni.createFrom().failure(
        AccessError.alreadyInactive("A pessoa já está desativada"));
  }
}
