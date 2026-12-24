package dev.processplatform.access.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError;

class AccessErrorTest {

  @Test
  void carriesTheStableCodesOfTheIdentityProviderFailures() {
    AccessError unavailable = AccessError.identityUnavailable("fora");
    AccessError exists = AccessError.identityExists("existe");
    AccessError notFound = AccessError.identityNotFound("sumiu");

    assertEquals("identity_unavailable", unavailable.code().value());
    assertEquals("identity_exists", exists.code().value());
    assertEquals("identity_not_found", notFound.code().value());
    assertEquals("fora", unavailable.getMessage());
  }

  @Test
  void carriesTheStableCodeOfTheLastPlatformAdmin() {
    AccessError last = AccessError.lastPlatformAdmin("último");

    assertEquals("last_platform_admin", last.code().value());
    assertEquals("último", last.getMessage());
  }

  @Test
  void carriesTheStableCodeOfTheRepeatedGroupName() {
    AccessError taken = AccessError.groupNameTaken("repetido");

    assertEquals("group_name_taken", taken.code().value());
    assertEquals("repetido", taken.getMessage());
  }

  @Test
  void carriesTheStableCodesOfThePersonDeactivation() {
    assertEquals("person_inactive",
        AccessError.personInactive("inativa").code().value());
    assertEquals("already_inactive",
        AccessError.alreadyInactive("já inativa").code().value());
    assertEquals("already_active",
        AccessError.alreadyActive("já ativa").code().value());
  }
}
