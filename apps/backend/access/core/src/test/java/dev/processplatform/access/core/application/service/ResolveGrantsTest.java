package dev.processplatform.access.core.application.service;

import static dev.processplatform.access.core.application.service.LegalWorkspace.ANA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.CAIO;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ID;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ROOT;
import static dev.processplatform.access.core.application.service.LegalWorkspace.actor;
import static dev.processplatform.access.core.application.service.LegalWorkspace.assertFails;
import static dev.processplatform.access.core.application.service.LegalWorkspace.await;
import static dev.processplatform.access.core.application.service.LegalWorkspace.failureOf;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.AccessError.Code;
import dev.processplatform.access.core.domain.model.Permission;
import dev.processplatform.access.core.domain.model.WorkspaceId;

class ResolveGrantsTest {

  private static final WorkspaceId UNKNOWN = new WorkspaceId("w-unknown");

  private final LegalWorkspace legal = new LegalWorkspace();

  @Test
  void refusesAnUnknownWorkspaceAsItRefusesOneThePersonDoesNotJoin() {
    AccessError existing = failureOf(
        legal.resolveGrants.execute(actor(CAIO), ID));
    AccessError unknown = failureOf(
        legal.resolveGrants.execute(actor(CAIO), UNKNOWN));

    assertEquals(Code.FORBIDDEN, existing.code());
    assertEquals(existing.code(), unknown.code());
    assertEquals(existing.getMessage(), unknown.getMessage());
  }

  @Test
  void refusesAMemberOfAnotherWorkspaceOnAnUnknownOne() {
    assertFails(Code.FORBIDDEN,
        legal.resolveGrants.execute(actor(ANA), UNKNOWN));
  }

  @Test
  void reportsAnUnknownWorkspaceToThePlatformAdministrator() {
    assertFails(Code.NOT_FOUND, legal.resolveGrants.execute(ROOT, UNKNOWN));
  }

  @Test
  void givesEveryPermissionToThePlatformAdministratorWithoutMembership() {
    assertEquals(Permission.all(),
        await(legal.resolveGrants.execute(ROOT, ID)).held());
  }
}
