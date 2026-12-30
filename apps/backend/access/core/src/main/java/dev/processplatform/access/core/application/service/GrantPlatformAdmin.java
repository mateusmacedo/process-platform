package dev.processplatform.access.core.application.service;

import java.util.Objects;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.Person;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.port.out.CommandReceipts;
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
  private final CommandReceipts receipts;

  public GrantPlatformAdmin(IdentityAdministration identities,
      People people, CommandReceipts receipts) {
    this.identities = Objects.requireNonNull(identities, "identities");
    this.people = Objects.requireNonNull(people, "people");
    this.receipts = Objects.requireNonNull(receipts, "receipts");
  }

  // WHY: o efeito é só no provedor, então o recibo é gravado depois dele; uma
  // queda entre os dois faz a repetição refazer um efeito idempotente.
  //
  // WHY: limite aceito: se a administração for retirada entre essa queda e a
  // repetição, a repetição a concede de novo. Sem recibo, ela é um pedido novo
  // de quem tem permissão, e o servidor não sabe a ordem das intenções.
  public Uni<Replayable<Void>> execute(Actor actor, PersonId person,
      CommandKey key) {
    Objects.requireNonNull(actor, "actor");
    Objects.requireNonNull(person, "person");
    Objects.requireNonNull(key, "key");
    KeyedCommand keyed = KeyedCommand.of(receipts, actor, key);
    return keyed.runWithoutResponse(
        () -> grant(actor, person)
            .chain(() -> receipts.save(keyed.receipt(null))));
  }

  private Uni<Void> grant(Actor actor, PersonId person) {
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
