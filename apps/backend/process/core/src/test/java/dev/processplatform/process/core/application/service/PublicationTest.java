package dev.processplatform.process.core.application.service;

import static dev.processplatform.process.core.application.service.Scenario.WS;
import static dev.processplatform.process.core.application.service.Scenario.await;
import static dev.processplatform.process.core.application.service.Scenario.failureOf;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.DraftRevisionId;
import dev.processplatform.process.core.domain.model.GraphHash;
import dev.processplatform.process.core.domain.model.IdempotencyKey;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.ProcessSummary;
import dev.processplatform.process.core.domain.model.StoredVersion;
import dev.processplatform.process.core.domain.model.ValidationIssue;
import dev.processplatform.process.core.domain.model.VersionSummary;
import dev.processplatform.process.graph.domain.model.Duration;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.Semantics;

class PublicationTest {

  private final Scenario scenario = new Scenario();

  private PublishVersion.Command publication(ProcessSummary summary,
      String key) {
    return new PublishVersion.Command(WS, summary.id(),
        summary.draftRevision().id(), new IdempotencyKey(key), "hash-" + key);
  }

  @Test
  void publishesTheCurrentRevisionAsTheFirstVersion() {
    ProcessSummary created = scenario.create("Admissão");

    VersionSummary version = await(
        scenario.publishVersion().execute(publication(created, "k-1")));

    assertEquals(1, version.number());
    assertEquals(created.draftRevision().id(), version.sourceRevision());
    assertEquals(GraphHash.of(Graphs.valid()), version.hash());
    assertTrue(version.isActive());
    assertEquals(Semantics.CURRENT, version.semantics());
    assertEquals(1,
        scenario.definitions.get(WS, created.id()).definition()
            .latestVersion());
  }

  @Test
  void publishesTheNextVersionAfterANewRevision() {
    ProcessSummary created = scenario.create("Admissão");
    await(scenario.publishVersion().execute(publication(created, "k-1")));
    var saved = await(scenario.saveDraft().execute(new SaveDraft.Command(WS,
        created.id(), created.draftRevision().id(),
        Scenario.document(Graphs.renamed("Triagem")))));
    ProcessSummary current = scenario.definitions.get(WS, created.id());

    VersionSummary second = await(scenario.publishVersion().execute(
        new PublishVersion.Command(WS, created.id(), saved.revision().id(),
            new IdempotencyKey("k-2"), "hash-2")));

    assertEquals(2, second.number());
    assertEquals(1, current.definition().latestVersion());
  }

  @Test
  void answersARepeatedPublicationWithTheFirstVersion() {
    ProcessSummary created = scenario.create("Admissão");
    PublishVersion.Command command = publication(created, "k-1");

    VersionSummary first = await(scenario.publishVersion().execute(command));
    VersionSummary repeated = await(
        scenario.publishVersion().execute(command));

    assertEquals(first, repeated);
    assertEquals(1, await(new ListVersions(scenario.grants,
        scenario.definitions, scenario.versions)
        .execute(new ListVersions.Command(WS, created.id()))).size());
  }

  @Test
  void refusesTheSameKeyForAnotherRequest() {
    ProcessSummary created = scenario.create("Admissão");
    await(scenario.publishVersion().execute(publication(created, "k-1")));

    assertEquals(ProcessError.Code.IDEMPOTENCY_KEY_REUSED,
        failureOf(scenario.publishVersion()
            .execute(new PublishVersion.Command(WS, created.id(),
                created.draftRevision().id(), new IdempotencyKey("k-1"),
                "other-hash"))));
  }

  @Test
  void refusesTheRevisionThatIsAlreadyPublished() {
    ProcessSummary created = scenario.create("Admissão");
    await(scenario.publishVersion().execute(publication(created, "k-1")));
    ProcessSummary current = scenario.definitions.get(WS, created.id());

    assertEquals(ProcessError.Code.REVISION_ALREADY_PUBLISHED,
        failureOf(scenario.publishVersion().execute(publication(current,
            "k-2"))));
  }

  @Test
  void refusesAStaleRevision() {
    ProcessSummary created = scenario.create("Admissão");
    await(scenario.saveDraft().execute(new SaveDraft.Command(WS, created.id(),
        created.draftRevision().id(),
        Scenario.document(Graphs.renamed("Triagem")))));

    assertEquals(ProcessError.Code.PRECONDITION_FAILED,
        failureOf(scenario.publishVersion()
            .execute(publication(created, "k-1"))));
  }

  @Test
  void refusesAGraphWithErrorsAndListsThem() {
    ProcessSummary created = scenario.create("Admissão", Graphs.invalid());

    ProcessError refused = assertThrows(ProcessError.class, () -> await(
        scenario.publishVersion().execute(publication(created, "k-1"))));

    assertEquals(ProcessError.Code.INVALID_GRAPH, refused.code());
    assertFalse(refused.issues().isEmpty());
    assertEquals(0, scenario.definitions.get(WS, created.id()).definition()
        .latestVersion());
  }

  @Test
  void refusesADueInWithoutTheExpiredPath() {
    Node human = node("h", NodeKind.HUMAN_TASK).with(NodeField.ROLE, "R")
        .with(NodeField.DUE_IN, new Duration(8, "hours"));
    ProcessSummary created = scenario.create("Admissão",
        graph(List.of(node("s", NodeKind.START), human, end("e")),
            List.of(link("s", "h"), link("h", "e"))));

    ProcessError refused = assertThrows(ProcessError.class, () -> await(
        scenario.publishVersion().execute(publication(created, "k-1"))));

    assertEquals(ProcessError.Code.INVALID_GRAPH, refused.code());
    assertEquals(List.of("port-unlinked:expired:h"),
        refused.issues().stream().map(ValidationIssue::key).toList());
  }

  @Test
  void refusesToPublishAMissingProcess() {
    assertEquals(ProcessError.Code.NOT_FOUND,
        failureOf(scenario.publishVersion()
            .execute(new PublishVersion.Command(WS, new ProcessId("p-9"),
                new DraftRevisionId("r-1"), new IdempotencyKey("k-1"),
                "hash"))));
  }

  @Test
  void listsReadsAndDeactivatesTheVersions() {
    ProcessSummary created = scenario.create("Admissão");
    await(scenario.publishVersion().execute(publication(created, "k-1")));
    ListVersions list = new ListVersions(scenario.grants,
        scenario.definitions, scenario.versions);
    ReadVersion read = new ReadVersion(scenario.grants, scenario.definitions,
        scenario.versions);
    DeactivateVersion deactivate = new DeactivateVersion(scenario.grants,
        scenario.definitions, scenario.versions);

    await(deactivate.execute(new DeactivateVersion.Command(WS, created.id(),
        1)));
    await(deactivate.execute(new DeactivateVersion.Command(WS, created.id(),
        1)));
    List<VersionSummary> versions = await(
        list.execute(new ListVersions.Command(WS, created.id())));
    ReadVersion.Result found = await(
        read.execute(new ReadVersion.Command(WS, created.id(), 1)));
    StoredVersion stored = found.version();

    assertFalse(versions.get(0).isActive());
    assertFalse(stored.version().isActive());
    assertNotNull(stored.document());
    assertEquals("Admissão", found.processName());
  }

  @Test
  void refusesAVersionThatDoesNotExist() {
    ProcessSummary created = scenario.create("Admissão");

    assertEquals(ProcessError.Code.NOT_FOUND,
        failureOf(new ReadVersion(scenario.grants, scenario.definitions,
            scenario.versions)
            .execute(new ReadVersion.Command(WS, created.id(), 3))));
    assertEquals(ProcessError.Code.NOT_FOUND,
        failureOf(new DeactivateVersion(scenario.grants, scenario.definitions,
            scenario.versions)
            .execute(new DeactivateVersion.Command(WS, created.id(), 3))));
  }
}
