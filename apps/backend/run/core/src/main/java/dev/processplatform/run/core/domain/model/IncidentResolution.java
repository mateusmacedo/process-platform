package dev.processplatform.run.core.domain.model;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * A resolução que uma pessoa pediu para um incidente: o tipo, a saída
 * escolhida, os valores, o responsável da reatribuição, a observação, quem
 * pediu, a chave do pedido e o instante.
 *
 * <p>
 * NOTE: {@code exit} só existe no {@code skip} e no {@code confirm} da etapa
 * que escolhe; {@code values}, só no {@code confirm}; {@code assignee}, só no
 * {@code reassign}, e vazio nele é a tarefa de qualquer membro com a
 * permissão.
 */
public record IncidentResolution(ResolutionKind kind, Optional<String> exit,
    Map<String, Object> values, Optional<TaskAssignee> assignee,
    Optional<String> note, Actor by, IdempotencyKey request, Instant at) {

  public IncidentResolution {
    Objects.requireNonNull(kind, "kind");
    exit = Texts.optional(exit);
    values = Collections.unmodifiableMap(new LinkedHashMap<>(values));
    Objects.requireNonNull(assignee, "assignee");
    note = Texts.optional(note);
    Objects.requireNonNull(by, "by");
    Objects.requireNonNull(request, "request");
    Objects.requireNonNull(at, "at");
  }

  /** O pedido de uma pessoa, já conferido pela execução. */
  static IncidentResolution of(ResolutionRequest request, Authorship by) {
    return new IncidentResolution(request.kind(), request.exit(),
        request.values(), request.assignee(), request.note(), by.actor(),
        by.cause(), by.at());
  }
}
