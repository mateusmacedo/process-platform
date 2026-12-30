package dev.processplatform.access.core.application.service;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.port.out.IdentityAdministration;
import dev.processplatform.access.core.domain.port.out.People;
import dev.processplatform.idempotency.Receipts;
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
  private final Receipts receipts;

  public DeactivatePerson(IdentityAdministration identities, People people,
      Receipts receipts) {
    this.identities = Objects.requireNonNull(identities, "identities");
    this.people = Objects.requireNonNull(people, "people");
    this.receipts = Objects.requireNonNull(receipts, "receipts");
  }

  // WHY: o recibo sai na gravação da marca, antes das duas chamadas ao
  // provedor, então a repetição reconhecida as refaz: sem isso, uma queda
  // depois da gravação deixaria as sessões abertas para sempre. Só as refaz
  // quem ainda administra a plataforma; para os demais a repetição não tem
  // efeito.
  //
  // WHY: o recibo achado depois de uma falha do provedor pode ser o da própria
  // tentativa, que gravou a marca. Ela refaz os passos e responde como primeira
  // execução, porque ninguém repetiu o pedido.
  public Uni<Replayable<Void>> execute(Actor actor, PersonId person,
      CommandKey key) {
    Objects.requireNonNull(actor, "actor");
    Objects.requireNonNull(person, "person");
    Objects.requireNonNull(key, "key");
    KeyedCommand keyed = KeyedCommand.of(receipts, actor, key);
    AtomicBoolean markedHere = new AtomicBoolean();
    Uni<Replayable<Void>> request = keyed.runWithoutResponse(
        () -> deactivable(actor, person)
            .flatMap(identity -> people
                .changeActive(person, false, keyed.receipt(null))
                .invoke(markedHere::set)
                .flatMap(changed -> apply(identity, changed))));
    return request
        .call(answer -> reapplied(actor, person, answer.replayed()))
        .map(answer -> markedHere.get()
            ? Replayable.executed(answer.value())
            : answer);
  }

  private Uni<ExternalIdentity> deactivable(Actor actor, PersonId person) {
    return Uni.createFrom().voidItem()
        .invoke(actor::requirePlatformAdmin)
        .chain(() -> people.find(person)).onItem().ifNull()
        .failWith(() -> AccessError.notFound("Pessoa não encontrada"))
        .chain(() -> PlatformMember.identityAmongTheGroup(identities, people,
            person))
        .call(this::requireNotTheLastAdmin);
  }

  private Uni<Void> requireNotTheLastAdmin(ExternalIdentity identity) {
    return identities.platformMembers()
        .flatMap(members -> PlatformMember.adminsOf(people, members))
        .invoke(admins -> admins.requireDeactivatable(identity))
        .replaceWithVoid();
  }

  private Uni<Void> apply(ExternalIdentity identity, boolean changed) {
    return cutOff(identity).chain(() -> requireChanged(changed));
  }

  private Uni<Void> cutOff(ExternalIdentity identity) {
    return identities.deactivate(identity)
        .chain(() -> identities.endSessions(identity));
  }

  private Uni<Void> reapplied(Actor actor, PersonId person, boolean replayed) {
    if (!replayed || !actor.platformAdmin()) {
      return Uni.createFrom().voidItem();
    }
    return people.findLatest(person).onItem().ifNotNull().transformToUni(
        found -> found.active()
            ? Uni.createFrom().voidItem()
            : PlatformMember.identityAmongTheGroup(identities, people, person)
                .flatMap(this::cutOff));
  }

  private static Uni<Void> requireChanged(boolean changed) {
    if (changed) {
      return Uni.createFrom().voidItem();
    }
    return Uni.createFrom().failure(
        AccessError.alreadyInactive("A pessoa já está desativada"));
  }
}
