package dev.playground.access.core.access.application.service;

import static dev.playground.access.core.access.application.service.LegalWorkspace.ADMIN;
import static dev.playground.access.core.access.application.service.LegalWorkspace.BIA;
import static dev.playground.access.core.access.application.service.LegalWorkspace.ID;
import static dev.playground.access.core.access.application.service.LegalWorkspace.READER;
import static dev.playground.access.core.access.application.service.LegalWorkspace.actor;
import static dev.playground.access.core.access.application.service.LegalWorkspace.assertFails;
import static dev.playground.access.core.access.application.service.LegalWorkspace.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.playground.access.core.AccessError.Code;
import dev.playground.access.core.access.domain.model.Permission;
import dev.playground.access.core.access.domain.model.Role;
import java.util.Set;
import org.junit.jupiter.api.Test;

class UpdateRoleTest {

  private final LegalWorkspace legal = new LegalWorkspace();
  private final UpdateRole updateRole = new UpdateRole(legal.resolveGrants,
      legal.roles);

  @Test
  void savesTheChangeOverTheVersionThatWasRead() {
    Set<Permission> wider = Set.of(Permission.BOARDS_READ,
        Permission.BOARDS_UPDATE);

    Role updated = await(updateRole.execute(
        new UpdateRole.Command(actor(BIA), ID, READER, "Leitura", wider)));

    assertEquals(new Role(READER, "Leitura", wider, 2), updated);
    assertTrue(await(legal.roles.in(ID)).contains(updated));
  }

  @Test
  void savesNothingWhenTheDomainRefuses() {
    assertFails(Code.FORBIDDEN, updateRole.execute(new UpdateRole.Command(
        actor(BIA), ID, ADMIN, "Admin", Set.of(Permission.BOARDS_READ))));

    assertTrue(await(legal.roles.in(ID)).stream()
        .anyMatch(role -> role.name().equals(Role.ADMINISTRATOR_NAME)));
  }
}
