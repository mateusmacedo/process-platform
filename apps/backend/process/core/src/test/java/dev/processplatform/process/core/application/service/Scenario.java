package dev.processplatform.process.core.application.service;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.UUID;

import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.CommandContext;
import dev.processplatform.process.core.domain.model.ConnectionId;
import dev.processplatform.process.core.domain.model.DraftRevisionId;
import dev.processplatform.process.core.domain.model.GraphValidator;
import dev.processplatform.process.core.domain.model.ProcessDocument;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.ProcessSummary;
import dev.processplatform.process.core.domain.model.VersionConnections;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.TestActivities;
import io.smallrye.mutiny.Uni;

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
  final InMemoryConnections connections = new InMemoryConnections();
  final InMemoryConnectionSecrets secrets = new InMemoryConnectionSecrets();
  final InMemoryPartners partners = new InMemoryPartners();
  final InMemoryVersions versions = new InMemoryVersions(definitions, drafts,
      receipts, connections, partners);
  final GraphValidator validator = new GraphValidator(new NoExpressions(),
      TestActivities.catalog());
  private final AtomicInteger processes = new AtomicInteger();

  Scenario() {
    connections.recordIn(receipts);
    partners.recordIn(receipts);
  }
  private final AtomicInteger revisions = new AtomicInteger();

  ProcessId nextProcessId() {
    return new ProcessId("p-" + processes.incrementAndGet());
  }

  DraftRevisionId nextRevisionId() {
    return new DraftRevisionId("r-" + revisions.incrementAndGet());
  }

  CreateProcess createProcess() {
    return new CreateProcess(grants, definitions, drafts, CLOCK,
        this::nextProcessId, this::nextRevisionId, receipts);
  }

  SaveDraft saveDraft() {
    return new SaveDraft(grants, definitions, drafts, CLOCK,
        this::nextRevisionId, receipts);
  }

  /** A conferência do grafo com as conexões que os blocos usam. */
  GraphCheck check() {
    return check(graph -> VersionConnections.of(graph,
        TestActivities.catalog()));
  }

  GraphCheck check(Function<Graph, Set<ConnectionId>> connectionsOf) {
    return new GraphCheck(validator, connections, connectionsOf, partners);
  }

  PublishVersion publishVersion() {
    return publishVersion(check());
  }

  /** A publicação com as conexões da versão fornecidas. */
  PublishVersion publishVersion(
      Function<Graph, Set<ConnectionId>> connectionsOf) {
    return publishVersion(check(connectionsOf));
  }

  PublishVersion publishVersion(GraphCheck check) {
    return new PublishVersion(grants, definitions, drafts, versions, receipts,
        check, CLOCK);
  }

  ValidateProcess validateProcess() {
    return new ValidateProcess(grants, definitions, versions, check());
  }

  static ProcessDocument document(Graph graph) {
    return new ProcessDocument(graph, "{\"graph\":" + graph.nodes().size()
        + "," + "\"title\":\"" + graph.hashCode() + "\"}");
  }

  ProcessSummary create(String name, Graph graph) {
    return await(createProcess().execute(new CreateProcess.Command(WS, name,
        null, document(graph), key())));
  }

  ProcessSummary create(String name) {
    return create(name, Graphs.valid());
  }

  static CommandContext context(String key, String hash) {
    return new CommandContext(FakeGrants.ANA, new IdempotencyKey(key), hash,
        hash + "-path");
  }

  static CommandKey key() {
    return key(UUID.randomUUID().toString(), "hash");
  }

  static CommandKey key(String key, String hash) {
    return new CommandKey(new IdempotencyKey(key), hash, hash + "-path", () -> {
    });
  }

  static <T> T await(Uni<T> pending) {
    return pending.await().indefinitely();
  }

  static ProcessError.Code failureOf(Uni<?> pending) {
    return assertFails(pending).code();
  }

  static ProcessError assertFails(Uni<?> pending) {
    return assertThrows(ProcessError.class, () -> await(pending));
  }
}
