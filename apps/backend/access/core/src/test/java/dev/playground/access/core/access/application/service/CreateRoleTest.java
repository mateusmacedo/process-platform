package dev.playground.access.core.access.application.service;

import static dev.playground.access.core.access.application.service.LegalWorkspace.BIA;
import static dev.playground.access.core.access.application.service.LegalWorkspace.ID;
import static dev.playground.access.core.access.application.service.LegalWorkspace.actor;
import static dev.playground.access.core.access.application.service.LegalWorkspace.assertFails;
import static dev.playground.access.core.access.application.service.LegalWorkspace.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.playground.access.core.AccessError.Code;
import dev.playground.access.core.access.domain.model.Permission;
import dev.playground.access.core.access.domain.model.Role;
import dev.playground.access.core.access.domain.model.RoleId;
import java.util.Set;
import org.junit.jupiter.api.Test;

class CreateRoleTest {

  private static final RoleId NEW_ID = new RoleId("r-new");

  private final LegalWorkspace legal = new LegalWorkspace();
  private final CreateRole createRole = new CreateRole(legal.resolveGrants,
      legal.roles, () -> NEW_ID);

  @Test
  void savesTheRoleTheDomainAllows() {
    Role created = await(createRole.execute(new CreateRole.Command(actor(BIA),
        ID, "Revisor", Set.of(Permission.BOARDS_READ))));

    assertEquals(
        new Role(NEW_ID, "Revisor", Set.of(Permission.BOARDS_READ), 1),
        created);
    assertTrue(await(legal.roles.in(ID)).contains(created));
  }

  @Test
  void savesNothingWhenTheDomainRefuses() {
    assertFails(Code.FORBIDDEN,
        createRole.execute(new CreateRole.Command(actor(BIA), ID, "Removedor",
            Set.of(Permission.BOARDS_DELETE))));

    assertEquals(3, await(legal.roles.in(ID)).size());
  }
}
