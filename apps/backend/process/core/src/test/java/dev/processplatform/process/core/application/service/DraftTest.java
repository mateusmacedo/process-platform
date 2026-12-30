package dev.processplatform.process.core.application.service;

import static dev.processplatform.process.core.application.service.Scenario.WS;
import static dev.processplatform.process.core.application.service.Scenario.await;
import static dev.processplatform.process.core.application.service.Scenario.failureOf;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.DraftRevision;
import dev.processplatform.process.core.domain.model.DraftRevisionId;
import dev.processplatform.process.core.domain.model.ProcessSummary;
import dev.processplatform.process.core.domain.model.StoredDraft;

class DraftTest {

  private final Scenario scenario = new Scenario();

  @Test
  void readsTheCurrentRevisionWithItsDocument() {
    ProcessSummary created = scenario.create("Admissão");

    StoredDraft draft = await(new ReadDraft(scenario.grants,
        scenario.definitions, scenario.drafts)
        .execute(new ReadDraft.Command(WS, created.id())));

    assertEquals(created.draftRevision(), draft.revision());
    assertEquals(Graphs.valid(), draft.document().graph());
  }

  @Test
  void savesTheNextRevisionOverTheReadOne() {
    ProcessSummary created = scenario.create("Admissão");

    StoredDraft saved = await(scenario.saveDraft()
        .execute(new SaveDraft.Command(WS, created.id(),
            created.draftRevision().id(),
            Scenario.document(Graphs.renamed("Triagem")), Scenario.key())));

    assertEquals(2, saved.revision().number());
    assertEquals(saved.revision(),
        scenario.definitions.get(WS, created.id()).draftRevision());
    assertEquals(2, scenario.drafts.size());
  }

  @Test
  void refusesARevisionThatIsNoLongerTheCurrentOne() {
    ProcessSummary created = scenario.create("Admissão");
    await(scenario.saveDraft().execute(new SaveDraft.Command(WS, created.id(),
        created.draftRevision().id(),
        Scenario.document(Graphs.renamed("Triagem")), Scenario.key())));

    assertEquals(ProcessError.Code.PRECONDITION_FAILED,
        failureOf(scenario.saveDraft().execute(new SaveDraft.Command(WS,
            created.id(), created.draftRevision().id(),
            Scenario.document(Graphs.renamed("Outra")), Scenario.key()))));
    assertEquals(2, scenario.drafts.size());
  }

  @Test
  void refusesToSaveOverAMissingProcess() {
    assertEquals(ProcessError.Code.NOT_FOUND,
        failureOf(scenario.saveDraft()
            .execute(new SaveDraft.Command(WS,
                new dev.processplatform.process.core.domain.model.ProcessId(
                    "p-9"),
                new DraftRevisionId("r-1"),
                Scenario.document(Graphs.valid()), Scenario.key()))));
  }

  @Test
  void listsTheRevisionsNewestFirst() {
    ProcessSummary created = scenario.create("Admissão");
    StoredDraft second = await(scenario.saveDraft()
        .execute(new SaveDraft.Command(WS, created.id(),
            created.draftRevision().id(),
            Scenario.document(Graphs.renamed("Triagem")), Scenario.key())));

    List<DraftRevision> revisions = await(new ListRevisions(scenario.grants,
        scenario.definitions)
        .execute(new ListRevisions.Command(WS, created.id())));

    assertEquals(List.of(second.revision(), created.draftRevision()),
        revisions);
  }
}
