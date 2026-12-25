package dev.processplatform.process.core.application.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.process.core.domain.model.CollaborationReferences;
import dev.processplatform.process.core.domain.model.Partner;
import dev.processplatform.process.core.domain.model.PartnerId;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.StoredVersion;
import dev.processplatform.process.core.domain.model.VersionPartners;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Partners;
import dev.processplatform.process.core.domain.port.out.Versions;
import dev.processplatform.process.graph.domain.model.Collaboration;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Participant;
import dev.processplatform.process.graph.domain.model.ParticipantProcess;
import dev.processplatform.process.graph.domain.model.PublishedGraphs;
import dev.processplatform.process.graph.domain.model.VersionRef;
import io.smallrye.mutiny.Uni;

/**
 * Lê do workspace os parceiros e as versões de processo que a colaboração do
 * desenho cita, para a validação ficar pura, como {@link UsedConnections} faz
 * com as conexões. O que é de outro workspace não é lido: para o pedido, não
 * existe.
 */
final class CollaborationReads {

  /**
   * WHY: cada parceiro e cada versão citados custam uma leitura; o teto, o
   * mesmo das outras leituras em paralelo da validação, evita que um rascunho
   * com milhares deles dispare milhares de leituras de uma vez.
   */
  static final int CONCURRENCY = 4;

  private CollaborationReads() {
  }

  static Uni<CollaborationReferences> of(Partners partners, Versions versions,
      WorkspaceId workspace, Graph graph) {
    Optional<Collaboration> declared = graph.declarations().collaboration();
    if (declared.isEmpty()) {
      return Uni.createFrom().item(CollaborationReferences.none());
    }
    return Uni.combine().all()
        .unis(partnersOf(partners, workspace, VersionPartners.of(graph)),
            processesOf(versions, workspace, versionsIn(declared.get())))
        .asTuple().map(read -> CollaborationReferences.of(read.getItem1(),
            read.getItem2()));
  }

  private static Uni<List<Partner>> partnersOf(Partners partners,
      WorkspaceId workspace, Set<PartnerId> cited) {
    if (cited.isEmpty()) {
      return Uni.createFrom().item(List.of());
    }
    List<Uni<Optional<Partner>>> reads = cited.stream()
        .map(id -> partners.find(workspace, id).map(Optional::ofNullable))
        .toList();
    return Uni.join().all(reads).usingConcurrencyOf(CONCURRENCY).andFailFast()
        .map(CollaborationReads::existing);
  }

  private static List<Partner> existing(List<Optional<Partner>> read) {
    List<Partner> found = new ArrayList<>();
    for (Optional<Partner> partner : read) {
      partner.ifPresent(found::add);
    }
    return found;
  }

  /** As versões dos participantes, sem repetição; o id em branco não se lê. */
  private static List<VersionRef> versionsIn(Collaboration collaboration) {
    Set<VersionRef> cited = new LinkedHashSet<>();
    for (Participant participant : collaboration.participants()) {
      if (participant
          .processRef() instanceof ParticipantProcess.PublishedVersion version
          && !version.definitionId().isBlank()) {
        cited.add(version.ref());
      }
    }
    return new ArrayList<>(cited);
  }

  private static Uni<PublishedGraphs> processesOf(Versions versions,
      WorkspaceId workspace, List<VersionRef> cited) {
    if (cited.isEmpty()) {
      return Uni.createFrom().item(PublishedGraphs.none());
    }
    List<Uni<Optional<StoredVersion>>> reads = cited.stream()
        .map(ref -> versions.find(workspace,
            new ProcessId(ref.definitionId()), ref.version())
            .map(Optional::ofNullable))
        .toList();
    return Uni.join().all(reads).usingConcurrencyOf(CONCURRENCY).andFailFast()
        .map(read -> drawn(cited, read));
  }

  private static PublishedGraphs drawn(List<VersionRef> cited,
      List<Optional<StoredVersion>> read) {
    Map<VersionRef, Graph> graphs = new HashMap<>();
    for (int index = 0; index < cited.size(); index++) {
      VersionRef ref = cited.get(index);
      read.get(index)
          .ifPresent(stored -> graphs.put(ref, stored.version().graph()));
    }
    return PublishedGraphs.of(graphs);
  }
}
