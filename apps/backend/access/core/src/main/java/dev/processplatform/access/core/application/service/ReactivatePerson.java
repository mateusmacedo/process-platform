package dev.processplatform.access.core.application.service;

import java.util.Objects;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.port.out.IdentityAdministration;
import dev.processplatform.access.core.domain.port.out.People;
import dev.processplatform.idempotency.Receipts;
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
  private final Receipts receipts;

  public ReactivatePerson(IdentityAdministration identities, People people,
      Receipts receipts) {
    this.identities = Objects.requireNonNull(identities, "identities");
    this.people = Objects.requireNonNull(people, "people");
    this.receipts = Objects.requireNonNull(receipts, "receipts");
  }

  public Uni<Replayable<Void>> execute(Actor actor, PersonId person,
      CommandKey key) {
    Objects.requireNonNull(actor, "actor");
    Objects.requireNonNull(person, "person");
    Objects.requireNonNull(key, "key");
    KeyedCommand keyed = KeyedCommand.of(receipts, actor, key);
    return keyed.runWithoutResponse(
        () -> reactivatable(actor, person)
            .chain(() -> people.changeActive(person, true,
                keyed.receipt(null)))
            .flatMap(ReactivatePerson::requireChanged));
  }

  private Uni<Void> reactivatable(Actor actor, PersonId person) {
    return Uni.createFrom().voidItem()
        .invoke(actor::requirePlatformAdmin)
        .chain(() -> people.find(person)).onItem().ifNull()
        .failWith(() -> AccessError.notFound("Pessoa não encontrada"))
        .chain(() -> PlatformMember.identityAmongTheGroup(identities, people,
            person))
        .flatMap(identities::reactivate);
  }

  private static Uni<Void> requireChanged(boolean changed) {
    if (changed) {
      return Uni.createFrom().voidItem();
    }
    return Uni.createFrom()
        .failure(AccessError.alreadyActive("A pessoa já está ativa"));
  }
}
