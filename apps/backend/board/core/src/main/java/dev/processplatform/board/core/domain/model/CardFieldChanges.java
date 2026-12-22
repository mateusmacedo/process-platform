package dev.processplatform.board.core.domain.model;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * A mudança pedida nos valores dos campos de um cartão: os campos que ganham
 * valor e os que ficam sem ele.
 *
 * <p>
 * NOTE: os valores chegam como saíram do JSON do pedido (texto, número, sim ou
 * não, lista ou objeto) e só viram {@link CardFieldValues} depois de
 * conferidos contra o esquema do tipo.
 */
public record CardFieldChanges(Map<String, Object> set, Set<String> cleared) {

  public CardFieldChanges {
    set = Map.copyOf(set);
    cleared = Set.copyOf(cleared);
  }

  /** Os valores que resultam de aplicar a mudança sobre os atuais. */
  public Map<String, Object> applyTo(CardFieldValues current) {
    Map<String, Object> result = new HashMap<>(current.values());
    for (String name : cleared) {
      result.remove(name);
    }
    result.putAll(set);
    return result;
  }
}
