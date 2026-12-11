package dev.playground.process.core.application.service;

import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.playground.process.core.ProcessError;
import dev.playground.process.core.domain.model.CommandContext;
import dev.playground.process.core.domain.model.DraftRevisionId;
import dev.playground.process.core.domain.model.GraphValidator;
import dev.playground.process.core.domain.model.IdempotencyKey;
import dev.playground.process.core.domain.model.ProcessDocument;
import dev.playground.process.core.domain.model.ProcessId;
import dev.playground.process.core.domain.model.ProcessSummary;
import dev.playground.process.core.domain.model.WorkspaceId;
import dev.playground.process.graph.domain.model.Graph;
import io.smallrye.mutiny.Uni;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicInteger;

/** Os fakes ligados nos casos de uso, para os testes de cada capacidade. */
final class Scenario {

  static final WorkspaceId WS = new WorkspaceId("w-1");
  static final WorkspaceId OTHER = new WorkspaceId("w-2");
  static final Instant NOW = Instant.parse("2026-12-08T12:00:00Z");
  static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

  final FakeGrants grants = new FakeGrants().allowAll(WS);
  final InMemoryReceipts receipts = new InMemoryReceipts();
  final InMemoryDefinitions definitions = new InMemoryDefinitions(receipts);
  final InMemoryDraftDocuments drafts = new InMemoryDraftDocuments();
  final InMemoryVersions versions = new InMemoryVersions(definitions, drafts,
      receipts);
  final GraphValidator validator = new GraphValidator(new NoExpressions());
  private final AtomicInteger processes = new AtomicInteger();
  private final AtomicInteger revisions = new AtomicInteger();

  ProcessId nextProcessId() {
    return new ProcessId("p-" + processes.incrementAndGet());
  }

  DraftRevisionId nextRevisionId() {
    return new DraftRevisionId("r-" + revisions.incrementAndGet());
  }

  CreateProcess createProcess() {
    return new CreateProcess(grants, definitions, drafts, CLOCK,
        this::nextProcessId, this::nextRevisionId);
  }

  SaveDraft saveDraft() {
    return new SaveDraft(grants, definitions, drafts, CLOCK,
        this::nextRevisionId);
  }

  PublishVersion publishVersion() {
    return new PublishVersion(grants, definitions, drafts, versions, receipts,
        validator, CLOCK);
  }

  static ProcessDocument document(Graph graph) {
    return new ProcessDocument(graph, "{\"graph\":" + graph.nodes().size()
        + "," + "\"title\":\"" + graph.hashCode() + "\"}");
  }

  ProcessSummary create(String name, Graph graph) {
    return await(createProcess().execute(new CreateProcess.Command(WS, name,
        null, document(graph))));
  }

  ProcessSummary create(String name) {
    return create(name, Graphs.valid());
  }

  static CommandContext context(String key, String hash) {
    return new CommandContext(FakeGrants.ANA, new IdempotencyKey(key), hash);
  }

  static <T> T await(Uni<T> pending) {
    return pending.await().indefinitely();
  }

  static ProcessError.Code failureOf(Uni<?> pending) {
    return assertThrows(ProcessError.class, () -> await(pending)).code();
  }
}
