package dev.processplatform.access.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.AccessError.Code;

class PendingMembershipTest {

  private static final Workspace LEGAL = new Workspace(new WorkspaceId("w-1"),
      "Jurídico");
  private static final Role MANAGER = Role.create(new RoleId("r-manager"),
      "Gestor", EnumSet.of(Permission.MEMBERS_MANAGE, Permission.BOARDS_READ));
  private static final Role READER = Role.create(new RoleId("r-reader"),
      "Leitor", Set.of(Permission.BOARDS_READ));
  private static final List<Role> ROLES = List.of(MANAGER, READER);
  private static final PersonId ANA = new PersonId("p-ana");
  private static final PersonId BIA = new PersonId("p-bia");
  private static final Instant AT = Instant.parse("2026-12-17T10:00:00Z");

  private static Membership pending() {
    return Membership.invite(LEGAL.id(), BIA, Set.of(READER.id()), AT);
  }

  @Test
  void aNewInvitationIsPendingAndUnsaved() {
    Membership invited = pending();

    assertTrue(invited.pending());
    assertEquals(MembershipStatus.PENDING, invited.status());
    assertEquals(AT, invited.invitedAt());
    assertEquals(0, invited.version());
  }

  @Test
  void aPendingMembershipNeedsTheDateOfTheInvitation() {
    WorkspaceId workspace = LEGAL.id();
    Set<RoleId> roles = Set.of(READER.id());

    assertThrows(NullPointerException.class,
        () -> Membership.invite(workspace, BIA, roles, null));
  }

  @Test
  void activatingKeepsTheRolesTheVersionAndTheDate() {
    Membership saved = pending().savedAs(1);

    Membership active = saved.activated();

    assertFalse(active.pending());
    assertEquals(saved.roles(), active.roles());
    assertEquals(1, active.version());
    assertEquals(AT, active.invitedAt());
  }

  @Test
  void changingTheRolesOfAPendingMemberKeepsItPending() {
    Membership changed = pending().withRoles(Set.of(MANAGER.id()));

    assertTrue(changed.pending());
    assertEquals(Set.of(MANAGER.id()), changed.roles());
  }

  @Test
  void theAttributesSurviveTheOtherChangesOfTheMember() {
    MemberAttributes south = new MemberAttributes(Map.of("regiao", "Sul"));

    Membership described = pending().withAttributes(south);

    assertEquals(MemberAttributes.none(), pending().attributes());
    assertEquals(south, described.attributes());
    assertEquals(south, described.savedAs(2).attributes());
    assertEquals(south, described.activated().attributes());
    assertEquals(south,
        described.withRoles(Set.of(MANAGER.id())).attributes());
    assertTrue(described.pending());
    assertEquals(AT, described.invitedAt());
  }

  @Test
  void aMembershipCreatedTheUsualWayIsActiveWithoutDate() {
    Membership member = Membership.create(LEGAL.id(), BIA,
        Set.of(READER.id()));

    assertEquals(MembershipStatus.ACTIVE, member.status());
    assertEquals(null, member.invitedAt());
  }

  @Test
  void aPendingMemberDoesNotParticipateUntilActivated() {
    Actor bia = new Actor(BIA, false);

    Optional<Membership> invitation = Optional.of(pending());
    AccessError denied = assertThrows(AccessError.class,
        () -> Grants.of(LEGAL, ROLES, bia, invitation));
    assertEquals(Code.FORBIDDEN, denied.code());
    assertThrows(AccessError.class,
        () -> Grants.requireParticipation(bia, invitation));

    Grants activated = Grants.of(LEGAL, ROLES, bia,
        Optional.of(pending().activated()));
    assertEquals(READER.permissions(), activated.held());
  }

  @Test
  void thePlatformAdministratorIsNotAffectedByAPendingMembership() {
    Grants grants = Grants.of(LEGAL, ROLES, new Actor(BIA, true),
        Optional.of(pending()));

    assertEquals(Permission.all(), grants.held());
  }

  @Test
  void invitingNeedsMemberManagementAndOnlyGrantsWhatTheInviterHas() {
    Grants manager = Grants.of(LEGAL, ROLES, new Actor(ANA, false),
        Optional.of(Membership.create(LEGAL.id(), ANA, Set.of(MANAGER.id()))));
    Grants reader = Grants.of(LEGAL, ROLES, new Actor(ANA, false),
        Optional.of(Membership.create(LEGAL.id(), ANA, Set.of(READER.id()))));

    Membership invited = manager.invitedMember(BIA, Set.of(READER.id()), AT);

    assertTrue(invited.pending());
    assertEquals(LEGAL.id(), invited.workspace());
    Set<RoleId> reading = Set.of(READER.id());
    assertEquals(Code.FORBIDDEN, assertThrows(AccessError.class,
        () -> reader.invitedMember(BIA, reading, AT)).code());
    Set<RoleId> unknown = Set.of(new RoleId("r-nope"));
    assertEquals(Code.INVALID_INPUT,
        assertThrows(AccessError.class,
            () -> manager.invitedMember(BIA, unknown, AT))
            .code());
  }

  @Test
  void anInvitationAcceptsAProfileWithoutName() {
    assertEquals(new Profile("", "bia@example.com"),
        Profile.forInvitation(null, " bia@example.com "));
    assertEquals(Code.INVALID_INPUT, assertThrows(AccessError.class,
        () -> Profile.forInvitation("Bia", "bia")).code());
    assertEquals(Code.INVALID_INPUT, assertThrows(AccessError.class,
        () -> Profile.forInvitation("Bia", null)).code());
    String tooLong = "x".repeat(Profile.MAX_NAME_LENGTH + 1);
    assertEquals(Code.INVALID_INPUT,
        assertThrows(AccessError.class,
            () -> Profile.forInvitation(tooLong, "bia@example.com"))
            .code());
  }

  @Test
  void anInvitedPersonWaitsForTheFirstLoginAndKeepsTheMarkWhenSynced() {
    Person invited = Person.invited(BIA,
        new Profile("Bia", "bia@example.com"));

    assertTrue(invited.awaitingFirstLogin());
    assertTrue(invited.syncedWith(new Profile("Bia Lima", "bia@example.com"))
        .awaitingFirstLogin());
    assertFalse(new Person(BIA, new Profile("Bia", "bia@example.com"))
        .awaitingFirstLogin());
  }
}
