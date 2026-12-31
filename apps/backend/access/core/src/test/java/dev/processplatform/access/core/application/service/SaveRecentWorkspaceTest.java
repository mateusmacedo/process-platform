package dev.processplatform.access.core.application.service;

import static dev.processplatform.access.core.application.service.Keyed.once;
import static dev.processplatform.access.core.application.service.Keyed.fresh;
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.Membership;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.Role;
import dev.processplatform.access.core.domain.model.RoleId;
import dev.processplatform.access.core.domain.model.Workspace;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.ReceiptContended;
import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.idempotency.IdempotencyRefusal;
import org.junit.jupiter.api.Test;

class SaveRecentWorkspaceTest {

  private static final WorkspaceId PURCHASING = new WorkspaceId(
      "w-purchasing");
  private static final WorkspaceId UNKNOWN = new WorkspaceId("w-unknown");

  private final KeyedLegalWorkspace legal = new KeyedLegalWorkspace();
  private final InMemoryRecentWorkspaces recents = new InMemoryRecentWorkspaces();
  private final SaveRecentWorkspace save = new SaveRecentWorkspace(
      legal.resolveGrants, recents, legal.receipts);

  SaveRecentWorkspaceTest() {
    recents.receipts = legal.receipts;
    await(legal.workspaces.create(new Workspace(PURCHASING, "Compras"),
        Role.administrator(new RoleId("r-purchasing"))));
  }

  @Test
  void savesTheWorkspaceThatThePersonReaches() {
    answered(save.execute(command(ANA, ID), KEY));

    assertEquals(List.of(ID), recentsOf(ANA));
    assertNull(legal.receipts.written().getFirst().result());
  }

  @Test
  void letsThePlatformAdministratorSaveAnyExistingWorkspace() {
    answered(save.execute(new SaveRecentWorkspace.Command(ROOT, PURCHASING),
        KEY));

    assertEquals(List.of(PURCHASING), recentsOf(ROOT.person()));
  }

  @Test
  void answersNotFoundToThePlatformAdministratorForAnUnknownWorkspace() {
    assertFails(AccessError.Code.NOT_FOUND, save
        .execute(new SaveRecentWorkspace.Command(ROOT, UNKNOWN), KEY));
  }

  @Test
  void answersNotFoundForAWorkspaceOfOtherPeople() {
    assertFails(AccessError.Code.NOT_FOUND,
        save.execute(command(CAIO, ID), KEY));

    assertEquals(List.of(), recentsOf(CAIO));
    assertEquals(0, legal.receipts.written().size());
  }

  @Test
  void answersTheSameForTheUnknownAndTheUnreachableWorkspace() {
    AccessError unreachable = LegalWorkspace
        .failureOf(save.execute(command(CAIO, ID), KEY));
    AccessError unknown = LegalWorkspace
        .failureOf(save.execute(command(CAIO, UNKNOWN), KEY));

    assertEquals(unknown.code(), unreachable.code());
    assertEquals(unknown.getMessage(), unreachable.getMessage());
  }

  @Test
  void answersNotFoundWhileTheInvitationIsPending() {
    await(legal.memberships.save(Membership.invite(ID, CAIO, Set.of(READER),
        Instant.parse("2026-12-30T10:00:00Z"))));

    assertFails(AccessError.Code.NOT_FOUND,
        save.execute(command(CAIO, ID), KEY));
  }

  @Test
  void answersNotFoundForADeletedWorkspace() {
    await(once(new DeleteWorkspace(legal.resolveGrants, legal.workspaces,
        legal.clock, legal.receipts)
        .execute(new DeleteWorkspace.Command(ROOT, ID, "request-1",
            legal.workspaceRevision(ID)), fresh())));

    assertFails(AccessError.Code.NOT_FOUND,
        save.execute(command(ANA, ID), KEY));
  }

  @Test
  void doesNotReorderAgainWhenAnOlderRequestIsRepeated() {
    CommandKey second = new CommandKey(new IdempotencyKey("key-2"), "hash-2");
    answered(save.execute(command(ROOT, ID), KEY));
    answered(save.execute(command(ROOT, PURCHASING), second));

    replayed(save.execute(command(ROOT, ID), KEY));

    assertEquals(List.of(PURCHASING, ID), recentsOf(ROOT.person()));
  }

  @Test
  void answersTheRepetitionWithoutEffectAfterTheAccessIsGone() {
    answered(save.execute(command(BIA, ID), KEY));
    Membership mine = await(legal.memberships.find(ID, BIA));
    await(legal.memberships.remove(mine, List.of()));

    var repeated = answered(save.execute(command(BIA, ID), KEY));
    assertTrue(repeated.replayed(), "the answer comes from the receipt");
  }

  @Test
  void refusesTheSameKeyForAnotherWorkspace() {
    answered(save.execute(command(ROOT, ID), KEY));
    CommandKey reused = new CommandKey(KEY.key(), "hash-2");

    var attempt = save.execute(command(ROOT, PURCHASING), reused);
    IdempotencyRefusal refusal = assertThrows(IdempotencyRefusal.class,
        () -> await(attempt));

    assertEquals(IdempotencyRefusal.Code.KEY_REUSED, refusal.code());
    assertEquals(List.of(ID), recentsOf(ROOT.person()));
  }

  @Test
  void leavesTheContendedFailureWhenTheOtherAttemptIsStillRunning() {
    legal.receipts.contendNext();

    var attempt = save.execute(command(ANA, ID), KEY);

    assertThrows(ReceiptContended.class, () -> await(attempt));
    assertEquals(List.of(), recentsOf(ANA));
  }

  private static SaveRecentWorkspace.Command command(PersonId person,
      WorkspaceId workspace) {
    return new SaveRecentWorkspace.Command(actor(person), workspace);
  }

  private static SaveRecentWorkspace.Command command(Actor actor,
      WorkspaceId workspace) {
    return new SaveRecentWorkspace.Command(actor, workspace);
  }

  private List<WorkspaceId> recentsOf(PersonId person) {
    return await(recents.of(person)).ids();
  }
}
