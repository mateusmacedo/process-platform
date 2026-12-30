package dev.processplatform.process.core.application.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.CommandContext;
import dev.processplatform.process.core.domain.model.ConnectionId;
import dev.processplatform.process.core.domain.model.DraftRevisionId;
import dev.processplatform.process.core.domain.model.PartnerUse;
import dev.processplatform.process.core.domain.model.ProcessDefinition;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.ProcessSummary;
import dev.processplatform.process.core.domain.model.StoredVersion;
import dev.processplatform.process.core.domain.model.VersionSummary;
import dev.processplatform.process.core.domain.model.VersionUses;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Versions;
import io.smallrye.mutiny.Uni;

/**
 * As versões em memória, com as mesmas recusas do adaptador: a revisão já
 * publicada, a definição que mudou e a conexão ou o parceiro que não existe
 * mais; a publicação marca as conexões e os parceiros da versão como usados.
 */
public class InMemoryVersions implements Versions {

  private final Map<String, StoredVersion> versions = new HashMap<>();
  private final Set<String> publishedRevisions = new HashSet<>();
  private final InMemoryDefinitions definitions;
  private final InMemoryDraftDocuments documents;
  private final InMemoryReceipts receipts;
  private final InMemoryConnections connections;
  private final InMemoryPartners partners;
  private final List<Set<ConnectionId>> connectionsByPublication = new ArrayList<>();

  public InMemoryVersions(InMemoryDefinitions definitions,
      InMemoryDraftDocuments documents, InMemoryReceipts receipts,
      InMemoryConnections connections, InMemoryPartners partners) {
    this.definitions = definitions;
    this.documents = documents;
    this.receipts = receipts;
    this.connections = connections;
    this.partners = partners;
  }

  public void clear() {
    versions.clear();
    publishedRevisions.clear();
    connectionsByPublication.clear();
  }

  /** As conexões que cada publicação recebeu, na ordem das publicações. */
  public List<Set<ConnectionId>> publishedConnections() {
    return List.copyOf(connectionsByPublication);
  }

  public void put(WorkspaceId workspace, ProcessId id, StoredVersion version) {
    versions.put(key(workspace, id, version.version().number()), version);
  }

  @Override
  public Uni<StoredVersion> find(WorkspaceId workspace, ProcessId id,
      int number) {
    return Uni.createFrom()
        .item(() -> versions.get(key(workspace, id, number)));
  }

  @Override
  public Uni<List<VersionSummary>> list(WorkspaceId workspace, ProcessId id) {
    return Uni.createFrom().item(() -> {
      List<VersionSummary> all = new ArrayList<>();
      versions.forEach((key, stored) -> {
        if (key.startsWith(workspace.value() + "/" + id.value() + "/")) {
          all.add(stored.summary());
        }
      });
      all.sort(Comparator.comparingInt(VersionSummary::number).reversed());
      return all;
    });
  }

  @Override
  public Uni<VersionSummary> publish(ProcessSummary read,
      ProcessDefinition.Published published, DraftRevisionId source,
      VersionUses uses, CommandContext context) {
    return Uni.createFrom().item(() -> {
      WorkspaceId workspace = read.workspace();
      connections.requireAll(workspace, uses.connections());
      partners.requireAll(workspace, uses.partners());
      if (!publishedRevisions.add(workspace.value() + "/" + read.id().value()
          + "/" + source.value())) {
        throw ProcessError.revisionAlreadyPublished("revisão já publicada");
      }
      ProcessSummary stored = definitions.get(workspace, read.id());
      if (stored.definition().latestVersion() != read.definition()
          .latestVersion()) {
        throw ProcessError.preconditionFailed("a definição mudou");
      }
      String json = documents.get(workspace, read.id(), source).json();
      StoredVersion version = new StoredVersion(published.version(), source,
          json);
      put(workspace, read.id(), version);
      definitions.withLatestVersion(stored, published.version().number());
      connections.markUsed(workspace, uses.connections());
      connectionsByPublication.add(uses.connections());
      partners.markUsed(uses.partners(),
          new PartnerUse(read.id(), published.version().number()));
      receipts.store(workspace, context, version.summary());
      return version.summary();
    });
  }

  public Uni<Void> deactivate(WorkspaceId workspace, ProcessId id,
      int number) {
    return Uni.createFrom().voidItem().invoke(() -> {
      StoredVersion stored = versions.get(key(workspace, id, number));
      versions.put(key(workspace, id, number), new StoredVersion(
          stored.version().deactivate(), stored.sourceRevision(),
          stored.document()));
    });
  }

  @Override
  public Uni<Void> deactivate(WorkspaceId workspace, ProcessId id, int number,
      CommandContext context) {
    return deactivate(workspace, id, number).invoke(() -> receipts.store(
        workspace, context,
        versions.get(key(workspace, id, number)).summary()));
  }

  private static String key(WorkspaceId workspace, ProcessId id, int number) {
    return workspace.value() + "/" + id.value() + "/" + number;
  }
}
