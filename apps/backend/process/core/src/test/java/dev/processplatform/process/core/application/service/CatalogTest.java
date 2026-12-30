package dev.processplatform.process.core.application.service;

import static dev.processplatform.process.core.application.service.Scenario.OTHER;
import static dev.processplatform.process.core.application.service.Scenario.WS;
import static dev.processplatform.process.core.application.service.Scenario.await;
import static dev.processplatform.process.core.application.service.Scenario.failureOf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.Page;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.ProcessSummary;
import dev.processplatform.process.core.domain.model.Revision;

class CatalogTest {

  private final Scenario scenario = new Scenario();

  @Test
  void createsTheProcessWithItsFirstDraftRevision() {
    ProcessSummary created = scenario.create("Admissão");

    assertEquals("Admissão", created.definition().name());
    assertEquals(1, created.draftRevision().number());
    assertEquals(1, created.definition().revision().value());
    assertEquals(1, scenario.drafts.size());
    assertEquals(created, await(new ViewProcess(scenario.grants,
        scenario.definitions)
        .execute(new ViewProcess.Command(WS, created.id()))));
  }

  @Test
  void refusesANameAnotherProcessAlreadyHas() {
    scenario.create("Admissão");

    assertEquals(ProcessError.Code.NAME_TAKEN,
        failureOf(scenario.createProcess().execute(new CreateProcess.Command(
            WS, "admissão ", null, Scenario.document(Graphs.valid()),
            Scenario.key()))));
    assertEquals(1, scenario.drafts.size());
  }

  @Test
  void listsTheProcessesByNameInPagesFilteredByArchival() {
    ProcessSummary alpha = scenario.create("Alfa");
    scenario.create("Beta");
    scenario.create("Gama");
    scenario.create("Delta");
    ArchiveProcess archive = new ArchiveProcess(scenario.grants,
        scenario.definitions, Scenario.CLOCK, scenario.receipts);
    await(archive.execute(new ArchiveProcess.Command(WS, alpha.id(),
        alpha.definition().revision(), Scenario.key())));
    ListProcesses list = new ListProcesses(scenario.grants,
        scenario.definitions);

    Page<ProcessSummary> first = await(
        list.execute(new ListProcesses.Command(WS, false, null)));
    Page<ProcessSummary> second = await(list.execute(
        new ListProcesses.Command(WS, false, first.nextCursor())));
    Page<ProcessSummary> archived = await(
        list.execute(new ListProcesses.Command(WS, true, null)));

    assertEquals(2, first.items().size());
    assertEquals("Beta", first.items().get(0).definition().name());
    assertEquals("Gama", second.items().get(0).definition().name());
    assertEquals(1, second.items().size());
    assertNull(second.nextCursor());
    assertEquals("Alfa", archived.items().get(0).definition().name());
  }

  @Test
  void hidesAProcessOfAnotherWorkspace() {
    ProcessSummary created = scenario.create("Admissão");
    scenario.grants.allowAll(OTHER);

    assertEquals(ProcessError.Code.NOT_FOUND,
        failureOf(new ViewProcess(scenario.grants, scenario.definitions)
            .execute(new ViewProcess.Command(OTHER, created.id()))));
  }

  @Test
  void renamesAndDescribesOverTheReadRevision() {
    ProcessSummary created = scenario.create("Admissão");
    EditProcess edit = new EditProcess(scenario.grants, scenario.definitions,
        Scenario.CLOCK, scenario.receipts);

    ProcessSummary edited = await(edit.execute(new EditProcess.Command(WS,
        created.id(), "Contratação", "Fluxo novo",
        created.definition().revision(), Scenario.key())));

    assertEquals("Contratação", edited.definition().name());
    assertEquals("Fluxo novo", edited.definition().description());
    assertEquals(2, edited.definition().revision().value());
  }

  @Test
  void leavesTheProcessAloneWhenNothingChanges() {
    ProcessSummary created = scenario.create("Admissão");
    EditProcess edit = new EditProcess(scenario.grants, scenario.definitions,
        Scenario.CLOCK, scenario.receipts);

    ProcessSummary edited = await(edit.execute(new EditProcess.Command(WS,
        created.id(), "Admissão", null, created.definition().revision(),
        Scenario.key())));

    assertEquals(created, edited);
  }

  @Test
  void refusesAnEditOverAStaleRevision() {
    ProcessSummary created = scenario.create("Admissão");
    EditProcess edit = new EditProcess(scenario.grants, scenario.definitions,
        Scenario.CLOCK, scenario.receipts);

    assertEquals(ProcessError.Code.PRECONDITION_FAILED,
        failureOf(edit.execute(new EditProcess.Command(WS, created.id(),
            "Outro", null, new Revision(7), Scenario.key()))));
  }

  @Test
  void archivesAndRestoresTheProcess() {
    ProcessSummary created = scenario.create("Admissão");
    ArchiveProcess archive = new ArchiveProcess(scenario.grants,
        scenario.definitions, Scenario.CLOCK, scenario.receipts);
    RestoreProcess restore = new RestoreProcess(scenario.grants,
        scenario.definitions, Scenario.CLOCK, scenario.receipts);

    ProcessSummary archived = await(archive.execute(
        new ArchiveProcess.Command(WS, created.id(),
            created.definition().revision(), Scenario.key())));
    ProcessSummary again = await(archive.execute(new ArchiveProcess.Command(
        WS, created.id(), archived.definition().revision(), Scenario.key())));
    ProcessSummary restored = await(restore.execute(
        new RestoreProcess.Command(WS, created.id(),
            again.definition().revision(), Scenario.key())));
    ProcessSummary untouched = await(restore.execute(
        new RestoreProcess.Command(WS, created.id(),
            restored.definition().revision(), Scenario.key())));

    assertTrue(archived.definition().archived());
    assertEquals(archived, again);
    assertFalse(restored.definition().archived());
    assertEquals(restored, untouched);
  }

  @Test
  void duplicatesWithTheCopyNameAndTheDraftOfTheSource() {
    ProcessSummary created = scenario.create("Admissão");
    DuplicateProcess duplicate = duplicateProcess();

    ProcessSummary copy = await(duplicate.execute(new DuplicateProcess.Command(
        WS, created.id(), Scenario.key("k-1", "hash-1"))));
    ProcessSummary second = await(duplicate.execute(
        new DuplicateProcess.Command(WS, created.id(),
            Scenario.key("k-2", "hash-2"))));

    assertEquals("Admissão (cópia)", copy.definition().name());
    assertEquals("Admissão (cópia 2)", second.definition().name());
    assertEquals(1, copy.draftRevision().number());
    assertEquals(
        scenario.drafts.get(WS, created.id(), created.draftRevision().id())
            .graph(),
        scenario.drafts.get(WS, copy.id(), copy.draftRevision().id())
            .graph());
  }

  @Test
  void answersARepeatedDuplicationWithTheFirstCopy() {
    ProcessSummary created = scenario.create("Admissão");
    DuplicateProcess duplicate = duplicateProcess();
    DuplicateProcess.Command command = new DuplicateProcess.Command(WS,
        created.id(), Scenario.key("k-1", "hash-1"));

    ProcessSummary first = await(duplicate.execute(command));
    ProcessSummary repeated = await(duplicate.execute(command));

    assertEquals(first, repeated);
    assertEquals(2, await(new ListProcesses(scenario.grants,
        scenario.definitions)
        .execute(new ListProcesses.Command(WS, false, null))).items()
        .size());
  }

  @Test
  void refusesTheSameKeyForAnotherRequest() {
    ProcessSummary created = scenario.create("Admissão");
    DuplicateProcess duplicate = duplicateProcess();
    await(duplicate.execute(new DuplicateProcess.Command(WS, created.id(),
        Scenario.key("k-1", "hash-1"))));

    assertEquals(ProcessError.Code.IDEMPOTENCY_KEY_REUSED,
        failureOf(duplicate.execute(new DuplicateProcess.Command(WS,
            created.id(), Scenario.key("k-1", "hash-other")))));
  }

  @Test
  void refusesToDuplicateAMissingProcess() {
    assertEquals(ProcessError.Code.NOT_FOUND,
        failureOf(duplicateProcess().execute(new DuplicateProcess.Command(WS,
            new ProcessId("p-9"), Scenario.key("k-1", "hash-1")))));
  }

  private DuplicateProcess duplicateProcess() {
    return new DuplicateProcess(scenario.grants, scenario.definitions,
        scenario.drafts, scenario.receipts, Scenario.CLOCK,
        scenario::nextProcessId, scenario::nextRevisionId);
  }
}
