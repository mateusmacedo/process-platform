package dev.processplatform.access.core.application.service;

import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.Person;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.Profile;

/** Pessoas que já existem no {@code access} e no provedor, ligadas entre si. */
final class PlatformFixture {

  final InMemoryReceipts receipts = new InMemoryReceipts();
  final InMemoryPeople people;
  final InMemoryIdentityAdministration identities = new InMemoryIdentityAdministration();

  PlatformFixture() {
    this(new InMemoryPeople());
  }

  PlatformFixture(InMemoryPeople people) {
    this.people = people;
    people.receipts = receipts;
  }

  ExternalIdentity enroll(PersonId id, String name, String email) {
    Profile profile = new Profile(name, email);
    ExternalIdentity identity = new ExternalIdentity(
        InMemoryIdentityAdministration.ISSUER, "sub-" + id.value());
    identities.people.put(identity, profile);
    LegalWorkspace.await(people.register(new Person(id, profile), identity));
    return identity;
  }

  ExternalIdentity enrollAdmin(PersonId id, String name, String email) {
    ExternalIdentity identity = enroll(id, name, email);
    identities.platformGroup.add(identity);
    return identity;
  }
}
