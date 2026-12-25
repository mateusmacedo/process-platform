package dev.processplatform.process.core.domain.model;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.PublishedGraphs;
import dev.processplatform.process.graph.domain.model.VersionRef;

/**
 * O que a colaboração do processo cita fora dele, lido do workspace antes da
 * validação, para ela ficar pura, como as conexões em
 * {@link WorkspaceConnections}: o tipo de cada parceiro, pelo id, e as versões
 * publicadas dos processos dos participantes. O citado que não está aqui não
 * existe no workspace.
 */
public final class CollaborationReferences {

  private static final CollaborationReferences NONE = new CollaborationReferences(
      Map.of(), PublishedGraphs.none());

  private final Map<String, PartnerType> partners;
  private final PublishedGraphs processes;

  private CollaborationReferences(Map<String, PartnerType> partners,
      PublishedGraphs processes) {
    this.partners = Map.copyOf(partners);
    this.processes = Objects.requireNonNull(processes, "processes");
  }

  /** Nada lido: tudo o que a colaboração cita falta no workspace. */
  public static CollaborationReferences none() {
    return NONE;
  }

  /** Os parceiros e as versões de processo lidos do workspace. */
  public static CollaborationReferences of(Collection<Partner> partners,
      PublishedGraphs processes) {
    Map<String, PartnerType> types = new HashMap<>();
    for (Partner partner : partners) {
      types.put(partner.id().value(), partner.type());
    }
    return new CollaborationReferences(types, processes);
  }

  /** O parceiro existe no workspace e é do tipo com que foi citado. */
  boolean hasPartner(String partnerRef, PartnerType type) {
    return partners.get(partnerRef) == type;
  }

  /** O desenho da versão, ou vazio quando ela não existe no workspace. */
  Optional<Graph> process(VersionRef version) {
    return processes.find(version);
  }
}
