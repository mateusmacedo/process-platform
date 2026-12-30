package dev.processplatform.access.core.application.service;

import static dev.processplatform.access.core.application.service.Keyed.once;
import static dev.processplatform.access.core.application.service.Keyed.fresh;
import static dev.processplatform.access.core.application.service.LegalWorkspace.BIA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ID;
import static dev.processplatform.access.core.application.service.LegalWorkspace.actor;
import static dev.processplatform.access.core.application.service.LegalWorkspace.assertFails;
import static dev.processplatform.access.core.application.service.LegalWorkspace.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError.Code;
import dev.processplatform.access.core.domain.model.Permission;
import dev.processplatform.access.core.domain.model.Role;
import dev.processplatform.access.core.domain.model.RoleId;

class CreateRoleTest {

  private static final RoleId NEW_ID = new RoleId("r-new");

  private final LegalWorkspace legal = new LegalWorkspace();
  private final CreateRole createRole = new CreateRole(legal.resolveGrants,
      legal.roles, () -> NEW_ID, legal.receipts);

  @Test
  void savesTheRoleTheDomainAllows() {
    Role created = await(
        once(createRole.execute(new CreateRole.Command(actor(BIA),
            ID, "Revisor", Set.of(Permission.BOARDS_READ)), fresh())));

    assertEquals(
        new Role(NEW_ID, "Revisor", Set.of(Permission.BOARDS_READ), 1),
        created);
    assertTrue(await(legal.roles.in(ID)).contains(created));
  }

  @Test
  void savesNothingWhenTheDomainRefuses() {
    assertFails(Code.FORBIDDEN,
        once(createRole
            .execute(new CreateRole.Command(actor(BIA), ID, "Removedor",
                Set.of(Permission.BOARDS_DELETE)), fresh())));

    assertEquals(3, await(legal.roles.in(ID)).size());
  }
}
