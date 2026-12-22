package dev.processplatform.process.core.domain.model;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.OfferedStep;

/**
 * O que uma expressão de um lugar do canvas consegue ler: os nós do nível que
 * oferecem dados, as entradas declaradas pelo subprocesso dono e, quando a
 * ordem importa, os nós por onde o fluxo pode ter passado antes.
 *
 * <p>
 * NOTE: {@code inputs} é {@code null} no canvas principal, que não tem
 * entradas; {@code upstream} é {@code null} quando a ordem não importa (as
 * saídas do subprocesso leem qualquer nó de dentro).
 */
record DataContext(List<OfferedStep> steps, Set<String> inputs,
    Set<String> upstream) {

  Optional<OfferedStep> step(String key) {
    for (OfferedStep step : steps) {
      if (step.key().equals(key)) {
        return Optional.of(step);
      }
    }
    return Optional.empty();
  }
}
