package dev.processplatform.access.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.AccessError.Code;

class ValueObjectsTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final PersonId ANA = new PersonId("person-1");

  private static void assertFails(Code code, Executable action) {
    assertEquals(code, assertThrows(AccessError.class, action).code());
  }

  @Test
  void personIdRejectsMissingOrBlankValue() {
    assertThrows(NullPointerException.class, () -> new PersonId(null));
    assertThrows(IllegalArgumentException.class, () -> new PersonId(" "));
  }

  @Test
  void externalIdentityRejectsMissingOrBlankParts() {
    assertThrows(NullPointerException.class,
        () -> new ExternalIdentity(null, "sub"));
    assertThrows(NullPointerException.class,
        () -> new ExternalIdentity("issuer", null));
    assertThrows(IllegalArgumentException.class,
        () -> new ExternalIdentity(" ", "sub"));
    assertThrows(IllegalArgumentException.class,
        () -> new ExternalIdentity("issuer", ""));
  }

  @Test
  void profileTreatsMissingPartsAsEmptyAndTrimsTheRest() {
    Profile profile = new Profile(" Ana ", null);

    assertEquals("Ana", profile.name());
    assertEquals("", profile.email());
    assertFalse(profile.isEmpty());
    assertTrue(new Profile(null, " ").isEmpty());
    assertFalse(new Profile(null, "ana@example.com").isEmpty());
  }

  @Test
  void personRequiresIdAndProfile() {
    Profile ana = new Profile("Ana", "ana@example.com");

    assertThrows(NullPointerException.class, () -> new Person(null, ana));
    assertThrows(NullPointerException.class, () -> new Person(ANA, null));
  }

  @Test
  void personKeepsTheStoredProfileWhenTheProviderSendsNone() {
    Person ana = new Person(ANA, new Profile("Ana", "ana@example.com"));

    assertSame(ana, ana.syncedWith(new Profile(null, null)));
    assertSame(ana, ana.syncedWith(new Profile("Ana", "ana@example.com")));
  }

  @Test
  void personTakesTheProfileTheProviderSends() {
    Person ana = new Person(ANA, new Profile("Ana", "ana@example.com"));
    Profile renamed = new Profile("Ana Souza", "ana@example.com");

    assertEquals(new Person(ANA, renamed), ana.syncedWith(renamed));
  }

  @Test
  void onlyThePlatformAdministratorPassesTheAdministratorCheck() {
    new Actor(ANA, true).requirePlatformAdmin();

    assertFails(Code.FORBIDDEN,
        () -> new Actor(ANA, false).requirePlatformAdmin());
  }

  @Test
  void workspaceRoleAndGroupIdsRejectBlankValues() {
    assertThrows(IllegalArgumentException.class, () -> new WorkspaceId(" "));
    assertThrows(IllegalArgumentException.class, () -> new RoleId(""));
    assertThrows(IllegalArgumentException.class, () -> new GroupId(" "));
    assertThrows(NullPointerException.class, () -> new GroupId(null));
  }

  @Test
  void workspaceNameIsTrimmedRequiredAndLimited() {
    assertEquals("Jurídico", new Workspace(WORKSPACE, " Jurídico ").name());
    assertFails(Code.INVALID_INPUT, () -> new Workspace(WORKSPACE, null));
    assertFails(Code.INVALID_INPUT, () -> new Workspace(WORKSPACE, " "));
    assertFails(Code.INVALID_INPUT, () -> new Workspace(WORKSPACE,
        "x".repeat(DisplayName.MAX_LENGTH + 1)));
  }

  @Test
  void roleNeedsAtLeastOnePermissionAndListsThemInCatalogOrder() {
    Role role = Role.create(new RoleId("r-1"), "Papel",
        Set.of(Permission.TASKS_READ, Permission.BOARDS_READ));

    assertEquals(List.of(Permission.BOARDS_READ, Permission.TASKS_READ),
        List.copyOf(role.permissions()));
    assertEquals(0, role.version());
    assertFails(Code.INVALID_INPUT,
        () -> Role.create(new RoleId("r-1"), "Papel", Set.of()));
  }

  @Test
  void administratorRoleHoldsTheWholeCatalog() {
    Role administrator = Role.administrator(new RoleId("r-admin"));

    assertEquals(Role.ADMINISTRATOR_NAME, administrator.name());
    assertEquals(Permission.all(), administrator.permissions());
  }

  @Test
  void membershipNeedsAtLeastOneRole() {
    assertFails(Code.INVALID_INPUT,
        () -> Membership.create(WORKSPACE, ANA, Set.of()));
  }

  @Test
  void theCatalogAndTheAdministratorHoldTheSuggestionPermissions() {
    List<String> suggestions = List.of("suggestions:read",
        "suggestions:manage");

    assertTrue(codesOf(Permission.all()).containsAll(suggestions));
    assertTrue(codesOf(Role.administrator(new RoleId("r-admin"))
        .permissions()).containsAll(suggestions));
  }

  private static List<String> codesOf(Set<Permission> permissions) {
    return permissions.stream().map(Permission::code).toList();
  }

  @Test
  void permissionCodesAreTheContractOfTheCatalog() {
    assertEquals(21, Permission.all().size());
    assertEquals("tasks:assign", Permission.TASKS_ASSIGN.code());
    assertEquals(Permission.PROCESSES_PUBLISH,
        Permission.fromCode("processes:publish"));
    assertEquals(Permission.EXECUTIONS_MANAGE,
        Permission.fromCode("executions:manage"));
    assertEquals(Permission.TASKS_ASSIGN, Permission.fromCode("tasks:assign"));
    assertEquals(Permission.EXECUTIONS_MIGRATE,
        Permission.fromCode("executions:migrate"));
    assertEquals(Permission.EXECUTIONS_OVERRIDE_CHECK,
        Permission.fromCode("executions:override-check"));
    assertFails(Code.INVALID_INPUT, () -> Permission.fromCode("boards:fly"));
    for (Permission permission : Permission.values()) {
      assertTrue(permission.code().matches("[a-z]+:[a-z]+(-[a-z]+)*"),
          permission.code());
    }
  }

  @Test
  void workspaceDeletedRejectsMissingPartsOrBlankCorrelation() {
    Instant now = Instant.parse("2026-12-17T01:42:08Z");
    assertThrows(NullPointerException.class,
        () -> new WorkspaceDeleted(null, ANA, now, "req"));
    assertThrows(NullPointerException.class,
        () -> new WorkspaceDeleted(WORKSPACE, null, now, "req"));
    assertThrows(NullPointerException.class,
        () -> new WorkspaceDeleted(WORKSPACE, ANA, null, "req"));
    assertThrows(NullPointerException.class,
        () -> new WorkspaceDeleted(WORKSPACE, ANA, now, null));
    assertThrows(IllegalArgumentException.class,
        () -> new WorkspaceDeleted(WORKSPACE, ANA, now, " "));
  }

  @Test
  void errorCodesAreStable() {
    assertEquals("invalid_input", AccessError.invalidInput("x").code().value());
    assertEquals("forbidden", AccessError.forbidden("x").code().value());
    assertEquals("not_found", AccessError.notFound("x").code().value());
    assertEquals("conflict", AccessError.conflict("x").code().value());
  }

  @Test
  void keepsThePersonStateWhenSyncingTheProfile() {
    Person inactive = new Person(ANA, new Profile("Ana", "ana@example.com"),
        false);

    Person synced = inactive.syncedWith(new Profile("Ana Maria",
        "ana@example.com"));

    assertFalse(synced.active());
  }

  @Test
  void startsActiveAndRefusesToActWhenInactive() {
    Person ana = new Person(ANA, new Profile("Ana", "ana@example.com"));

    assertTrue(ana.active());
    ana.requireActive();
    Person inactive = new Person(ANA, ana.profile(), false);
    AccessError refused = assertThrows(AccessError.class,
        inactive::requireActive);
    assertEquals(Code.PERSON_INACTIVE, refused.code());
  }
}
