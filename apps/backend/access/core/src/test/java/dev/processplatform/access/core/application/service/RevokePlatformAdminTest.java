package dev.processplatform.access.core.application.service;

import static dev.processplatform.access.core.application.service.LegalWorkspace.ANA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.BIA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.CAIO;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ROOT;
import static dev.processplatform.access.core.application.service.LegalWorkspace.actor;
import static dev.processplatform.access.core.application.service.LegalWorkspace.assertFails;
import static dev.processplatform.access.core.application.service.LegalWorkspace.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError.Code;
import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.PersonId;
import io.smallrye.mutiny.Uni;

class RevokePlatformAdminTest {

  private final PlatformFixture fixture = new PlatformFixture();
  private final RevokePlatformAdmin revoke = new RevokePlatformAdmin(
      fixture.identities, fixture.people);

  @Test
  void takesThePersonOutOfThePlatformGroupWhenAnotherAdministratorRemains() {
    fixture.enrollAdmin(ANA, "Ana", "ana@example.com");
    ExternalIdentity bia = fixture.enrollAdmin(BIA, "Bia", "bia@example.com");

    await(revoke.execute(ROOT, ANA));

    assertEquals(List.of(bia), List.copyOf(fixture.identities.platformGroup));
  }

  @Test
  void refusesToRemoveTheLastAdministrator() {
    ExternalIdentity ana = fixture.enrollAdmin(ANA, "Ana", "ana@example.com");

    assertFails(Code.LAST_PLATFORM_ADMIN, revoke.execute(ROOT, ANA));
    assertEquals(List.of(ana), List.copyOf(fixture.identities.platformGroup));
  }

  @Test
  void letsTheAdministratorRemoveThemselvesWhenAnotherRemains() {
    ExternalIdentity ana = fixture.enrollAdmin(ANA, "Ana", "ana@example.com");
    ExternalIdentity bia = fixture.enrollAdmin(BIA, "Bia", "bia@example.com");
    Actor anaHerself = new Actor(ANA, true);

    await(revoke.execute(anaHerself, ANA));

    assertEquals(List.of(bia), List.copyOf(fixture.identities.platformGroup));
    assertTrue(fixture.identities.people.containsKey(ana));
  }

  @Test
  void refusesTheLastAdministratorEvenWhenItIsTheCaller() {
    fixture.enrollAdmin(ANA, "Ana", "ana@example.com");

    assertFails(Code.LAST_PLATFORM_ADMIN,
        revoke.execute(new Actor(ANA, true), ANA));
  }

  @Test
  void succeedsWhenThePersonDoesNotAdministerThePlatform() {
    ExternalIdentity ana = fixture.enrollAdmin(ANA, "Ana", "ana@example.com");
    fixture.enroll(CAIO, "Caio", "caio@example.com");

    await(revoke.execute(ROOT, CAIO));

    assertEquals(List.of(ana), List.copyOf(fixture.identities.platformGroup));
  }

  @Test
  void refusesWhoDoesNotAdministerThePlatform() {
    fixture.enrollAdmin(ANA, "Ana", "ana@example.com");
    fixture.enrollAdmin(BIA, "Bia", "bia@example.com");

    assertFails(Code.FORBIDDEN, revoke.execute(actor(CAIO), ANA));
    assertEquals(2, fixture.identities.platformGroup.size());
  }

  @Test
  void answersNotFoundForAnUnknownPerson() {
    assertFails(Code.NOT_FOUND, revoke.execute(ROOT, new PersonId("p-ghost")));
  }

  @Test
  void answersIdentityUnavailableWhenTheProviderFails() {
    fixture.enrollAdmin(ANA, "Ana", "ana@example.com");
    fixture.identities.unavailable = true;

    assertFails(Code.IDENTITY_UNAVAILABLE, revoke.execute(ROOT, ANA));
  }

  @Test
  void refusesTheLastAdministratorWhoHasNoWayBackFromThePersonToTheProvider() {
    PlatformFixture legacy = new PlatformFixture(new WithoutWayBack());
    legacy.enrollAdmin(ANA, "Ana", "ana@example.com");
    RevokePlatformAdmin revokeLegacy = new RevokePlatformAdmin(
        legacy.identities, legacy.people);

    assertFails(Code.LAST_PLATFORM_ADMIN, revokeLegacy.execute(ROOT, ANA));
    assertEquals(1, legacy.identities.platformGroup.size());
  }

  @Test
  void revokesAnAdministratorWhoHasNoWayBackWhenAnotherRemains() {
    PlatformFixture legacy = new PlatformFixture(new WithoutWayBack());
    legacy.enrollAdmin(ANA, "Ana", "ana@example.com");
    ExternalIdentity bia = legacy.enrollAdmin(BIA, "Bia", "bia@example.com");
    RevokePlatformAdmin revokeLegacy = new RevokePlatformAdmin(
        legacy.identities, legacy.people);

    await(revokeLegacy.execute(ROOT, ANA));

    assertEquals(List.of(bia), List.copyOf(legacy.identities.platformGroup));
  }

  @Test
  void refusesToRemoveTheOnlyAdministratorWhoActs() {
    fixture.enrollAdmin(ANA, "Ana", "ana@example.com");
    fixture.enrollAdmin(BIA, "Bia", "bia@example.com");
    await(fixture.people.changeActive(BIA, false));

    assertFails(Code.LAST_PLATFORM_ADMIN, revoke.execute(ROOT, ANA));
    assertEquals(2, fixture.identities.platformGroup.size());
  }

  @Test
  void removesADeactivatedAdministratorEvenWhenItIsTheOnlyOneLeft() {
    ExternalIdentity ana = fixture.enrollAdmin(ANA, "Ana", "ana@example.com");
    await(fixture.people.changeActive(ANA, false));

    await(revoke.execute(ROOT, ANA));

    assertTrue(fixture.identities.people.containsKey(ana));
    assertTrue(fixture.identities.platformGroup.isEmpty());
  }

  private static final class WithoutWayBack extends InMemoryPeople {

    @Override
    public Uni<ExternalIdentity> identityOf(PersonId id) {
      return Uni.createFrom().nullItem();
    }
  }
}
