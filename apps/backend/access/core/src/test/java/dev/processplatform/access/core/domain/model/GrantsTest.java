package dev.processplatform.access.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.AccessError.Code;

class GrantsTest {

  private static final Workspace LEGAL = new Workspace(new WorkspaceId("w-1"),
      "Jurídico");
  private static final Role ADMIN = Role.administrator(new RoleId("r-admin"));
  private static final Role MANAGER = Role.create(new RoleId("r-manager"),
      "Gestor", EnumSet.of(Permission.ROLES_MANAGE, Permission.MEMBERS_MANAGE,
          Permission.BOARDS_READ, Permission.BOARDS_UPDATE));
  private static final Role READER = Role.create(new RoleId("r-reader"),
      "Leitor", Set.of(Permission.BOARDS_READ));
  private static final List<Role> ROLES = List.of(ADMIN, MANAGER, READER);
  private static final PersonId ANA = new PersonId("p-ana");
  private static final PersonId BIA = new PersonId("p-bia");

  private static Grants of(Role... assigned) {
    return over(ROLES, assigned);
  }

  private static Grants over(List<Role> roles, Role... assigned) {
    Set<RoleId> ids = Set.copyOf(List.of(assigned).stream().map(Role::id)
        .toList());
    return Grants.of(LEGAL, roles, new Actor(ANA, false),
        Optional.of(Membership.create(LEGAL.id(), ANA, ids)));
  }

  private static void assertFails(Code code, Executable action) {
    assertEquals(code, assertThrows(AccessError.class, action).code());
  }

  @Test
  void givesEveryPermissionToThePlatformAdministrator() {
    Grants grants = Grants.of(LEGAL, ROLES, new Actor(ANA, true),
        Optional.empty());

    assertEquals(Permission.all(), grants.held());
    assertEquals(LEGAL, grants.workspace());
    assertEquals(ROLES, grants.roles());
  }

  @Test
  void sumsThePermissionsOfTheRolesOfAMember() {
    assertEquals(MANAGER.permissions(), of(MANAGER, READER).held());
  }

  @Test
  void refusesWhoDoesNotParticipate() {
    assertFails(Code.FORBIDDEN, () -> Grants.of(LEGAL, ROLES,
        new Actor(ANA, false), Optional.empty()));
  }

  @Test
  void refusesWhoDoesNotParticipateWithoutKnowingTheWorkspace() {
    assertFails(Code.FORBIDDEN, () -> Grants
        .requireParticipation(new Actor(ANA, false), Optional.empty()));
  }

  @Test
  void admitsAMemberWithoutKnowingTheWorkspace() {
    Actor ana = new Actor(ANA, false);
    Optional<Membership> membership = Optional
        .of(Membership.create(LEGAL.id(), ANA, Set.of(READER.id())));

    assertDoesNotThrow(() -> Grants.requireParticipation(ana, membership));
  }

  @Test
  void admitsThePlatformAdministratorWithoutMembership() {
    Actor administrator = new Actor(ANA, true);

    assertDoesNotThrow(
        () -> Grants.requireParticipation(administrator, Optional.empty()));
  }

  @Test
  void requiresMemberManagementOnItsOwn() {
    of(MANAGER).requireMemberManagement();
    assertFails(Code.FORBIDDEN, () -> of(READER).requireMemberManagement());
  }

  @Test
  void createsARoleWithinTheHeldPermissions() {
    Role created = of(MANAGER).newRole(new RoleId("r-new"), "Revisor",
        Set.of(Permission.BOARDS_READ));

    assertEquals(Role.create(new RoleId("r-new"), "Revisor",
        Set.of(Permission.BOARDS_READ)), created);
  }

  @Test
  void refusesARoleWithAPermissionTheActorLacks() {
    assertFails(Code.FORBIDDEN, () -> of(MANAGER).newRole(new RoleId("r-new"),
        "Removedor", Set.of(Permission.BOARDS_DELETE)));
  }

  @Test
  void refusesToManageRolesWithoutThePermission() {
    assertFails(Code.FORBIDDEN, () -> of(READER).newRole(new RoleId("r-new"),
        "Outro", Set.of(Permission.BOARDS_READ)));
    assertFails(Code.FORBIDDEN, () -> of(READER).changedRole(READER.id(),
        "Outro", Set.of(Permission.BOARDS_READ)));
  }

  @Test
  void changesARoleKeepingItsVersion() {
    Role saved = new Role(READER.id(), READER.name(), READER.permissions(), 3);
    Grants grants = Grants.of(LEGAL, List.of(MANAGER, saved),
        new Actor(ANA, false),
        Optional.of(Membership.create(LEGAL.id(), ANA, Set.of(MANAGER.id()))));

    Role changed = grants.changedRole(READER.id(), "Leitura",
        Set.of(Permission.BOARDS_READ, Permission.BOARDS_UPDATE));

    assertEquals(new Role(READER.id(), "Leitura",
        Set.of(Permission.BOARDS_READ, Permission.BOARDS_UPDATE), 3), changed);
  }

  @Test
  void refusesToTakeRolesManageFromTheLastRoleThatHasIt() {
    Grants grants = over(List.of(ADMIN, READER), ADMIN);

    assertFails(Code.LAST_ADMIN_ROLE, () -> grants.changedRole(ADMIN.id(),
        "Administrador", Set.of(Permission.BOARDS_READ)));
  }

  @Test
  void keepsTheLastRoleThatManagesRolesEditableWhileItKeepsThePermission() {
    Grants grants = over(List.of(ADMIN, READER), ADMIN);

    Role renamed = grants.changedRole(ADMIN.id(), "Dono", ADMIN.permissions());

    assertEquals(
        new Role(ADMIN.id(), "Dono", ADMIN.permissions(), ADMIN.version()),
        renamed);
  }

  @Test
  void takesRolesManageFromARoleWhileAnotherOneKeepsIt() {
    Role changed = of(ADMIN).changedRole(MANAGER.id(), "Gestor",
        Set.of(Permission.BOARDS_READ));

    assertEquals(Set.of(Permission.BOARDS_READ), changed.permissions());
  }

  @Test
  void refusesTheChangeBeforeTheLastRoleCheckWhenTheActorLacksAPermission() {
    Grants grants = over(List.of(MANAGER, READER), MANAGER);

    assertFails(Code.FORBIDDEN, () -> grants.changedRole(MANAGER.id(),
        "Gestor", Set.of(Permission.BOARDS_DELETE)));
  }

  @Test
  void refusesToChangeARoleStrongerThanTheActor() {
    assertFails(Code.FORBIDDEN, () -> of(MANAGER).changedRole(ADMIN.id(),
        "Admin", Set.of(Permission.BOARDS_READ)));
  }

  @Test
  void refusesToRaiseARoleAboveTheActor() {
    assertFails(Code.FORBIDDEN, () -> of(MANAGER).changedRole(READER.id(),
        "Leitor", Set.of(Permission.BOARDS_DELETE)));
  }

  @Test
  void reportsAnUnknownRole() {
    assertFails(Code.NOT_FOUND, () -> of(ADMIN).changedRole(
        new RoleId("r-unknown"), "X", Set.of(Permission.BOARDS_READ)));
  }

  @Test
  void addsAMemberWithRolesTheActorCanGrant() {
    assertEquals(Membership.create(LEGAL.id(), BIA, Set.of(READER.id())),
        of(MANAGER).newMember(BIA, Set.of(READER.id())));
  }

  @Test
  void refusesToAssignARoleStrongerThanTheActor() {
    assertFails(Code.FORBIDDEN,
        () -> of(MANAGER).newMember(BIA, Set.of(ADMIN.id())));
  }

  @Test
  void refusesToManageMembersWithoutThePermission() {
    Membership bia = Membership.create(LEGAL.id(), BIA, Set.of(READER.id()));

    assertFails(Code.FORBIDDEN,
        () -> of(READER).newMember(BIA, Set.of(READER.id())));
    assertFails(Code.FORBIDDEN, () -> of(READER).requireRemovable(bia));
  }

  @Test
  void managesTheDirectoryOnlyWithWorkspaceManage() {
    Membership bia = Membership.create(LEGAL.id(), BIA, Set.of(READER.id()));
    DirectoryGroup sales = DirectoryGroup.create(new GroupId("g-1"),
        GroupKind.GROUP, "Vendas", Set.of(BIA));
    MemberAttributes south = new MemberAttributes(Map.of("regiao", "Sul"));

    of(ADMIN).requireDirectoryManagement();
    assertEquals(sales, of(ADMIN).newGroup(sales.id(), sales.kind(),
        sales.name(), sales.members(), List.of(bia)));
    assertEquals(sales.changedTo("Comercial", Set.of()), of(ADMIN)
        .changedGroup(sales, "Comercial", Set.of(), List.of(bia)));
    assertEquals(south,
        of(ADMIN).memberWithAttributes(bia, south).attributes());
    assertFails(Code.FORBIDDEN,
        () -> of(MANAGER).requireDirectoryManagement());
    assertFails(Code.FORBIDDEN, () -> of(MANAGER).newGroup(sales.id(),
        sales.kind(), sales.name(), Set.of(), List.of()));
    assertFails(Code.FORBIDDEN, () -> of(MANAGER).changedGroup(sales,
        sales.name(), Set.of(), List.of()));
    assertFails(Code.FORBIDDEN,
        () -> of(MANAGER).memberWithAttributes(bia, south));
  }

  @Test
  void groupsOnlyWhoParticipatesInTheWorkspace() {
    DirectoryGroup sales = DirectoryGroup.create(new GroupId("g-1"),
        GroupKind.GROUP, "Vendas", Set.of());

    assertFails(Code.INVALID_INPUT, () -> of(ADMIN).newGroup(sales.id(),
        sales.kind(), sales.name(), Set.of(BIA), List.of()));
    assertFails(Code.INVALID_INPUT, () -> of(ADMIN).changedGroup(sales,
        sales.name(), Set.of(BIA), List.of()));
  }

  @Test
  void rejectsARoleThatTheWorkspaceDoesNotHave() {
    assertFails(Code.INVALID_INPUT,
        () -> of(ADMIN).newMember(BIA, Set.of(new RoleId("r-unknown"))));
  }

  @Test
  void rejectsAMemberWithoutRoles() {
    assertFails(Code.INVALID_INPUT, () -> of(ADMIN).newMember(BIA, Set.of()));
  }

  @Test
  void reassignsAMemberKeepingTheVersion() {
    Membership saved = new Membership(LEGAL.id(), BIA, Set.of(READER.id()), 2);

    assertEquals(new Membership(LEGAL.id(), BIA, Set.of(MANAGER.id()), 2),
        of(MANAGER).reassigned(saved, Set.of(MANAGER.id())));
  }

  @Test
  void refusesToTouchAMemberStrongerThanTheActor() {
    Membership admin = Membership.create(LEGAL.id(), BIA, Set.of(ADMIN.id()));

    assertFails(Code.FORBIDDEN,
        () -> of(MANAGER).reassigned(admin, Set.of(READER.id())));
    assertFails(Code.FORBIDDEN, () -> of(MANAGER).requireRemovable(admin));
  }

  @Test
  void allowsRemovingAMemberTheActorOutranks() {
    Membership reader = Membership.create(LEGAL.id(), BIA,
        Set.of(READER.id()));

    assertDoesNotThrow(() -> of(MANAGER).requireRemovable(reader));
  }
}
