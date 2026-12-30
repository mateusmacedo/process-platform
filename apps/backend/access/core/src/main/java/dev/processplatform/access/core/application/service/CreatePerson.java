package dev.processplatform.access.core.application.service;

import java.util.Objects;
import java.util.function.Supplier;

import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.Person;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.Profile;
import dev.processplatform.access.core.domain.port.out.IdentityAdministration;
import dev.processplatform.access.core.domain.port.out.People;
import dev.processplatform.idempotency.Receipts;
import io.smallrye.mutiny.Uni;

/**
 * Cria a pessoa no provedor de identidade, que manda o convite, e a registra no
 * {@code access} já vinculada a ela.
 *
 * <p>
 * NOTE: se o provedor criou a pessoa e a gravação no {@code access} falhou, a
 * pessoa fica criada no provedor sem registro aqui, e nada é desfeito: o
 * convite já saiu, e no primeiro acesso o {@code IdentifyPerson} a registra
 * pela identidade do provedor. Repetir a criação adota a conta que
 * ficou no provedor, quando o e-mail dela está confirmado.
 */
public final class CreatePerson {

  private final PersonProvisioning provisioning;
  private final Receipts receipts;

  public CreatePerson(IdentityAdministration identities, People people,
      Supplier<PersonId> newPersonId, Receipts receipts) {
    this.provisioning = new PersonProvisioning(identities, people,
        newPersonId);
    this.receipts = Objects.requireNonNull(receipts, "receipts");
  }

  public Uni<Replayable<Person>> execute(Actor actor, String name,
      String email, CommandKey key) {
    Objects.requireNonNull(actor, "actor");
    Objects.requireNonNull(key, "key");
    KeyedCommand keyed = KeyedCommand.of(receipts, actor, key);
    return keyed.run(KeyedCommand.platformAdministration(actor),
        receipt -> receipt.result(Person.class),
        () -> Uni.createFrom().item(() -> profileOf(actor, name, email))
            .flatMap(profile -> provisioning.provision(profile,
                keyed::receipt)));
  }

  private static Profile profileOf(Actor actor, String name, String email) {
    actor.requirePlatformAdmin();
    return Profile.forNewPerson(name, email);
  }
}
