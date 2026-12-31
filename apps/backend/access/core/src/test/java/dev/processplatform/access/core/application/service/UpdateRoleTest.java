package dev.processplatform.access.core.application.service;

import static dev.processplatform.access.core.application.service.Keyed.once;
import static dev.processplatform.access.core.application.service.Keyed.fresh;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ADMIN;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ANA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.BIA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ID;
import static dev.processplatform.access.core.application.service.LegalWorkspace.MANAGER;
import static dev.processplatform.access.core.application.service.LegalWorkspace.READER;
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

class UpdateRoleTest {

  private final LegalWorkspace legal = new LegalWorkspace();
  private final UpdateRole updateRole = new UpdateRole(legal.resolveGrants,
      legal.roles, legal.receipts);

  @Test
  void savesTheChangeOverTheVersionThatWasRead() {
    Set<Permission> wider = Set.of(Permission.BOARDS_READ,
        Permission.BOARDS_UPDATE);

    Role updated = await(once(updateRole.execute(
        new UpdateRole.Command(actor(BIA), ID, READER, "Leitura", wider,
            legal.roleRevision(READER)),
        fresh())));

    assertEquals(new Role(READER, "Leitura", wider, 2), updated);
    assertTrue(await(legal.roles.in(ID)).contains(updated));
  }

  @Test
  void savesNothingWhenTheDomainRefuses() {
    assertFails(Code.FORBIDDEN, once(updateRole.execute(new UpdateRole.Command(
        actor(BIA), ID, ADMIN, "Admin", Set.of(Permission.BOARDS_READ),
        legal.roleRevision(ADMIN)),
        fresh())));

    assertTrue(await(legal.roles.in(ID)).stream()
        .anyMatch(role -> role.name().equals(Role.ADMINISTRATOR_NAME)));
  }

  @Test
  void takesRolesManageFromARoleWhileAnotherOneKeepsIt() {
    Set<Permission> withoutRolesManage = Set.of(Permission.BOARDS_READ);

    Role updated = await(
        once(updateRole.execute(new UpdateRole.Command(actor(ANA),
            ID, MANAGER, "Gestor", withoutRolesManage,
            legal.roleRevision(MANAGER)), fresh())));

    assertEquals(new Role(MANAGER, "Gestor", withoutRolesManage, 2), updated);
    assertEquals(updated, roleOf(MANAGER));
  }

  @Test
  void refusesToTakeRolesManageFromTheLastRoleThatHasIt() {
    await(
        once(updateRole.execute(new UpdateRole.Command(actor(ANA), ID, MANAGER,
            "Gestor", Set.of(Permission.BOARDS_READ),
            legal.roleRevision(MANAGER)), fresh())));
    Role adminBefore = roleOf(ADMIN);

    assertFails(Code.LAST_ADMIN_ROLE,
        once(updateRole.execute(new UpdateRole.Command(actor(ANA), ID, ADMIN,
            Role.ADMINISTRATOR_NAME, Set.of(Permission.BOARDS_READ),
            legal.roleRevision(ADMIN)),
            fresh())));

    assertEquals(adminBefore, roleOf(ADMIN));
  }

  @Test
  void letsAManagerGiveUpRolesManageWhileTheAdministratorKeepsIt() {
    Set<Permission> withoutRolesManage = Set.of(Permission.MEMBERS_MANAGE,
        Permission.BOARDS_READ);

    Role updated = await(
        once(updateRole.execute(new UpdateRole.Command(actor(BIA),
            ID, MANAGER, "Gestor", withoutRolesManage,
            legal.roleRevision(MANAGER)), fresh())));

    assertEquals(withoutRolesManage, updated.permissions());
  }

  private Role roleOf(RoleId id) {
    return await(legal.roles.in(ID)).stream()
        .filter(role -> role.id().equals(id)).findFirst().orElseThrow();
  }
}
