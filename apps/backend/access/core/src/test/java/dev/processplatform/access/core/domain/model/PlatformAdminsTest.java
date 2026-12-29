package dev.processplatform.access.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.AccessError.Code;

class PlatformAdminsTest {

  private static final ExternalIdentity ANA = new ExternalIdentity("iss",
      "sub-ana");
  private static final ExternalIdentity BIA = new ExternalIdentity("iss",
      "sub-bia");

  @Test
  void refusesToRevokeTheOnlyAdministrator() {
    PlatformAdmins onlyAna = new PlatformAdmins(List.of(ANA));
    AccessError refused = assertThrows(AccessError.class,
        () -> onlyAna.requireRevocable(ANA));

    assertEquals(Code.LAST_PLATFORM_ADMIN, refused.code());
  }

  @Test
  void allowsRevokingWhenAnotherAdministratorRemains() {
    assertDoesNotThrow(
        () -> new PlatformAdmins(List.of(ANA, BIA)).requireRevocable(ANA));
  }

  @Test
  void allowsRevokingWhoDoesNotAdministerThePlatform() {
    assertDoesNotThrow(
        () -> new PlatformAdmins(List.of(ANA)).requireRevocable(BIA));
    assertDoesNotThrow(
        () -> new PlatformAdmins(List.of()).requireRevocable(BIA));
  }

  @Test
  void refusesToDeactivateTheOnlyAdministratorWhoActs() {
    PlatformAdmins admins = new PlatformAdmins(List.of(ANA, BIA),
        Set.of(BIA));

    AccessError refused = assertThrows(AccessError.class,
        () -> admins.requireDeactivatable(ANA));

    assertEquals(Code.LAST_PLATFORM_ADMIN, refused.code());
  }

  @Test
  void allowsDeactivatingWhenAnotherAdministratorActs() {
    assertDoesNotThrow(() -> new PlatformAdmins(List.of(ANA, BIA))
        .requireDeactivatable(ANA));
  }

  @Test
  void allowsRevokingAnInactiveAdministratorWhoIsTheOnlyOneInTheGroup() {
    assertDoesNotThrow(() -> new PlatformAdmins(List.of(ANA), Set.of(ANA))
        .requireRevocable(ANA));
  }

  @Test
  void refusesToRevokeTheOnlyAdministratorWhoActs() {
    PlatformAdmins admins = new PlatformAdmins(List.of(ANA, BIA),
        Set.of(BIA));

    assertThrows(AccessError.class, () -> admins.requireRevocable(ANA));
  }
}
