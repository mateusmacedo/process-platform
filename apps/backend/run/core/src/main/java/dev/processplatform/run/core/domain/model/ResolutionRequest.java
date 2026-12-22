package dev.processplatform.run.core.domain.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * O que a pessoa pede para resolver um incidente, como chega da API: o tipo,
 * a saída, os valores, o responsável da reatribuição (vazio é qualquer
 * membro) e a observação. A execução confere o pedido contra o incidente.
 */
public record ResolutionRequest(ResolutionKind kind, Optional<String> exit,
    Map<String, Object> values, Optional<TaskAssignee> assignee,
    Optional<String> note) {

  public ResolutionRequest {
    Objects.requireNonNull(kind, "kind");
    exit = Texts.optional(exit);
    values = Collections.unmodifiableMap(new LinkedHashMap<>(values));
    Objects.requireNonNull(assignee, "assignee");
    note = Texts.optional(note);
  }
}
