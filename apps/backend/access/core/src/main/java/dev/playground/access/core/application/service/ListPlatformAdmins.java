package dev.playground.access.core.application.service;

import dev.playground.access.core.domain.model.Actor;
import dev.playground.access.core.domain.model.Person;
import dev.playground.access.core.domain.port.out.IdentityAdministration;
import dev.playground.access.core.domain.port.out.People;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;
import java.util.List;
import java.util.Objects;

/**
 * Lista as pessoas que administram a plataforma.
 *
 * <p>
 * NOTE: a lista vem do grupo do provedor. Quem está no grupo e ainda não tem
 * pessoa no {@code access}, porque nunca entrou, fica de fora.
 */
public final class ListPlatformAdmins {

  private final IdentityAdministration identities;
  private final People people;

  public ListPlatformAdmins(IdentityAdministration identities,
      People people) {
    this.identities = Objects.requireNonNull(identities, "identities");
    this.people = Objects.requireNonNull(people, "people");
  }

  public Uni<List<Person>> execute(Actor actor) {
    Objects.requireNonNull(actor, "actor");
    return Uni.createFrom().voidItem()
        .invoke(() -> actor.requirePlatformAdmin())
        .chain(identities::platformMembers)
        .flatMap(members -> Multi.createFrom().iterable(members)
            .onItem().transformToUniAndConcatenate(people::findByIdentity)
            .collect().asList());
  }
}
