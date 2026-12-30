package dev.processplatform.access.core.application.service;

import static dev.processplatform.access.core.application.service.LegalWorkspace.ANA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.CAIO;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ID;
import static dev.processplatform.access.core.application.service.LegalWorkspace.READER;
import static dev.processplatform.access.core.application.service.LegalWorkspace.assertFails;
import static dev.processplatform.access.core.application.service.LegalWorkspace.await;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.Membership;
import dev.processplatform.access.core.domain.model.Permission;
import dev.processplatform.access.core.domain.model.PersonId;

class ListMemberPermissionsTest {

  private final LegalWorkspace legal = new LegalWorkspace();
  private final InMemoryIdentityAdministration identities = new InMemoryIdentityAdministration();
  private final ListMemberPermissions listMemberPermissions = new ListMemberPermissions(
      legal.workspaces, legal.memberships, legal.roles, legal.people,
      identities);

  @BeforeEach
  void makeCaioAnAdministratorOfThePlatform() {
    identities.platformGroup.add(identityOf(CAIO));
  }

  @Test
  void givesEveryPermissionToAnAdministratorWhoIsNotAMember() {
    assertEquals(Permission.all(), permissionsOf(CAIO));
  }

  @Test
  void givesEveryPermissionToAnAdministratorWithAPendingInvitation() {
    await(legal.memberships.save(Membership.invite(ID, CAIO, Set.of(READER),
        Instant.parse("2026-12-30T10:00:00Z"))));

    assertEquals(Permission.all(), permissionsOf(CAIO));
  }

  @Test
  void answersAMemberWithoutAskingTheProvider() {
    identities.unavailable = true;

    assertEquals(Permission.all(), permissionsOf(ANA));
  }

  @Test
  void givesNothingToSomeoneRemovedFromTheGroup() {
    identities.platformGroup.clear();

    assertEquals(Set.of(), permissionsOf(CAIO));
  }

  @Test
  void failsInsteadOfAnsweringNothingWhenTheProviderIsDown() {
    identities.unavailable = true;

    assertFails(AccessError.Code.IDENTITY_UNAVAILABLE,
        listMemberPermissions.execute(ID, CAIO));
  }

  @Test
  void givesNothingToADeactivatedAdministrator() {
    await(legal.people.changeActive(CAIO, false));

    assertEquals(Set.of(), permissionsOf(CAIO));
  }

  private Set<Permission> permissionsOf(PersonId person) {
    return await(listMemberPermissions.execute(ID, person));
  }

  private ExternalIdentity identityOf(PersonId person) {
    return await(legal.people.identityOf(person));
  }
}
