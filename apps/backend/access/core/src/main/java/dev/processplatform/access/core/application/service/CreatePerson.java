package dev.processplatform.access.core.application.service;

import java.util.Objects;
import java.util.function.Supplier;

import dev.processplatform.access.core.domain.model.Actor;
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
 * NOTE: se o provedor criou a pessoa e a gravação no {@code access} falhou, a
 * pessoa fica criada no provedor sem registro aqui, e nada é desfeito: o
 * convite já saiu, e no primeiro acesso o {@code IdentifyPerson} a registra
 * pela identidade do provedor. Repetir a criação responde
 * {@code identity_exists}.
 */
public final class CreatePerson {

  private final PersonProvisioning provisioning;

  public CreatePerson(IdentityAdministration identities, People people,
      Supplier<PersonId> newPersonId) {
    this.provisioning = new PersonProvisioning(identities, people,
        newPersonId);
  }

  public Uni<Person> execute(Actor actor, String name, String email) {
    Objects.requireNonNull(actor, "actor");
    return Uni.createFrom().item(() -> profileOf(actor, name, email))
        .flatMap(profile -> provisioning.provision(profile, false));
  }

  private static Profile profileOf(Actor actor, String name, String email) {
    actor.requirePlatformAdmin();
    return Profile.forNewPerson(name, email);
  }
}
