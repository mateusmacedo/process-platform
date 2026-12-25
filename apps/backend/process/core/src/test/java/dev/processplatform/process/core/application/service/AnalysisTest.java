package dev.processplatform.process.core.application.service;

import static dev.processplatform.process.core.application.service.Scenario.WS;
import static dev.processplatform.process.core.application.service.Scenario.await;
import static dev.processplatform.process.core.application.service.Scenario.failureOf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.IdempotencyKey;
import dev.processplatform.process.core.domain.model.ProcessSummary;
import dev.processplatform.process.core.domain.model.RevisionChange;
import dev.processplatform.process.core.domain.model.StoredVersion;
import dev.processplatform.process.core.domain.model.VersionSummary;
import dev.processplatform.process.graph.domain.model.CalledProcess;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.NodeType;

class AnalysisTest {

  private static final CalledProcess CALLED = new CalledProcess("p-called",
      "Pagamento", 1);

  private final Scenario scenario = new Scenario();

  private ValidateProcess validate() {
    return scenario.validateProcess();
  }

  private CompareRevisions compare() {
    return new CompareRevisions(scenario.grants, scenario.definitions,
        scenario.drafts, scenario.versions);
  }

  private static Graph withSubprocess() {
    Node call = Node.of("sp", NodeKind.SUBPROCESS, "Pagamento")
        .with(NodeField.CALLED, CALLED)
        .with(NodeField.PROCESS, Graphs.valid());
    return Graph.of(
        List.of(Node.of("s", NodeKind.START, "Início"), call,
            Node.of("e", NodeKind.END, "Fim").with(NodeField.OUTCOME,
                "completed")),
        List.of(
            new dev.processplatform.process.graph.domain.model.Edge("s-sp", "s",
                "out", "sp", "in", null),
            new dev.processplatform.process.graph.domain.model.Edge("sp-e",
                "sp",
                "out", "e", "in", null)));
  }

  @Test
  void validatesTheDocumentInEditing() {
    ProcessSummary created = scenario.create("Admissão");

    ValidateProcess.Result clean = await(validate().execute(
        new ValidateProcess.Command(WS, created.id(),
            Scenario.document(Graphs.valid()))));
    ValidateProcess.Result broken = await(validate().execute(
        new ValidateProcess.Command(WS, created.id(),
            Scenario.document(Graphs.invalid()))));

    assertTrue(clean.issues().isEmpty());
    assertTrue(clean.levels().isEmpty());
    assertFalse(broken.issues().isEmpty());
  }

  @Test
  void refusesToValidateForAMissingProcess() {
    assertEquals(ProcessError.Code.NOT_FOUND,
        failureOf(validate().execute(new ValidateProcess.Command(WS,
            new dev.processplatform.process.core.domain.model.ProcessId("p-9"),
            Scenario.document(Graphs.valid())))));
  }

  @Test
  void validatesTheInnerCanvasOfEachSubprocessAndTheCalledVersion() {
    ProcessSummary created = scenario.create("Admissão");
    ValidateProcess.Command command = new ValidateProcess.Command(WS,
        created.id(), Scenario.document(withSubprocess()));

    ValidateProcess.Result missing = await(validate().execute(command));
    ProcessSummary called = scenario.create("Pagamento");
    scenario.versions.put(WS,
        new dev.processplatform.process.core.domain.model.ProcessId("p-called"),
        versionOf(called));
    ValidateProcess.Result present = await(validate().execute(command));

    assertEquals(List.of("sp"), missing.levels().get(0).path());
    assertEquals(1, missing.levels().size());
    assertNotEquals(missing.issues(), present.issues());
  }

  private StoredVersion versionOf(ProcessSummary called) {
    await(scenario.publishVersion()
        .execute(new PublishVersion.Command(WS, called.id(),
            called.draftRevision().id(), new IdempotencyKey("k-called"),
            "hash-called")));
    return await(scenario.versions.find(WS, called.id(), 1));
  }

  @Test
  void comparesAVersionWithTheDraft() {
    ProcessSummary created = scenario.create("Admissão");
    await(scenario.publishVersion().execute(new PublishVersion.Command(WS,
        created.id(), created.draftRevision().id(), new IdempotencyKey("k-1"),
        "hash-1")));
    await(scenario.saveDraft().execute(new SaveDraft.Command(WS, created.id(),
        created.draftRevision().id(),
        Scenario.document(Graphs.renamed("Triagem")))));

    CompareRevisions.Result result = await(compare().execute(
        new CompareRevisions.Command(WS, created.id(), "1", "draft")));

    assertEquals("1", result.from());
    assertEquals("draft", result.to());
    assertEquals(1, result.diff().nodes().size());
    assertEquals(RevisionChange.CHANGED,
        result.diff().nodes().get(0).change());
  }

  @Test
  void refusesToCompareWithSidesThatAreNeitherTheDraftNorAVersion() {
    ProcessSummary created = scenario.create("Admissão");

    for (String side : new String[]{"abc", "0", "-2", null}) {
      assertEquals(ProcessError.Code.INVALID_INPUT, failureOf(compare()
          .execute(new CompareRevisions.Command(WS, created.id(), side,
              "draft"))));
    }
    assertEquals(ProcessError.Code.NOT_FOUND, failureOf(compare()
        .execute(new CompareRevisions.Command(WS, created.id(), "4",
            "draft"))));
  }

  @Test
  void listsTheCatalogOfNodeTypes() {
    List<NodeType> types = await(
        new ListNodeTypes(scenario.grants)
            .execute(new ListNodeTypes.Command(WS)));

    assertEquals(22, types.size());
  }

  @Test
  void keepsTheVersionSummaryOfTheStoredVersion() {
    ProcessSummary created = scenario.create("Admissão");
    VersionSummary published = await(scenario.publishVersion().execute(
        new PublishVersion.Command(WS, created.id(),
            created.draftRevision().id(), new IdempotencyKey("k-1"),
            "hash-1")));

    assertEquals(published,
        await(scenario.versions.find(WS, created.id(), 1)).summary());
  }
}
