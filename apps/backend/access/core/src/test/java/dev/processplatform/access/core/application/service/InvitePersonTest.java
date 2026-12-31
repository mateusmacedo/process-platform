package dev.processplatform.access.core.application.service;

import static dev.processplatform.access.core.application.service.Keyed.once;
import static dev.processplatform.access.core.application.service.Keyed.fresh;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ADMIN;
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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.AccessError.Code;
import dev.processplatform.access.core.domain.model.Membership;
import dev.processplatform.access.core.domain.model.MembershipStatus;
import dev.processplatform.access.core.domain.model.Person;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.Profile;
import dev.processplatform.access.core.domain.model.RoleId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

class InvitePersonTest {

  private static final Instant NOW = Instant.parse("2026-12-17T10:00:00Z");
  private static final String NEW_EMAIL = "novo@example.com";

  private final LegalWorkspace legal = new LegalWorkspace();
  private final InMemoryIdentityAdministration identities = new InMemoryIdentityAdministration();
  private final AtomicInteger ids = new AtomicInteger();
  private final InvitePerson invite = invitePerson(legal.memberships);

  private InvitePerson invitePerson(InMemoryMemberships memberships) {
    return new InvitePerson(legal.resolveGrants, identities, legal.people,
        memberships,
        () -> new PersonId("p-new-" + ids.incrementAndGet()),
        Clock.fixed(NOW, ZoneOffset.UTC), legal.receipts);
  }

  private Uni<WorkspaceMember> invite(PersonId by, String name, String email,
      RoleId role) {
    return once(
        invite.execute(new InvitePerson.Command(actor(by), ID, name, email,
            role), fresh()));
  }

  @Test
  void invitesANewPersonAsAPendingMemberAndCreatesThemInTheProvider() {
    WorkspaceMember invited = await(invite(ANA, "Nova Pessoa", NEW_EMAIL,
        READER));

    Membership membership = invited.membership();
    assertEquals(MembershipStatus.PENDING, membership.status());
    assertEquals(NOW, membership.invitedAt());
    assertEquals(membership.roles(), legal.memberships.lastGranted);
    assertEquals(Set.of(READER), membership.roles());
    assertEquals(NEW_EMAIL, invited.profile().email());
    assertEquals(1, identities.people.size());
    Person stored = await(legal.people.findByEmail(NEW_EMAIL));
    assertTrue(stored.awaitingFirstLogin());
    assertEquals(stored.id(), membership.person());
    assertEquals(membership, await(legal.memberships.find(ID,
        stored.id())));
  }

  @Test
  void acceptsAnInvitationWithoutName() {
    WorkspaceMember invited = await(invite(ANA, null, NEW_EMAIL, READER));

    assertEquals("", invited.profile().name());
    assertEquals(1, identities.people.size());
  }

  @Test
  void includesAPersonWhoAlreadyHasARecordWithoutNewEmail() {
    WorkspaceMember included = await(invite(ANA, null, "CAIO@example.com",
        READER));

    assertEquals(MembershipStatus.ACTIVE, included.membership().status());
    assertEquals(CAIO, included.membership().person());
    assertNull(included.membership().invitedAt());
    assertTrue(identities.people.isEmpty());
  }

  @Test
  void refusesAPersonWhoIsAlreadyAMember() {
    assertFails(Code.ALREADY_MEMBER,
        invite(ANA, null, "bia@example.com", READER));
    assertTrue(identities.people.isEmpty());
  }

  @Test
  void refusesToInviteTheSamePersonTwice() {
    await(invite(ANA, null, NEW_EMAIL, READER));

    assertFails(Code.ALREADY_MEMBER, invite(ANA, null, NEW_EMAIL, READER));
    assertEquals(1, identities.people.size());
  }

  @Test
  void refusesADeactivatedPerson() {
    await(legal.people.changeActive(CAIO, false));

    assertFails(Code.PERSON_INACTIVE,
        invite(ANA, null, "caio@example.com", READER));
  }

  @Test
  void refusesARoleTheInviterDoesNotHaveBeforeTouchingAnything() {
    assertFails(Code.FORBIDDEN, invite(BIA, null, NEW_EMAIL, ADMIN));

    assertTrue(identities.people.isEmpty());
    assertNull(await(legal.people.findByEmail(NEW_EMAIL)));
  }

  @Test
  void refusesWhoDoesNotManageMembersWithoutLookingUpTheEmail() {
    assertFails(Code.FORBIDDEN, invite(CAIO, null, "bia@example.com", READER));

    legal.join(CAIO, READER);
    assertFails(Code.FORBIDDEN, invite(CAIO, null, "bia@example.com", READER));
    assertTrue(identities.people.isEmpty());
  }

  @Test
  void refusesAnUnknownRoleAndAnInvalidEmail() {
    assertFails(Code.INVALID_INPUT,
        invite(ANA, null, NEW_EMAIL, new RoleId("r-nope")));
    assertFails(Code.INVALID_INPUT, invite(ANA, null, "sem-arroba", READER));
    assertFails(Code.INVALID_INPUT, invite(ANA, null, null, READER));
    assertTrue(identities.people.isEmpty());
  }

  @Test
  void answersNotFoundForAWorkspaceThatDoesNotExistToThePlatformAdmin() {
    assertFails(Code.NOT_FOUND,
        once(invite.execute(new InvitePerson.Command(ROOT,
            new WorkspaceId("w-nope"), null, NEW_EMAIL, READER), fresh())));
  }

  @Test
  void adoptsAPersonTheProviderAlreadyHasButTheAccessDoesNot() {
    identities.create(new Profile("X", NEW_EMAIL)).await()
        .atMost(LegalWorkspace.TIMEOUT);

    WorkspaceMember adopted = await(invite(ANA, null, NEW_EMAIL, READER));

    assertEquals(MembershipStatus.PENDING, adopted.membership().status());
    assertEquals(new PersonId("p-new-1"), adopted.membership().person());
    assertEquals(1, identities.people.size());
  }

  @Test
  void refusesAnUnconfirmedAccountThatTheAccessDoesNotKnow() {
    identities.unverified.add(await(identities
        .create(new Profile("X", NEW_EMAIL))));

    assertFails(Code.IDENTITY_EXISTS, invite(ANA, null, NEW_EMAIL, READER));
    assertNull(await(legal.memberships.find(ID, new PersonId("p-new-1"))));
  }

  @Test
  void reportsAnUnavailableProviderAndRecordsNothing() {
    identities.unavailable = true;

    assertFails(Code.IDENTITY_UNAVAILABLE,
        invite(ANA, null, NEW_EMAIL, READER));
    assertNull(await(legal.people.findByEmail(NEW_EMAIL)));
  }

  @Test
  void keepsThePersonWhenTheMembershipCannotBeSavedAndIncludesThemOnRetry() {
    InMemoryMemberships failing = new InMemoryMemberships() {
      @Override
      public Uni<Membership> save(Membership membership) {
        return Uni.createFrom().failure(
            AccessError.conflict("falhou"));
      }
    };
    InvitePerson broken = invitePerson(failing);

    assertFails(Code.CONFLICT, once(broken.execute(
        new InvitePerson.Command(actor(ANA), ID, null, NEW_EMAIL, READER),
        fresh())));
    assertNotNull(await(legal.people.findByEmail(NEW_EMAIL)));

    WorkspaceMember retried = await(invite(ANA, null, NEW_EMAIL, READER));

    assertEquals(MembershipStatus.PENDING, retried.membership().status());
    assertEquals(NOW, retried.membership().invitedAt());
    assertEquals(1, identities.people.size());
  }

  @Test
  void rejectsMissingArguments() {
    Clock clock = Clock.systemUTC();
    assertThrows(NullPointerException.class,
        () -> new InvitePerson.Command(null, ID, null, NEW_EMAIL, READER));
    assertThrows(NullPointerException.class,
        () -> new InvitePerson.Command(ROOT, null, null, NEW_EMAIL, READER));
    assertThrows(NullPointerException.class,
        () -> new InvitePerson.Command(ROOT, ID, null, NEW_EMAIL, null));
    var commandKey = fresh();
    assertThrows(NullPointerException.class,
        () -> invite.execute(null, commandKey));
    assertThrows(NullPointerException.class,
        () -> new InvitePerson(null, identities, legal.people,
            legal.memberships, () -> null, clock, legal.receipts));
    assertThrows(NullPointerException.class,
        () -> new InvitePerson(legal.resolveGrants, identities, null,
            legal.memberships, () -> null, clock, legal.receipts));
    assertThrows(NullPointerException.class,
        () -> new InvitePerson(legal.resolveGrants, identities, legal.people,
            null, () -> null, clock, legal.receipts));
    assertThrows(NullPointerException.class,
        () -> new InvitePerson(legal.resolveGrants, identities, legal.people,
            legal.memberships, () -> null, null, legal.receipts));
    assertThrows(NullPointerException.class,
        () -> new InvitePerson(legal.resolveGrants, identities, legal.people,
            legal.memberships, () -> null, clock, null));
  }
}
