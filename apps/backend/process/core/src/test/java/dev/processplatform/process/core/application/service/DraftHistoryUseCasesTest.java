package dev.processplatform.process.core.application.service;

import static dev.processplatform.process.core.application.service.Scenario.CLOCK;
import static dev.processplatform.process.core.application.service.Scenario.NOW;
import static dev.processplatform.process.core.application.service.Scenario.WS;
import static dev.processplatform.process.core.application.service.Scenario.await;
import static dev.processplatform.process.core.application.service.Scenario.document;
import static dev.processplatform.process.core.application.service.Scenario.failureOf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.CommandContext;
import dev.processplatform.process.core.domain.model.DraftRevision;
import dev.processplatform.process.core.domain.model.DraftRevisionId;
import dev.processplatform.process.core.domain.model.Page;
import dev.processplatform.process.core.domain.model.ProcessDefinition;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.ProcessSummary;
import dev.processplatform.process.core.domain.model.RevisionChange;
import dev.processplatform.process.core.domain.model.StoredDraft;
import io.smallrye.mutiny.Uni;

class DraftHistoryUseCasesTest {

  private final Scenario scenario = new Scenario();
  private final FailingDefinitions definitions = new FailingDefinitions(
      scenario.receipts);
  private final AtomicInteger replays = new AtomicInteger();

  @Test
  void readsAPastRevisionWithTheDocumentItSaved() {
    ProcessSummary created = created();
    save(created);

    StoredDraft past = await(read().execute(
        new ReadRevision.Command(WS, created.id(), 1)));

    assertEquals(created.draftRevision(), past.revision());
    assertEquals(Graphs.valid(), past.document().graph());
  }

  @Test
  void doesNotFindARevisionOrAProcessThatDoesNotExist() {
    ProcessSummary created = created();
    ProcessId missing = new ProcessId("p-9");
    List<Uni<?>> lookups = List.of(
        read().execute(new ReadRevision.Command(WS, created.id(), 9)),
        read().execute(new ReadRevision.Command(WS, missing, 1)),
        page().execute(new PageRevisions.Command(WS, missing, 10, null)),
        restore().execute(command(created, 9,
            created.draftRevision().id(), key("k-1", "h"))));

    lookups.forEach(lookup -> assertEquals(ProcessError.Code.NOT_FOUND,
        failureOf(lookup)));
    assertEquals(1, scenario.drafts.size());
  }

  @Test
  void pagesTheHistoryNewestFirstFromTheCursor() {
    ProcessSummary created = created();
    StoredDraft second = save(created);

    Page<DraftRevision> newest = await(page()
        .execute(new PageRevisions.Command(WS, created.id(), 1, null)));
    Page<DraftRevision> oldest = await(page().execute(
        new PageRevisions.Command(WS, created.id(), 1, newest.nextCursor())));

    assertEquals(List.of(second.revision()), newest.items());
    assertEquals(List.of(created.draftRevision()), oldest.items());
    assertEquals(null, oldest.nextCursor());
  }

  @Test
  void restoresARevisionAsANewOneThatNamesItsSource() {
    ProcessSummary created = created();
    StoredDraft second = save(created);

    StoredDraft restored = await(restore().execute(command(created, 1,
        second.revision().id(), key("k-1", "h"))));

    assertEquals(3, restored.revision().number());
    assertEquals(Long.valueOf(1), restored.revision().restoredFrom());
    assertEquals(FakeGrants.ANA, restored.revision().author());
    assertEquals(NOW, restored.revision().savedAt());
    assertEquals(Graphs.valid(), restored.document().graph());
    assertEquals(restored.revision(),
        definitions.get(WS, created.id()).draftRevision());
    assertEquals(restored.document(), scenario.drafts.get(WS, created.id(),
        restored.revision().id()));
  }

  @Test
  void refusesToRestoreOverADraftThatIsNoLongerTheCurrentOne() {
    ProcessSummary created = created();
    StoredDraft second = save(created);
    Uni<StoredDraft> stale = restore().execute(command(created, 1,
        created.draftRevision().id(), key("k-1", "h")));

    assertEquals(ProcessError.Code.PRECONDITION_FAILED, failureOf(stale));
    assertEquals(second.revision(),
        definitions.get(WS, created.id()).draftRevision());
    assertEquals(2, scenario.drafts.size());
  }

  @Test
  void answersTheRepeatedRestoreWithoutSavingAnotherRevision() {
    ProcessSummary created = created();
    StoredDraft second = save(created);
    RestoreRevision.Command command = command(created, 1,
        second.revision().id(), key("k-1", "h"));
    StoredDraft restored = await(restore().execute(command));

    StoredDraft again = await(restore().execute(command));

    assertEquals(restored, again);
    assertEquals(3, scenario.drafts.size());
    assertEquals(1, replays.get());
  }

  @Test
  void refusesTheRestoreKeyUsedByAnotherRequest() {
    ProcessSummary created = created();
    StoredDraft second = save(created);
    StoredDraft restored = await(restore().execute(command(created, 1,
        second.revision().id(), key("k-1", "h"))));
    Uni<StoredDraft> reused = restore().execute(command(created, 2,
        restored.revision().id(), key("k-1", "other")));

    assertEquals(ProcessError.Code.IDEMPOTENCY_KEY_REUSED, failureOf(reused));
    assertEquals(3, scenario.drafts.size());
  }

  @Test
  void dropsTheCopiedDocumentWhenTheRestoreLosesTheDispute() {
    ProcessSummary created = created();
    definitions.failure = ProcessError.preconditionFailed("rascunho mudou");
    Uni<StoredDraft> lost = restore().execute(command(created, 1,
        created.draftRevision().id(), key("k-1", "h")));

    assertEquals(ProcessError.Code.PRECONDITION_FAILED, failureOf(lost));
    assertEquals(1, scenario.drafts.size());
  }

  @Test
  void keepsTheCopiedDocumentWhenTheOutcomeOfTheRestoreIsUnknown() {
    ProcessSummary created = created();
    IllegalStateException unknown = new IllegalStateException("timeout");
    definitions.failure = unknown;
    Uni<StoredDraft> pending = restore().execute(command(created, 1,
        created.draftRevision().id(), key("k-1", "h")));

    assertSame(unknown,
        assertThrows(IllegalStateException.class, () -> await(pending)));
    assertEquals(2, scenario.drafts.size());
  }

  @Test
  void comparesAPastRevisionWithTheDraft() {
    ProcessSummary created = created();
    save(created);

    CompareRevisions.Result result = await(compare().execute(
        new CompareRevisions.Command(WS, created.id(), "r1", "draft")));

    assertEquals(1, result.diff().nodes().size());
    assertEquals(RevisionChange.CHANGED,
        result.diff().nodes().get(0).change());
  }

  @Test
  void refusesToCompareWithARevisionThatDoesNotExist() {
    ProcessSummary created = created();
    Uni<CompareRevisions.Result> unknown = compare().execute(
        new CompareRevisions.Command(WS, created.id(), "r9", "draft"));
    Uni<CompareRevisions.Result> malformed = compare().execute(
        new CompareRevisions.Command(WS, created.id(), "rx", "draft"));

    assertEquals(ProcessError.Code.NOT_FOUND, failureOf(unknown));
    assertEquals(ProcessError.Code.INVALID_INPUT, failureOf(malformed));
  }

  private ProcessSummary created() {
    return await(new CreateProcess(scenario.grants, definitions,
        scenario.drafts, CLOCK, scenario::nextProcessId,
        scenario::nextRevisionId, scenario.receipts)
        .execute(new CreateProcess.Command(WS, "Admissão", null,
            document(Graphs.valid()), Scenario.key())));
  }

  private StoredDraft save(ProcessSummary created) {
    return await(new SaveDraft(scenario.grants, definitions, scenario.drafts,
        CLOCK, scenario::nextRevisionId, scenario.receipts)
        .execute(new SaveDraft.Command(WS, created.id(),
            created.draftRevision().id(),
            document(Graphs.renamed("Triagem")), Scenario.key())));
  }

  private CommandKey key(String key, String hash) {
    return new CommandKey(new IdempotencyKey(key), hash, hash + "-path",
        replays::incrementAndGet);
  }

  private static RestoreRevision.Command command(ProcessSummary process,
      long number, DraftRevisionId expected, CommandKey key) {
    return new RestoreRevision.Command(WS, process.id(), number, expected,
        key);
  }

  private RestoreRevision restore() {
    return new RestoreRevision(scenario.grants, definitions, scenario.drafts,
        CLOCK, scenario::nextRevisionId, scenario.receipts);
  }

  private ReadRevision read() {
    return new ReadRevision(scenario.grants, definitions, scenario.drafts);
  }

  private PageRevisions page() {
    return new PageRevisions(scenario.grants, definitions);
  }

  private CompareRevisions compare() {
    return new CompareRevisions(scenario.grants, definitions, scenario.drafts,
        scenario.versions);
  }

  private static final class FailingDefinitions extends InMemoryDefinitions {

    private RuntimeException failure;

    private FailingDefinitions(InMemoryReceipts receipts) {
      super(receipts);
    }

    @Override
    public Uni<ProcessSummary> saveDraft(ProcessSummary read,
        ProcessDefinition.DraftSaved saved, CommandContext context) {
      return failure == null
          ? super.saveDraft(read, saved, context)
          : Uni.createFrom().failure(failure);
    }
  }
}
