package dev.processplatform.access.core.application.service;

import static dev.processplatform.access.core.application.service.LegalWorkspace.ADMIN;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ANA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.BIA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.CAIO;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ID;
import static dev.processplatform.access.core.application.service.LegalWorkspace.MANAGER;
import static dev.processplatform.access.core.application.service.LegalWorkspace.READER;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ROOT;
import static dev.processplatform.access.core.application.service.LegalWorkspace.actor;
import static dev.processplatform.access.core.application.service.LegalWorkspace.assertFails;
import static dev.processplatform.access.core.application.service.LegalWorkspace.await;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError.Code;
import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.Permission;
import dev.processplatform.access.core.domain.model.Role;
import dev.processplatform.access.core.domain.model.RoleId;

class DeleteRoleTest {

  private static final RoleId SPARE = new RoleId("r-spare");

  private final LegalWorkspace legal = new LegalWorkspace();
  private final DeleteRole deleteRole = new DeleteRole(legal.resolveGrants,
      legal.roles, legal.memberships);

  @Test
  void deletesARoleNobodyHolds() {
    await(deleteRole.execute(command(actor(ANA), READER)));

    assertFalse(hasRole(READER));
    assertTrue(hasRole(ADMIN));
  }

  @Test
  void refusesARoleThatAMemberHolds() {
    legal.join(CAIO, READER);

    assertFails(Code.ROLE_IN_USE,
        deleteRole.execute(command(actor(ANA), READER)));

    assertTrue(hasRole(READER));
  }

  @Test
  void refusesTheLastRoleThatManagesRoles() {
    dropTheManagerRole();

    assertFails(Code.LAST_ADMIN_ROLE,
        deleteRole.execute(command(actor(ANA), ADMIN)));

    assertTrue(hasRole(ADMIN));
  }

  @Test
  void deletesARoleThatManagesRolesWhileAnotherOneDoes() {
    await(legal.memberships.remove(await(legal.memberships.find(ID, BIA)),
        List.of()));

    await(deleteRole.execute(command(actor(ANA), MANAGER)));

    assertFalse(hasRole(MANAGER));
  }

  @Test
  void refusesWithoutRolesManage() {
    legal.join(CAIO, READER);

    assertFails(Code.FORBIDDEN,
        deleteRole.execute(command(actor(CAIO), READER)));

    assertTrue(hasRole(READER));
  }

  @Test
  void refusesWhoDoesNotParticipate() {
    assertFails(Code.FORBIDDEN,
        deleteRole.execute(command(actor(CAIO), READER)));
  }

  @Test
  void reportsAnUnknownRole() {
    assertFails(Code.NOT_FOUND,
        deleteRole.execute(command(actor(ANA), new RoleId("r-none"))));
  }

  @Test
  void letsAPlatformAdministratorDeleteTheRole() {
    await(deleteRole.execute(command(ROOT, READER)));

    assertFalse(hasRole(READER));
  }

  // WHY: excluir papel só retira permissão de quem o tem, e o papel em uso é
  // recusado; quem tem roles:manage exclui um papel sem ter todas as permissões
  // dele, ao contrário de editá-lo (ADR 0021, escalada de privilégio).
  @Test
  void deletesARoleWithPermissionsTheActorDoesNotHold() {
    await(legal.roles.save(ID, Role.create(SPARE, "Reserva",
        Set.of(Permission.WORKSPACE_MANAGE, Permission.BOARDS_DELETE))));

    await(deleteRole.execute(command(actor(BIA), SPARE)));

    assertFalse(hasRole(SPARE));
  }

  private void dropTheManagerRole() {
    await(legal.memberships.remove(await(legal.memberships.find(ID, BIA)),
        List.of()));
    await(deleteRole.execute(command(actor(ANA), MANAGER)));
  }

  private boolean hasRole(RoleId role) {
    return await(legal.roles.in(ID)).stream()
        .anyMatch(found -> found.id().equals(role));
  }

  private static DeleteRole.Command command(Actor actor, RoleId role) {
    return new DeleteRole.Command(actor, ID, role);
  }
}
