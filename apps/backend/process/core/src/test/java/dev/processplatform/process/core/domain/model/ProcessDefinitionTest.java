package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.Semantics;

class ProcessDefinitionTest {

  private static final ProcessId ID = new ProcessId("process-1");
  private static final WorkspaceId WORKSPACE = new WorkspaceId("ws-1");
  private static final PersonId AUTHOR = new PersonId("person-1");
  private static final Instant AT = Instant.parse("2026-12-08T12:00:00Z");
  private static final Graph GRAPH = around(node("t", NodeKind.TASK));
  private static final ProcessNames NAMES = new ProcessNames(List.of(
      new ProcessNames.Taken(new ProcessId("process-2"), "Compras", false),
      new ProcessNames.Taken(new ProcessId("process-3"), "Férias", true)));

  @Test
  void createsAProcessWithoutDraftNorVersion() {
    ProcessDefinition created = ProcessDefinition.create(ID, WORKSPACE,
        " Pedido ", "  ", NAMES);

    assertEquals("Pedido", created.name());
    assertNull(created.description());
    assertFalse(created.archived());
    assertEquals(0, created.draftRevision());
    assertEquals(0, created.latestVersion());
    assertEquals(Revision.unsaved(), created.revision());
  }

  @Test
  void asksForAName() {
    ProcessError error = assertThrows(ProcessError.class,
        () -> ProcessDefinition.create(ID, WORKSPACE, " ", null, NAMES));

    assertEquals(ProcessError.Code.INVALID_INPUT, error.code());
    assertEquals("Informe o nome do processo.", error.getMessage());
  }

  @Test
  void refusesANameTakenWithoutCaringForCase() {
    ProcessError error = assertThrows(ProcessError.class,
        () -> ProcessDefinition.create(ID, WORKSPACE, "COMPRAS", null,
            NAMES));

    assertEquals(ProcessError.Code.NAME_TAKEN, error.code());
    assertEquals("Já existe um processo com este nome.", error.getMessage());
  }

  @Test
  void refusesTheNameOfAnArchivedProcess() {
    ProcessError error = assertThrows(ProcessError.class,
        () -> ProcessDefinition.create(ID, WORKSPACE, "férias", null, NAMES));

    assertEquals("Já existe um processo arquivado com este nome.",
        error.getMessage());
  }

  @Test
  void renamesKeepingItsOwnNameAvailable() {
    ProcessDefinition definition = create("Pedido");
    ProcessNames names = new ProcessNames(List.of(
        new ProcessNames.Taken(ID, "Pedido", false)));

    assertSame(definition, definition.rename(" Pedido ", names));
    assertEquals("Pedido de compra",
        definition.rename("Pedido de compra", names).name());
    assertThrows(ProcessError.class,
        () -> definition.rename("Compras", NAMES));
  }

  @Test
  void describesAndClearsTheDescription() {
    ProcessDefinition described = create("Pedido").describe(" Compras ");

    assertEquals("Compras", described.description());
    assertNull(described.describe("").description());
  }

  @Test
  void archivesAndRestoresOnlyWhenItChanges() {
    ProcessDefinition definition = create("Pedido");
    ProcessDefinition archived = definition.archive();

    assertTrue(archived.archived());
    assertSame(archived, archived.archive());
    assertFalse(archived.restore().archived());
    assertSame(definition, definition.restore());
  }

  @Test
  void duplicatesWithTheFirstFreeCopyName() {
    ProcessDefinition source = create("Compras").describe("Itens").archive();
    ProcessNames names = new ProcessNames(List.of(
        new ProcessNames.Taken(ID, "Compras", false),
        new ProcessNames.Taken(new ProcessId("p-2"), "Compras (cópia)", true),
        new ProcessNames.Taken(new ProcessId("p-3"), "compras (CÓPIA 2)",
            false)));

    ProcessDefinition copy = source.duplicate(new ProcessId("p-4"), names);

    assertEquals("Compras (cópia 3)", copy.name());
    assertEquals("Itens", copy.description());
    assertFalse(copy.archived());
    assertEquals(0, copy.latestVersion());
    assertEquals(new ProcessId("p-4"), copy.id());
  }

  @Test
  void refusesAChangeOverAStaleRevision() {
    ProcessDefinition definition = create("Pedido");

    definition.requireRevision(Revision.unsaved());
    Revision stale = new Revision(3);
    ProcessError error = assertThrows(ProcessError.class,
        () -> definition.requireRevision(stale));

    assertEquals(ProcessError.Code.PRECONDITION_FAILED, error.code());
  }

  @Test
  void savesTheDraftAsTheNextRevision() {
    ProcessDefinition definition = create("Pedido");

    ProcessDefinition.DraftSaved saved = definition.saveDraft(0,
        new DraftRevisionId("r1"), GRAPH, AUTHOR, AT);

    assertEquals(1, saved.definition().draftRevision());
    assertEquals(new DraftRevision(new DraftRevisionId("r1"), 1, AUTHOR, AT,
        GraphHash.of(GRAPH)), saved.revision());
  }

  @Test
  void refusesADraftSavedOverAnotherRevision() {
    ProcessDefinition definition = create("Pedido");

    DraftRevisionId draft = new DraftRevisionId("r1");
    ProcessError error = assertThrows(ProcessError.class,
        () -> definition.saveDraft(2, draft, GRAPH, AUTHOR, AT));

    assertEquals(ProcessError.Code.PRECONDITION_FAILED, error.code());
    assertEquals("O rascunho mudou desde a última leitura. Recarregue e "
        + "tente de novo.", error.getMessage());
  }

  @Test
  void publishesTheCurrentDraftAsTheNextVersion() {
    ProcessDefinition.DraftSaved saved = create("Pedido").saveDraft(0,
        new DraftRevisionId("r1"), GRAPH, AUTHOR, AT);

    ProcessDefinition.Published published = saved.definition().publish(
        saved.revision(), GRAPH, Optional.empty(), AUTHOR, AT);

    ProcessVersion version = published.version();
    assertEquals(1, published.definition().latestVersion());
    assertEquals(1, version.number());
    assertEquals(GRAPH, version.graph());
    assertEquals(GraphHash.of(GRAPH), version.hash());
    assertEquals(1, version.sourceRevision());
    assertTrue(version.isActive());
    assertEquals(Semantics.CURRENT, version.semantics());
  }

  @Test
  void refusesToPublishTheSameRevisionAgain() {
    ProcessDefinition.DraftSaved saved = create("Pedido").saveDraft(0,
        new DraftRevisionId("r1"), GRAPH, AUTHOR, AT);
    ProcessDefinition.Published first = saved.definition().publish(
        saved.revision(), GRAPH, Optional.empty(), AUTHOR, AT);

    ProcessDefinition published = first.definition();
    DraftRevision revision = saved.revision();
    Optional<ProcessVersion> active = Optional.of(first.version());
    ProcessError error = assertThrows(ProcessError.class,
        () -> published.publish(revision, GRAPH, active, AUTHOR, AT));

    assertEquals(ProcessError.Code.REVISION_ALREADY_PUBLISHED, error.code());
    assertEquals("Não há alterações desde a versão 1.", error.getMessage());
  }

  @Test
  void publishesANewRevisionAfterTheLastVersion() {
    ProcessDefinition.DraftSaved first = create("Pedido").saveDraft(0,
        new DraftRevisionId("r1"), GRAPH, AUTHOR, AT);
    ProcessDefinition.Published v1 = first.definition().publish(
        first.revision(), GRAPH, Optional.empty(), AUTHOR, AT);
    ProcessDefinition.DraftSaved second = v1.definition().saveDraft(1,
        new DraftRevisionId("r2"), GRAPH, AUTHOR, AT);

    ProcessDefinition.Published v2 = second.definition().publish(
        second.revision(), GRAPH, Optional.of(v1.version()), AUTHOR, AT);

    assertEquals(2, v2.version().number());
    assertEquals(2, v2.version().sourceRevision());
  }

  @Test
  void refusesToPublishARevisionThatIsNotTheCurrentOne() {
    ProcessDefinition.DraftSaved first = create("Pedido").saveDraft(0,
        new DraftRevisionId("r1"), GRAPH, AUTHOR, AT);
    ProcessDefinition.DraftSaved second = first.definition().saveDraft(1,
        new DraftRevisionId("r2"), GRAPH, AUTHOR, AT);

    ProcessDefinition current = second.definition();
    DraftRevision stale = first.revision();
    ProcessError error = assertThrows(ProcessError.class,
        () -> current.publish(stale, GRAPH, Optional.empty(), AUTHOR, AT));

    assertEquals(ProcessError.Code.PRECONDITION_FAILED, error.code());
  }

  @Test
  void refusesAGraphOrALatestVersionThatDoNotMatch() {
    ProcessDefinition.DraftSaved saved = create("Pedido").saveDraft(0,
        new DraftRevisionId("r1"), GRAPH, AUTHOR, AT);
    ProcessVersion stray = new ProcessVersion(4, GRAPH, GraphHash.of(GRAPH),
        1, AUTHOR, AT, VersionState.ACTIVE, Semantics.CURRENT);
    ProcessDefinition definition = saved.definition();
    DraftRevision revision = saved.revision();
    Graph otherGraph = Graph.empty();
    Optional<ProcessVersion> noLatest = Optional.empty();
    Optional<ProcessVersion> strayLatest = Optional.of(stray);

    assertThrows(IllegalArgumentException.class,
        () -> definition.publish(revision, otherGraph, noLatest, AUTHOR, AT));
    assertThrows(IllegalArgumentException.class,
        () -> definition.publish(revision, GRAPH, strayLatest, AUTHOR, AT));
  }

  @Test
  void deactivatesAVersionKeepingItReadable() {
    ProcessVersion version = new ProcessVersion(1, GRAPH, GraphHash.of(GRAPH),
        1, AUTHOR, AT, VersionState.ACTIVE, Semantics.FIRST);

    ProcessVersion deactivated = version.deactivate();

    assertFalse(deactivated.isActive());
    assertEquals(VersionState.DEACTIVATED, deactivated.state());
    assertEquals(GRAPH, deactivated.graph());
    assertEquals(Semantics.FIRST, deactivated.semantics());
  }

  @Test
  void refusesNumbersOutOfTheSequence() {
    GraphHash hash = GraphHash.of(GRAPH);
    DraftRevisionId revisionId = new DraftRevisionId("r");
    Revision unsaved = Revision.unsaved();

    assertThrows(IllegalArgumentException.class, () -> new ProcessVersion(0,
        GRAPH, hash, 1, AUTHOR, AT, VersionState.ACTIVE, Semantics.CURRENT));
    assertThrows(IllegalArgumentException.class, () -> new ProcessVersion(1,
        GRAPH, hash, 0, AUTHOR, AT, VersionState.ACTIVE, Semantics.CURRENT));
    assertThrows(IllegalArgumentException.class,
        () -> new DraftRevision(revisionId, 0, AUTHOR, AT, hash));
    assertThrows(IllegalArgumentException.class, () -> new ProcessDefinition(
        ID, WORKSPACE, "P", null, false, -1, 0, unsaved));
    assertThrows(IllegalArgumentException.class, () -> new ProcessDefinition(
        ID, WORKSPACE, "P", null, false, 0, -1, unsaved));
  }

  @Test
  void countsTheStoredRevision() {
    assertEquals(new Revision(1), Revision.unsaved().next());
    assertThrows(IllegalArgumentException.class, () -> new Revision(-1));
  }

  @Test
  void asksANameOfTheRightTypeEvenWhenMissing() {
    ProcessNames names = ProcessNames.none();
    assertThrows(ProcessError.class, () -> names.requireAvailable(null, null));
  }

  private static ProcessDefinition create(String name) {
    return ProcessDefinition.create(ID, WORKSPACE, name, null,
        ProcessNames.none());
  }
}
