package dev.processplatform.board.core.domain.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * O Início por onde a execução começa, na forma do {@code start} do
 * {@code run.start-requested.v1}: o nó do desenho, o evento que o disparou
 * ({@code none} no Início sem gatilho), a definição do evento e os dados que
 * ele trouxe, estes dois nulos no Início sem gatilho.
 *
 * <p>
 * SAFETY: os dados do evento são do processo e nunca vão para log, medida nem
 * recusa: o texto do ponto de início mostra só quantos são.
 */
public record RunStartPoint(String nodeId, String kind, String definitionId,
    Map<String, Object> values) {

  public RunStartPoint {
    Objects.requireNonNull(nodeId, "nodeId");
    Objects.requireNonNull(kind, "kind");
    if (values != null) {
      values = Collections.unmodifiableMap(new LinkedHashMap<>(values));
    }
  }

  /** O Início sem gatilho que a pessoa escolheu no vínculo. */
  public static RunStartPoint plain(String nodeId) {
    return new RunStartPoint(nodeId, ProcessStart.Kind.NONE.value(), null,
        null);
  }

  /** O Início que uma ocorrência disparou, com os dados que ela trouxe. */
  public static RunStartPoint byEvent(String nodeId, ProcessStart.Kind kind,
      String definitionId, Map<String, Object> values) {
    Objects.requireNonNull(definitionId, "definitionId");
    Objects.requireNonNull(values, "values");
    return new RunStartPoint(nodeId, kind.value(), definitionId, values);
  }

  RunStartPoint withoutValues() {
    return new RunStartPoint(nodeId, kind, definitionId, null);
  }

  @Override
  public String toString() {
    int count = values == null ? 0 : values.size();
    return "RunStartPoint[nodeId=" + nodeId + ", kind=" + kind
        + ", definitionId=" + definitionId + ", values=" + count + "]";
  }
}
