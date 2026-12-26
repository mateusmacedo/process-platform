package dev.processplatform.process.core.domain.model;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.ActivityRules;
import dev.processplatform.process.graph.domain.model.ConnectionUse;
import dev.processplatform.process.graph.domain.model.EndPointDeclaration;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.port.out.ActivityTypes;

/**
 * As conexões que os blocos e os campos conferidos por API de uma versão usam,
 * também nos canvas internos dos subprocessos: as que a validação lê do workspace para conferir e as que
 * a publicação grava no índice de uso na mesma transação da versão
 * (ADR 0044).
 *
 * <p>
 * NOTE: conta só o bloco com atividade do catálogo ou o campo com conferência
 * que tem conexão escrita; o que falta neles é problema da validação, e não
 * uso.
 */
public final class VersionConnections {

  private VersionConnections() {
  }

  public static Set<ConnectionId> of(Graph graph, ActivityTypes activities) {
    Objects.requireNonNull(graph, "graph");
    Objects.requireNonNull(activities, "activities");
    Set<ConnectionId> used = new HashSet<>();
    for (ConnectionUse use : ActivityRules.connectionUses(graph, activities)) {
      used.add(new ConnectionId(use.connectionId()));
    }
    used.addAll(FieldCheckRules.connectionIds(graph));
    return Set.copyOf(used);
  }

  /**
   * As conexões que a validação lê: as usadas e as dos pontos de acesso.
   *
   * <p>
   * WHY: a do ponto de acesso só preenche a do bloco, que é a que vale na
   * execução; por isso ela é conferida, mas não entra no índice de uso.
   */
  public static Set<ConnectionId> withEndPoints(Graph graph,
      Set<ConnectionId> used) {
    Set<ConnectionId> read = new HashSet<>(used);
    for (EndPointDeclaration endPoint : graph.declarations().endPoints()) {
      endPoint.connection().map(ConnectionId::new).ifPresent(read::add);
    }
    return Set.copyOf(read);
  }
}
