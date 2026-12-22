package dev.processplatform.access.core.application.service;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.PlatformAdmins;
import dev.processplatform.access.core.domain.port.out.IdentityAdministration;
import dev.processplatform.access.core.domain.port.out.People;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;

/**
 * NOTE: acha a identidade do provedor da pessoa que entra ou sai do grupo, e
 * quem do grupo está desativado.
 */
final class PlatformMember {

  private PlatformMember() {
  }

  static Uni<ExternalIdentity> identityOf(People people, PersonId person) {
    return people.identityOf(person).onItem().ifNull()
        .failWith(() -> AccessError.notFound("Pessoa não encontrada"));
  }

  // WHY: quem se registrou antes do caminho de volta existir só tem a
  // identidade achada pelo grupo, e só quem administra a plataforma está nele.
  static Uni<ExternalIdentity> identityAmongTheGroup(
      IdentityAdministration identities, People people, PersonId person) {
    return people.identityOf(person).onItem().ifNull()
        .switchTo(() -> identities.platformMembers()
            .flatMap(members -> inGroup(people, members, person))
            .map(found -> found.orElse(null)))
        .onItem().ifNull()
        .failWith(() -> AccessError.notFound("Pessoa não encontrada"));
  }

  static Uni<Optional<ExternalIdentity>> inGroup(People people,
      List<ExternalIdentity> members, PersonId person) {
    return Multi.createFrom().iterable(members).onItem()
        .transformToUniAndConcatenate(identity -> people
            .findByIdentity(identity)
            .map(found -> found != null && found.id().equals(person)
                ? Optional.of(identity)
                : Optional.<ExternalIdentity>empty()))
        .select().where(Optional::isPresent).onItem()
        .transform(Optional::get).collect().first()
        .map(Optional::ofNullable);
  }

  static Uni<PlatformAdmins> adminsOf(People people,
      List<ExternalIdentity> members) {
    return Multi.createFrom().iterable(members).onItem()
        .transformToUniAndConcatenate(identity -> people
            .findByIdentity(identity)
            .map(found -> found != null && !found.active()
                ? Optional.of(identity)
                : Optional.<ExternalIdentity>empty()))
        .select().where(Optional::isPresent).onItem()
        .transform(Optional::get).collect().asList()
        .map(inactive -> new PlatformAdmins(members, Set.copyOf(inactive)));
  }
}
