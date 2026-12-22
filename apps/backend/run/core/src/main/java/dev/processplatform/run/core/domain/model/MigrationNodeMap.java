package dev.processplatform.run.core.domain.model;

import java.util.LinkedHashMap;
import java.util.Map;

import dev.processplatform.process.graph.domain.model.Graph;

/**
 * O mapa de nós do plano conferido contra os dois grafos: cada nó de origem
 * e cada nó de destino tem de existir. A conferência de semântica e de
 * recusa fica para a análise, que tem o nível compilado.
 */
public final class MigrationNodeMap {

  private MigrationNodeMap() {
  }

  public static Map<String, String> checked(Map<String, String> map,
      Graph from, Graph to) {
    Map<String, String> checked = new LinkedHashMap<>();
    for (Map.Entry<String, String> entry : map.entrySet()) {
      if (from.node(entry.getKey()).isEmpty()) {
        throw MigrationError.planInvalid("O nó de origem "
            + entry.getKey() + " não existe na versão de origem.");
      }
      if (to.node(entry.getValue()).isEmpty()) {
        throw MigrationError.planInvalid("O nó de destino "
            + entry.getValue() + " não existe na versão de destino.");
      }
      checked.put(entry.getKey(), entry.getValue());
    }
    return checked;
  }
}
