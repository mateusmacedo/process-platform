package dev.processplatform.access.core.application.service;

import static dev.processplatform.access.core.application.service.KeyedLegalWorkspace.KEY;
import static dev.processplatform.access.core.application.service.KeyedLegalWorkspace.answered;
import static dev.processplatform.access.core.application.service.KeyedLegalWorkspace.replayed;
import static dev.processplatform.access.core.application.service.LegalWorkspace.BIA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ID;
import static dev.processplatform.access.core.application.service.LegalWorkspace.READER;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ROOT;
import static dev.processplatform.access.core.application.service.LegalWorkspace.actor;
import static dev.processplatform.access.core.application.service.LegalWorkspace.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.Set;

import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.Permission;
import dev.processplatform.access.core.domain.model.RoleId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.ReceiptContended;
import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.idempotency.IdempotencyRefusal;
import org.junit.jupiter.api.Test;

class WorkspaceCommandReplayTest {

  private final KeyedLegalWorkspace legal = new KeyedLegalWorkspace();

  private final CreateWorkspace createWorkspace = new CreateWorkspace(
      legal.workspaces, legal.ids(WorkspaceId::new), legal.ids(RoleId::new),
      legal.receipts);

  @Test
  void createsOneWorkspaceWhenTheRequestIsRepeatedAfterALostAnswer() {
    Replayable<WorkspaceAccess> first = answered(
        createWorkspace.execute(ROOT, "Compras", KEY));

    Replayable<WorkspaceAccess> second = replayed(
        createWorkspace.execute(ROOT, "Compras", KEY));

    assertEquals(first.value(), second.value());
    assertEquals(2, await(legal.workspaces.all()).size());
    assertEquals(1, legal.receipts.written().size());
  }

  @Test
  void createsOneWorkspaceWhenTwoAttemptsRunAtTheSameTime() {
    Replayable<WorkspaceAccess> winner = answered(
        createWorkspace.execute(ROOT, "Compras", KEY));
    legal.receipts.missNext();

    Replayable<WorkspaceAccess> loser = replayed(
        createWorkspace.execute(ROOT, "Compras", KEY));

    assertEquals(winner.value(), loser.value());
    assertEquals(2, await(legal.workspaces.all()).size());
  }

  @Test
  void leavesTheContendedFailureWhenTheOtherAttemptIsStillRunning() {
    legal.receipts.contendNext();

    var attempt = createWorkspace.execute(ROOT, "Compras", KEY);

    assertThrows(ReceiptContended.class, () -> await(attempt));
    assertEquals(1, await(legal.workspaces.all()).size());
  }

  @Test
  void refusesTheSameKeyWithAnotherBody() {
    answered(createWorkspace.execute(ROOT, "Compras", KEY));
    CommandKey reused = new CommandKey(KEY.key(), "hash-2");

    var attempt = createWorkspace.execute(ROOT, "Vendas", reused);
    IdempotencyRefusal refusal = assertThrows(IdempotencyRefusal.class,
        () -> await(attempt));

    assertEquals(IdempotencyRefusal.Code.KEY_REUSED, refusal.code());
    assertEquals(2, await(legal.workspaces.all()).size());
  }

  @Test
  void doesNotAnswerOnePersonWithTheReceiptOfAnother() {
    answered(createWorkspace.execute(ROOT, "Compras", KEY));

    Replayable<WorkspaceAccess> other = answered(createWorkspace
        .execute(new Actor(BIA, true), "Vendas",
            new CommandKey(new IdempotencyKey("key-1"), "hash-2")));

    assertFalse(other.replayed());
  }

  @Test
  void treatsAnExpiredReceiptAsANewRequest() {
    answered(createWorkspace.execute(ROOT, "Compras", KEY));
    legal.receipts.now = legal.receipts.now.plus(Duration.ofHours(25));

    Replayable<WorkspaceAccess> later = answered(
        createWorkspace.execute(ROOT, "Compras", KEY));

    assertFalse(later.replayed());
    assertEquals(2, legal.receipts.written().size());
  }

  @Test
  void repeatsTheRenamedWorkspace() {
    RenameWorkspace rename = new RenameWorkspace(legal.resolveGrants,
        legal.workspaces, legal.receipts);
    var command = new RenameWorkspace.Command(ROOT, ID, "Contratos",
        legal.workspaceRevision(ID));
    Replayable<WorkspaceAccess> first = answered(rename.execute(command, KEY));

    Replayable<WorkspaceAccess> second = replayed(rename.execute(command, KEY));

    assertEquals(first.value(), second.value());
  }

  @Test
  void repeatsTheDeletionInsteadOfNotFound() {
    var command = new DeleteWorkspace.Command(ROOT, ID, "request-1",
        legal.workspaceRevision(ID));
    answered(deleteWorkspace().execute(command, KEY));

    replayed(deleteWorkspace().execute(command, KEY));

    assertEquals(1, legal.workspaces.deletions().size());
  }

  @Test
  void theLoserThatNoLongerFindsTheWorkspaceRepeatsTheDeletion() {
    var command = new DeleteWorkspace.Command(ROOT, ID, "request-1",
        legal.workspaceRevision(ID));
    answered(deleteWorkspace().execute(command, KEY));
    legal.receipts.missNext();

    var repeated = answered(deleteWorkspace().execute(command, KEY));
    assertTrue(repeated.replayed(), "the answer comes from the receipt");
  }

  @Test
  void repeatsTheCreatedRole() {
    var command = new CreateRole.Command(actor(BIA), ID, "Auditor",
        Set.of(Permission.BOARDS_READ));
    Replayable<?> first = answered(createRole().execute(command, KEY));

    Replayable<?> second = replayed(createRole().execute(command, KEY));

    assertEquals(first.value(), second.value());
    assertEquals(4, await(legal.roles.in(ID)).size());
  }

  @Test
  void repeatsTheUpdatedRole() {
    var command = new UpdateRole.Command(actor(BIA), ID, READER, "Visitante",
        Set.of(Permission.BOARDS_READ), legal.roleRevision(READER));
    Replayable<?> first = answered(updateRole().execute(command, KEY));

    Replayable<?> second = replayed(updateRole().execute(command, KEY));

    assertEquals(first.value(), second.value());
  }

  @Test
  void theLoserWithAStaleVersionRepeatsTheWinnerAnswer() {
    var command = new UpdateRole.Command(actor(BIA), ID, READER, "Visitante",
        Set.of(Permission.BOARDS_READ), legal.roleRevision(READER));
    Replayable<?> winner = answered(updateRole().execute(command, KEY));
    legal.receipts.missNext();
    legal.roles.staleOnNextWrite = true;

    Replayable<?> loser = replayed(updateRole().execute(command, KEY));

    assertEquals(winner.value(), loser.value());
  }

  @Test
  void repeatsTheRoleDeletionInsteadOfNotFound() {
    DeleteRole deleteRole = new DeleteRole(legal.resolveGrants, legal.roles,
        legal.memberships, legal.receipts);
    var command = new DeleteRole.Command(actor(BIA), ID, READER,
        legal.roleRevision(READER));
    answered(deleteRole.execute(command, KEY));

    var repeated = answered(deleteRole.execute(command, KEY));
    assertTrue(repeated.replayed(), "the answer comes from the receipt");
  }

  @Test
  void aStillRunningDeletionKeepsTheFailure() {
    legal.receipts.contendNext();

    Throwable failure = assertThrows(Throwable.class,
        () -> await(deleteWorkspace()
            .execute(new DeleteWorkspace.Command(ROOT, ID, "request-1",
                legal.workspaceRevision(ID)), KEY)));

    assertInstanceOf(ReceiptContended.class, failure);
    assertEquals(0, legal.workspaces.deletions().size());
  }

  private DeleteWorkspace deleteWorkspace() {
    return new DeleteWorkspace(legal.resolveGrants, legal.workspaces,
        legal.clock, legal.receipts);
  }

  private CreateRole createRole() {
    return new CreateRole(legal.resolveGrants, legal.roles,
        legal.ids(RoleId::new), legal.receipts);
  }

  private UpdateRole updateRole() {
    return new UpdateRole(legal.resolveGrants, legal.roles, legal.receipts);
  }
}
