package dev.processplatform.access.core.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.Membership;
import dev.processplatform.access.core.domain.model.MembershipStatus;
import dev.processplatform.access.core.domain.model.Person;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.Profile;
import dev.processplatform.access.core.domain.model.RoleId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

class IdentifyPersonInvitationTest {

  private static final Duration TIMEOUT = Duration.ofSeconds(2);
  private static final ExternalIdentity IDENTITY = new ExternalIdentity(
      "https://issuer.test/pool", "sub-nova");
  private static final Profile PROFILE = new Profile("Nova",
      "nova@example.com");
  private static final PersonId NOVA = new PersonId("p-nova");
  private static final WorkspaceId LEGAL = new WorkspaceId("w-legal");
  private static final WorkspaceId FINANCE = new WorkspaceId("w-finance");
  private static final Set<RoleId> READER = Set.of(new RoleId("r-reader"));
  private static final Instant INVITED_AT = Instant.parse(
      "2026-12-17T10:00:00Z");

  private final InMemoryPeople people = new InMemoryPeople();
  private final AtomicInteger reads = new AtomicInteger();
  private final InMemoryMemberships memberships = new InMemoryMemberships() {
    @Override
    public Uni<List<Membership>> of(PersonId person) {
      reads.incrementAndGet();
      return super.of(person);
    }
  };
  private final InMemoryIdentityProfiles provider = new InMemoryIdentityProfiles();
  private final IdentifyPerson identifyPerson = new IdentifyPerson(people,
      memberships, provider, () -> new PersonId("p-unused"));

  private Person identify() {
    provider.profiles.put(IDENTITY, PROFILE);
    return identifyPerson.execute(IDENTITY).await().atMost(TIMEOUT);
  }

  private void invite(WorkspaceId workspace) {
    memberships.save(Membership.invite(workspace, NOVA, READER, INVITED_AT))
        .await().atMost(TIMEOUT);
  }

  private void registerInvited() {
    people.register(Person.invited(NOVA, PROFILE), IDENTITY).await()
        .atMost(TIMEOUT);
  }

  private MembershipStatus statusIn(WorkspaceId workspace) {
    return memberships.find(workspace, NOVA).await().atMost(TIMEOUT).status();
  }

  @Test
  void activatesEveryPendingMembershipOnTheFirstAccessAndClearsTheMark() {
    registerInvited();
    invite(LEGAL);
    invite(FINANCE);

    identify();

    assertEquals(MembershipStatus.ACTIVE, statusIn(LEGAL));
    assertEquals(MembershipStatus.ACTIVE, statusIn(FINANCE));
    assertFalse(people.people.get(NOVA).awaitingFirstLogin());
  }

  @Test
  void keepsTheDateOfTheInvitationAfterActivating() {
    registerInvited();
    invite(LEGAL);

    identify();

    Membership active = memberships.find(LEGAL, NOVA).await().atMost(TIMEOUT);
    assertEquals(INVITED_AT, active.invitedAt());
    assertEquals(2, active.version());
  }

  @Test
  void doesNothingOnLaterAccesses() {
    registerInvited();
    invite(LEGAL);
    identify();
    int readsAfterTheFirst = reads.get();

    identify();
    identify();

    assertEquals(readsAfterTheFirst, reads.get());
    assertEquals(2, memberships.find(LEGAL, NOVA).await().atMost(TIMEOUT)
        .version());
  }

  @Test
  void doesNotReadMembershipsOfAPersonWhoWasNotInvited() {
    people.register(new Person(NOVA, PROFILE), IDENTITY).await()
        .atMost(TIMEOUT);

    identify();

    assertEquals(0, reads.get());
  }

  @Test
  void keepsTheMarkWhenThereIsNothingToActivateYet() {
    registerInvited();

    identify();

    assertTrue(people.people.get(NOVA).awaitingFirstLogin());
  }

  @Test
  void clearsTheMarkWhenEveryMembershipIsAlreadyActive() {
    registerInvited();
    memberships.save(Membership.create(LEGAL, NOVA, READER)).await()
        .atMost(TIMEOUT);

    identify();

    assertFalse(people.people.get(NOVA).awaitingFirstLogin());
  }

  @Test
  void keepsTheMarkAndRetriesWhenAnotherWriteWonTheMembership() {
    registerInvited();
    InMemoryMemberships racing = new InMemoryMemberships() {
      private boolean lost;

      @Override
      public Uni<Membership> save(Membership membership) {
        if (!lost && membership.status() == MembershipStatus.ACTIVE) {
          lost = true;
          return Uni.createFrom()
              .failure(AccessError.conflict("O membro mudou"));
        }
        return super.save(membership);
      }
    };
    racing.save(Membership.invite(LEGAL, NOVA, READER, INVITED_AT)).await()
        .atMost(TIMEOUT);
    IdentifyPerson racingIdentify = new IdentifyPerson(people, racing,
        provider, () -> new PersonId("p-unused"));

    racingIdentify.execute(IDENTITY).await().atMost(TIMEOUT);
    assertTrue(people.people.get(NOVA).awaitingFirstLogin());
    assertEquals(MembershipStatus.PENDING,
        racing.find(LEGAL, NOVA).await().atMost(TIMEOUT).status());

    racingIdentify.execute(IDENTITY).await().atMost(TIMEOUT);
    assertFalse(people.people.get(NOVA).awaitingFirstLogin());
    assertEquals(MembershipStatus.ACTIVE,
        racing.find(LEGAL, NOVA).await().atMost(TIMEOUT).status());
  }
}
