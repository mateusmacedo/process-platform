package dev.processplatform.access.core.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.Profile;
import io.smallrye.mutiny.Uni;

class InMemoryIdentityAdministrationTest {

  private static final Profile ANA = new Profile("Ana", "ana@example.test");

  private final InMemoryIdentityAdministration identity = new InMemoryIdentityAdministration();

  private static <T> T await(Uni<T> pending) {
    return pending.await().atMost(Duration.ofSeconds(5));
  }

  private static AccessError.Code failureOf(Uni<?> pending) {
    return assertThrows(AccessError.class, () -> await(pending)).code();
  }

  @Test
  void createsAPersonAndTracksTheirLifecycle() {
    ExternalIdentity ana = await(identity.create(ANA));

    await(identity.deactivate(ana));
    assertTrue(identity.disabled.contains(ana));
    await(identity.reactivate(ana));
    assertFalse(identity.disabled.contains(ana));
    await(identity.endSessions(ana));
    assertTrue(identity.signedOut.contains(ana));
  }

  @Test
  void managesTheMembershipOfThePlatformGroup() {
    ExternalIdentity ana = await(identity.create(ANA));

    await(identity.addToPlatformGroup(ana));
    assertEquals(List.of(ana), await(identity.platformMembers()));
    await(identity.removeFromPlatformGroup(ana));
    assertEquals(List.of(), await(identity.platformMembers()));
  }

  @Test
  void refusesAnEmailThatAlreadyExists() {
    await(identity.create(ANA));

    assertEquals(AccessError.Code.IDENTITY_EXISTS, failureOf(
        identity.create(new Profile("Outra", "ANA@example.test"))));
  }

  @Test
  void refusesAPersonWithoutEmail() {
    assertEquals(AccessError.Code.INVALID_INPUT,
        failureOf(identity.create(new Profile("Ana", ""))));
  }

  @Test
  void refusesAPersonTheProviderDoesNotKnow() {
    ExternalIdentity stranger = new ExternalIdentity(
        InMemoryIdentityAdministration.ISSUER, "unknown");

    assertEquals(AccessError.Code.IDENTITY_NOT_FOUND,
        failureOf(identity.deactivate(stranger)));
    assertEquals(AccessError.Code.IDENTITY_NOT_FOUND,
        failureOf(identity.reactivate(stranger)));
    assertEquals(AccessError.Code.IDENTITY_NOT_FOUND,
        failureOf(identity.endSessions(stranger)));
    assertEquals(AccessError.Code.IDENTITY_NOT_FOUND,
        failureOf(identity.addToPlatformGroup(stranger)));
    assertEquals(AccessError.Code.IDENTITY_NOT_FOUND,
        failureOf(identity.removeFromPlatformGroup(stranger)));
  }

  @Test
  void failsWithIdentityUnavailableWhenTheProviderIsDown() {
    identity.unavailable = true;

    assertEquals(AccessError.Code.IDENTITY_UNAVAILABLE,
        failureOf(identity.platformMembers()));
  }
}
