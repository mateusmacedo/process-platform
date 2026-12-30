package dev.processplatform.access.core.application.service;

import static dev.processplatform.access.core.application.service.KeyedLegalWorkspace.KEY;
import static dev.processplatform.access.core.application.service.KeyedLegalWorkspace.answered;
import static dev.processplatform.access.core.application.service.KeyedLegalWorkspace.replayed;
import static dev.processplatform.access.core.application.service.LegalWorkspace.BIA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ID;
import static dev.processplatform.access.core.application.service.LegalWorkspace.READER;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ROOT;
import static dev.processplatform.access.core.application.service.LegalWorkspace.actor;
import static dev.processplatform.access.core.application.service.LegalWorkspace.assertFails;
import static dev.processplatform.access.core.application.service.LegalWorkspace.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.Person;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.Profile;
import org.junit.jupiter.api.Test;

/** NOTE: os pontos de queda da seção 2.1 do desenho do pacote do acesso. */
class InterruptedInvitationTest {

  private static final Profile DUDA = new Profile("Duda Alves",
      "duda@example.com");

  private final KeyedLegalWorkspace legal = new KeyedLegalWorkspace();

  @Test
  void adoptsTheConfirmedAccountLeftWithoutAPerson() {
    ExternalIdentity account = await(legal.identities.create(DUDA));
    int accounts = legal.identities.people.size();

    Replayable<WorkspaceMember> invited = answered(invitation());

    Person person = await(legal.people.findByIdentity(account));
    assertNotNull(person, "the account is registered");
    assertEquals(person.id(), invited.value().membership().person());
    assertTrue(invited.value().membership().pending());
    assertEquals(accounts, legal.identities.people.size());
  }

  @Test
  void doesNotAdoptAnAccountWithAnUnconfirmedEmail() {
    ExternalIdentity account = await(legal.identities.create(DUDA));
    legal.identities.unverified.add(account);

    assertFails(AccessError.Code.IDENTITY_EXISTS, invitation());

    assertNull(await(legal.people.findByIdentity(account)));
  }

  @Test
  void invitesAsPendingThePersonRegisteredBeforeTheMembership() {
    ExternalIdentity account = await(legal.identities.create(DUDA));
    await(legal.people.register(
        Person.invited(new PersonId("p-duda"), DUDA), account));

    Replayable<WorkspaceMember> invited = answered(invitation());

    assertTrue(invited.value().membership().pending(),
        "the invitation is still waiting for the first sign in");
  }

  @Test
  void repeatsTheInvitationInsteadOfAlreadyMember() {
    Replayable<WorkspaceMember> first = answered(invitation());

    Replayable<WorkspaceMember> second = replayed(invitation());

    assertEquals(first.value().membership(), second.value().membership());
    assertEquals(first.value().profile(), second.value().profile());
  }

  @Test
  void theLoserThatFindsTheMemberRepeatsTheWinnerAnswer() {
    Replayable<WorkspaceMember> winner = answered(invitation());
    legal.receipts.missNext();

    Replayable<WorkspaceMember> loser = replayed(invitation());

    assertEquals(winner.value().membership(), loser.value().membership());
  }

  @Test
  void adoptsTheConfirmedAccountWhenCreatingAPerson() {
    ExternalIdentity account = await(legal.identities.create(DUDA));
    CreatePerson create = new CreatePerson(legal.identities, legal.people,
        legal.ids(PersonId::new), legal.receipts);

    Replayable<Person> created = answered(
        create.execute(ROOT, DUDA.name(), DUDA.email(), KEY));

    assertEquals(created.value(),
        await(legal.people.findByIdentity(account)));
  }

  private io.smallrye.mutiny.Uni<Replayable<WorkspaceMember>> invitation() {
    InvitePerson invite = new InvitePerson(legal.resolveGrants,
        legal.identities, legal.people, legal.memberships,
        legal.ids(PersonId::new), legal.clock, legal.receipts);
    return invite.execute(new InvitePerson.Command(actor(BIA), ID, DUDA.name(),
        DUDA.email(), READER), KEY);
  }
}
