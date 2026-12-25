package dev.processplatform.process.core.domain.model;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.Collaboration;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Participant;

/**
 * Os parceiros, empresas e papéis, que os participantes da colaboração de uma
 * versão citam: os que a validação lê do workspace para conferir e os que a
 * publicação grava no índice de uso, na mesma transação da versão.
 *
 * <p>
 * NOTE: a citação em branco é problema da validação, e não uso.
 */
public final class VersionPartners {

  private VersionPartners() {
  }

  public static Set<PartnerId> of(Graph graph) {
    Objects.requireNonNull(graph, "graph");
    return graph.declarations().collaboration().map(VersionPartners::citedIn)
        .orElse(Set.of());
  }

  private static Set<PartnerId> citedIn(Collaboration collaboration) {
    Set<PartnerId> cited = new HashSet<>();
    for (Participant participant : collaboration.participants()) {
      collect(participant.partnerEntityRefs(), cited);
      collect(participant.partnerRoleRefs(), cited);
    }
    return Set.copyOf(cited);
  }

  private static void collect(List<String> refs, Set<PartnerId> cited) {
    for (String ref : refs) {
      if (!ref.isBlank()) {
        cited.add(new PartnerId(ref));
      }
    }
  }
}
