package dev.processplatform.access.core.application.service;

import static dev.processplatform.access.core.application.service.KeyedLegalWorkspace.KEY;
import static dev.processplatform.access.core.application.service.KeyedLegalWorkspace.answered;
import static dev.processplatform.access.core.application.service.KeyedLegalWorkspace.replayed;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ANA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.BIA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.CAIO;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ID;
import static dev.processplatform.access.core.application.service.LegalWorkspace.READER;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ROOT;
import static dev.processplatform.access.core.application.service.LegalWorkspace.actor;
import static dev.processplatform.access.core.application.service.LegalWorkspace.assertFails;
import static dev.processplatform.access.core.application.service.LegalWorkspace.await;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.ExpectedRevision;
import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.GroupId;
import dev.processplatform.access.core.domain.model.GroupKind;
import dev.processplatform.access.core.domain.model.MemberAttributes;
import dev.processplatform.access.core.domain.model.Permission;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.RoleId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.idempotency.IdempotencyKey;
import org.junit.jupiter.api.Test;

/**
 * NOTE: a repetição com corpo só sai para quem ainda tem a permissão; a sem
 * corpo (exclusão) continua respondendo. A perda de permissão acontece entre o
 * pedido e a repetição.
 */
class RevokedPermissionReplayTest {

  private static final Actor FORMER_ROOT = actor(ROOT.person());
  private static final GroupId TEAM = new GroupId("g-team");

  private final KeyedLegalWorkspace legal = new KeyedLegalWorkspace();

  @Test
  void refusesTheRenamedWorkspaceToWhoLostTheManagement() {
    RenameWorkspace rename = new RenameWorkspace(legal.resolveGrants,
        legal.workspaces, legal.receipts);
    var command = new RenameWorkspace.Command(actor(ANA), ID, "Contratos",
        legal.workspaceRevision(ID));
    answered(rename.execute(command, KEY));
    demoteToReader(ANA);

    assertFails(AccessError.Code.FORBIDDEN, rename.execute(command, KEY));
  }

  @Test
  void refusesTheCreatedRoleToWhoLostTheRoleManagement() {
    var command = createRoleCommand();
    answered(createRole().execute(command, KEY));
    demoteToReader(BIA);

    assertFails(AccessError.Code.FORBIDDEN, createRole().execute(command, KEY));
  }

  @Test
  void refusesTheUpdatedRoleToWhoLostTheRoleManagement() {
    UpdateRole update = new UpdateRole(legal.resolveGrants, legal.roles,
        legal.receipts);
    var command = new UpdateRole.Command(actor(BIA), ID, READER, "Visitante",
        Set.of(Permission.BOARDS_READ), legal.roleRevision(READER));
    answered(update.execute(command, KEY));
    demoteToReader(BIA);

    assertFails(AccessError.Code.FORBIDDEN, update.execute(command, KEY));
  }

  @Test
  void refusesTheCreatedGroupToWhoLostTheDirectoryManagement() {
    var command = new CreateGroup.Command(actor(ANA), ID, GroupKind.GROUP,
        "Fiscal", Set.of(ANA));
    CreateGroup create = new CreateGroup(legal.resolveGrants, legal.memberships,
        legal.groups, legal.ids(GroupId::new), legal.receipts);
    answered(create.execute(command, KEY));
    demoteToReader(ANA);

    assertFails(AccessError.Code.FORBIDDEN, create.execute(command, KEY));
  }

  @Test
  void refusesTheUpdatedGroupToWhoLostTheDirectoryManagement() {
    team();
    UpdateGroup update = new UpdateGroup(legal.resolveGrants,
        legal.memberships, legal.groups, legal.receipts);
    var command = new UpdateGroup.Command(actor(ANA), ID, TEAM, "Cobrança",
        Set.of(ANA), legal.groupRevision(TEAM));
    answered(update.execute(command, KEY));
    demoteToReader(ANA);

    assertFails(AccessError.Code.FORBIDDEN, update.execute(command, KEY));
  }

  @Test
  void refusesTheChangedAttributesToWhoLostTheDirectoryManagement() {
    ChangeMemberAttributes change = new ChangeMemberAttributes(
        legal.resolveGrants, legal.memberships, legal.people, legal.groups,
        legal.receipts);
    var command = new ChangeMemberAttributes.Command(actor(ANA), ID, BIA,
        new MemberAttributes(Map.of("floor", "3")), legal.memberRevision(BIA));
    answered(change.execute(command, KEY));
    demoteToReader(ANA);

    assertFails(AccessError.Code.FORBIDDEN, change.execute(command, KEY));
  }

  @Test
  void refusesTheAssignedMemberToWhoLostTheMemberManagement() {
    AssignMember assign = new AssignMember(legal.resolveGrants, legal.people,
        legal.memberships, legal.groups, legal.receipts);
    var command = new AssignMember.Command(actor(BIA), ID, CAIO,
        Set.of(READER), legal.memberRevision(CAIO));
    answered(assign.execute(command, KEY));
    demoteToReader(BIA);

    assertFails(AccessError.Code.FORBIDDEN, assign.execute(command, KEY));
  }

  @Test
  void refusesTheInvitationToWhoLostTheMemberManagement() {
    InvitePerson invite = new InvitePerson(legal.resolveGrants,
        legal.identities, legal.people, legal.memberships,
        legal.ids(PersonId::new), legal.clock, legal.receipts);
    var command = new InvitePerson.Command(actor(BIA), ID, "Duda Alves",
        "duda@example.com", READER);
    answered(invite.execute(command, KEY));
    demoteToReader(BIA);

    assertFails(AccessError.Code.FORBIDDEN, invite.execute(command, KEY));
  }

  @Test
  void refusesTheCreatedWorkspaceToWhoNoLongerAdministersThePlatform() {
    answered(createWorkspace().execute(ROOT, "Compras", KEY));

    assertFails(AccessError.Code.FORBIDDEN,
        createWorkspace().execute(FORMER_ROOT, "Compras", KEY));
  }

  @Test
  void refusesTheCreatedPersonToWhoNoLongerAdministersThePlatform() {
    CreatePerson create = new CreatePerson(legal.identities, legal.people,
        legal.ids(PersonId::new), legal.receipts);
    answered(create.execute(ROOT, "Duda Alves", "duda@example.com", KEY));

    assertFails(AccessError.Code.FORBIDDEN, create.execute(FORMER_ROOT,
        "Duda Alves", "duda@example.com", KEY));
  }

  @Test
  void refusesTheCreatedRoleToTheMemberWhoLeft() {
    var command = createRoleCommand();
    answered(createRole().execute(command, KEY));
    leave(BIA);

    assertFails(AccessError.Code.FORBIDDEN, createRole().execute(command, KEY));
  }

  @Test
  void theLostRaceDoesNotTurnTheLostPermissionIntoTheAnswer() {
    var command = createRoleCommand();
    answered(createRole().execute(command, KEY));
    demoteToReader(BIA);
    legal.receipts.missNext();

    assertFails(AccessError.Code.FORBIDDEN, createRole().execute(command, KEY));
  }

  @Test
  void theLostRaceDoesNotTurnTheLostAdministrationIntoTheAnswer() {
    answered(createWorkspace().execute(ROOT, "Compras", KEY));
    legal.receipts.missNext();

    assertFails(AccessError.Code.FORBIDDEN,
        createWorkspace().execute(FORMER_ROOT, "Compras", KEY));
  }

  @Test
  void repeatsTheRoleDeletionToTheMemberWhoLeft() {
    DeleteRole delete = new DeleteRole(legal.resolveGrants, legal.roles,
        legal.memberships, legal.receipts);
    var command = new DeleteRole.Command(actor(BIA), ID, READER,
        legal.roleRevision(READER));
    answered(delete.execute(command, KEY));
    leave(BIA);

    var repeated = answered(delete.execute(command, KEY));
    assertTrue(repeated.replayed(), "the answer comes from the receipt");
  }

  @Test
  void repeatsTheGroupDeletionToWhoLostTheDirectoryManagement() {
    team();
    DeleteGroup delete = new DeleteGroup(legal.resolveGrants, legal.groups,
        legal.receipts);
    var command = new DeleteGroup.Command(actor(ANA), ID, TEAM,
        legal.groupRevision(TEAM));
    answered(delete.execute(command, KEY));
    demoteToReader(ANA);

    var repeated = answered(delete.execute(command, KEY));
    assertTrue(repeated.replayed(), "the answer comes from the receipt");
  }

  @Test
  void repeatsTheWorkspaceDeletionToWhoNoLongerAdministersThePlatform() {
    DeleteWorkspace delete = new DeleteWorkspace(legal.resolveGrants,
        legal.workspaces, legal.clock, legal.receipts);
    ExpectedRevision read = legal.workspaceRevision(ID);
    answered(delete.execute(
        new DeleteWorkspace.Command(ROOT, ID, "request-1", read), KEY));

    var repeated = answered(delete.execute(
        new DeleteWorkspace.Command(FORMER_ROOT, ID, "request-1", read), KEY));
    assertTrue(repeated.replayed(), "the answer comes from the receipt");
  }

  @Test
  void repeatsTheDeactivationToWhoNoLongerAdministersThePlatform() {
    DeactivatePerson deactivate = new DeactivatePerson(legal.identities,
        legal.people, legal.receipts);
    answered(deactivate.execute(ROOT, CAIO, KEY));

    var repeated = answered(deactivate.execute(FORMER_ROOT, CAIO, KEY));
    assertTrue(repeated.replayed(), "the answer comes from the receipt");
  }

  @Test
  void repeatsTheRemovalOfWhoLeftByTheirOwnRequest() {
    RemoveMember remove = new RemoveMember(legal.resolveGrants,
        legal.memberships, legal.groups, legal.agents, legal.receipts);
    answered(
        remove.execute(actor(BIA), ID, BIA, legal.memberRevision(BIA), KEY));

    var repeated = answered(
        remove.execute(actor(BIA), ID, BIA, legal.memberRevision(BIA), KEY));
    assertTrue(repeated.replayed(), "the answer comes from the receipt");
  }

  @Test
  void leavesTheProviderAloneForWhoNoLongerAdministersThePlatform() {
    deactivatedOnceWithTheProviderStepsForgotten();

    replayed(deactivation().execute(FORMER_ROOT, CAIO, KEY));

    assertProviderUntouched();
  }

  @Test
  void theLostRaceAlsoLeavesTheProviderAlone() {
    deactivatedOnceWithTheProviderStepsForgotten();
    legal.receipts.missNext();

    replayed(deactivation().execute(FORMER_ROOT, CAIO, KEY));

    assertProviderUntouched();
  }

  @Test
  void repeatsTheUpdatedRoleThatSomeoneElseDeleted() {
    UpdateRole update = new UpdateRole(legal.resolveGrants, legal.roles,
        legal.receipts);
    var command = new UpdateRole.Command(actor(BIA), ID, READER, "Visitante",
        Set.of(Permission.BOARDS_READ), legal.roleRevision(READER));
    answered(update.execute(command, KEY));
    DeleteRole delete = new DeleteRole(legal.resolveGrants, legal.roles,
        legal.memberships, legal.receipts);
    answered(delete.execute(
        new DeleteRole.Command(ROOT, ID, READER, legal.roleRevision(READER)),
        new CommandKey(new IdempotencyKey("key-2"), "hash-2")));

    var repeated = replayed(update.execute(command, KEY));

    assertEquals("Visitante", repeated.value().name());
  }

  private void deactivatedOnceWithTheProviderStepsForgotten() {
    answered(deactivation().execute(ROOT, CAIO, KEY));
    legal.identities.disabled.clear();
    legal.identities.signedOut.clear();
  }

  private void assertProviderUntouched() {
    assertEquals(Set.of(), legal.identities.disabled);
    assertEquals(Set.of(), legal.identities.signedOut);
  }

  private DeactivatePerson deactivation() {
    return new DeactivatePerson(legal.identities, legal.people,
        legal.receipts);
  }

  private CreateWorkspace createWorkspace() {
    return new CreateWorkspace(legal.workspaces, legal.ids(WorkspaceId::new),
        legal.ids(RoleId::new), legal.receipts);
  }

  private CreateRole createRole() {
    return new CreateRole(legal.resolveGrants, legal.roles,
        legal.ids(RoleId::new), legal.receipts);
  }

  private static CreateRole.Command createRoleCommand() {
    return new CreateRole.Command(actor(BIA), ID, "Auditor",
        Set.of(Permission.BOARDS_READ));
  }

  private void demoteToReader(PersonId person) {
    leave(person);
    legal.join(person, READER);
  }

  private void leave(PersonId person) {
    await(legal.memberships
        .remove(await(legal.memberships.find(ID, person)), List.of()));
  }

  private void team() {
    legal.group(TEAM.value(), GroupKind.GROUP, "Fiscal", ANA);
  }
}
