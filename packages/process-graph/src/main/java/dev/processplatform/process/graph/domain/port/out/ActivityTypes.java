package dev.processplatform.process.graph.domain.port.out;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.ActivityRef;
import dev.processplatform.process.graph.domain.model.ActivityType;

/**
 * O catálogo das atividades da tarefa automatizada e do envio de mensagem
 * (ADR 0044), para validar o bloco e montar os campos do resultado.
 *
 * <p>
 * NOTE: a consulta não faz I/O: as entradas são imutáveis, e quem implementa
 * lê o catálogo de {@code packages/contracts} uma vez.
 */
@FunctionalInterface
public interface ActivityTypes {

  /** A versão da atividade, ou vazio quando o catálogo não a tem. */
  Optional<ActivityType> find(ActivityRef ref);

  /** O catálogo vazio, de quem não executa nem valida atividades. */
  static ActivityTypes none() {
    return ref -> Optional.empty();
  }

  /** O catálogo com as entradas dadas. */
  static ActivityTypes of(Collection<ActivityType> types) {
    Map<ActivityRef, ActivityType> byRef = new HashMap<>();
    for (ActivityType type : types) {
      if (byRef.put(type.ref(), type) != null) {
        throw new IllegalArgumentException(
            "o catálogo repete a atividade " + type.ref().text());
      }
    }
    Map<ActivityRef, ActivityType> copy = Map.copyOf(byRef);
    return ref -> Optional.ofNullable(copy.get(ref));
  }
}
