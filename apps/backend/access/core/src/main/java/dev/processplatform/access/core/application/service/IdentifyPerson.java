package dev.processplatform.access.core.application.service;

import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.Membership;
import dev.processplatform.access.core.domain.model.Person;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.port.out.IdentityProfiles;
import dev.processplatform.access.core.domain.port.out.Memberships;
import dev.processplatform.access.core.domain.port.out.People;
import io.smallrye.mutiny.Uni;

/**
 * NOTE: registra a pessoa no primeiro acesso, com o perfil lido do provedor de
 * identidade; nos seguintes, o provedor não é chamado e vale o que está
 * gravado. A pessoa convidada que entra pela primeira vez tem os vínculos
 * pendentes ativados.
 *
 * <p>
 * WHY: a pessoa desativada é recusada aqui, a cada requisição, e não só no
 * login: o access token dela continua válido até vencer, e a autorização é
 * conferida a cada uso (ADR 0033). A recusa vem antes de qualquer chamada ao
 * provedor e de qualquer gravação, para a pessoa desativada não ser
 * regravada.
 */
public final class IdentifyPerson {

  private static final int CONCURRENCY = 4;

  private final People people;
  private final Memberships memberships;
  private final IdentityProfiles profiles;
  private final Supplier<PersonId> newPersonId;

  public IdentifyPerson(People people, Memberships memberships,
      IdentityProfiles profiles, Supplier<PersonId> newPersonId) {
    this.people = Objects.requireNonNull(people, "people");
    this.memberships = Objects.requireNonNull(memberships, "memberships");
    this.profiles = Objects.requireNonNull(profiles, "profiles");
    this.newPersonId = Objects.requireNonNull(newPersonId, "newPersonId");
  }

  public Uni<Person> execute(ExternalIdentity identity) {
    return identify(identity, person -> Uni.createFrom().item(person));
  }

  // NOTE: {@code update} só vale para a pessoa que já existe e está ativa; a
  // que acaba de ser registrada já nasce com o perfil do provedor.
  Uni<Person> identify(ExternalIdentity identity,
      Function<Person, Uni<Person>> update) {
    Objects.requireNonNull(identity, "identity");
    return people.findByIdentity(identity)
        .onItem().ifNotNull().invoke(Person::requireActive)
        .onItem().ifNotNull().transformToUni(update::apply)
        .onItem().ifNotNull().transformToUni(this::activateInvitations)
        .onItem().ifNull().switchTo(() -> register(identity));
  }

  private Uni<Person> register(ExternalIdentity identity) {
    return profiles.profileOf(identity).flatMap(profile -> people
        .register(new Person(newPersonId.get(), profile), identity));
  }

  // WHY: a ativação de cada vínculo é uma gravação condicional à versão lida,
  // então duas requisições do primeiro acesso ativam uma vez só, e quem perde
  // deixa a marca da pessoa como está: a requisição seguinte repete o que
  // faltou. A marca só sai quando cada vínculo achado já está ativo; uma lista
  // vazia pode ser o atraso do índice logo depois do convite, e a marca fica.
  private Uni<Person> activateInvitations(Person person) {
    if (!person.awaitingFirstLogin()) {
      return Uni.createFrom().item(person);
    }
    return memberships.of(person.id())
        .flatMap(found -> activateAll(found).flatMap(allActive -> {
          if (found.isEmpty() || !Boolean.TRUE.equals(allActive)) {
            return Uni.createFrom().item(person);
          }
          return people.confirmFirstLogin(person.id()).replaceWith(person);
        }));
  }

  private Uni<Boolean> activateAll(List<Membership> found) {
    if (found.isEmpty()) {
      return Uni.createFrom().item(true);
    }
    List<Uni<Boolean>> activations = found.stream().map(this::activate)
        .toList();
    return Uni.join().all(activations).usingConcurrencyOf(CONCURRENCY)
        .andFailFast().map(results -> !results.contains(false));
  }

  private Uni<Boolean> activate(Membership membership) {
    if (!membership.pending()) {
      return Uni.createFrom().item(true);
    }
    return memberships.save(membership.activated()).replaceWith(true)
        .onFailure(IdentifyPerson::isConflict).recoverWithItem(false);
  }

  private static boolean isConflict(Throwable failure) {
    return failure instanceof AccessError error
        && error.code() == AccessError.Code.CONFLICT;
  }
}
