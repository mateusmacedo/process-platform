package dev.processplatform.access.core.application.service;

import java.util.Objects;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.Person;
import dev.processplatform.access.core.domain.port.out.IdentityProfiles;
import dev.processplatform.access.core.domain.port.out.People;
import io.smallrye.mutiny.Uni;

/**
 * NOTE: identifica a pessoa, como o {@link IdentifyPerson}, e põe o nome e o
 * e-mail dela em dia com o provedor de identidade.
 *
 * <p>
 * WHY: se o provedor falha, a pessoa já cadastrada segue com o que está
 * gravado, porque o perfil desatualizado não impede o uso; quem registra a
 * falha no log é o adaptador do provedor.
 */
public final class RefreshProfile {

  private final IdentifyPerson identifyPerson;
  private final People people;
  private final IdentityProfiles profiles;

  public RefreshProfile(IdentifyPerson identifyPerson, People people,
      IdentityProfiles profiles) {
    this.identifyPerson = Objects.requireNonNull(identifyPerson,
        "identifyPerson");
    this.people = Objects.requireNonNull(people, "people");
    this.profiles = Objects.requireNonNull(profiles, "profiles");
  }

  public Uni<Person> execute(ExternalIdentity identity) {
    return identifyPerson.identify(identity,
        person -> keepInSync(person, identity));
  }

  private Uni<Person> keepInSync(Person person, ExternalIdentity identity) {
    return profiles.profileOf(identity)
        .map(person::syncedWith)
        .onFailure(RefreshProfile::isProviderFailure).recoverWithItem(person)
        .flatMap(synced -> store(person, synced));
  }

  private Uni<Person> store(Person current, Person synced) {
    if (synced.equals(current)) {
      return Uni.createFrom().item(current);
    }
    return people.updateProfile(synced);
  }

  private static boolean isProviderFailure(Throwable failure) {
    return failure instanceof AccessError error
        && (error.code() == AccessError.Code.IDENTITY_UNAVAILABLE
            || error.code() == AccessError.Code.IDENTITY_NOT_FOUND);
  }
}
