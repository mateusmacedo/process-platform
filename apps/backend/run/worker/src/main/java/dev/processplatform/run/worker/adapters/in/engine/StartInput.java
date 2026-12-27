package dev.processplatform.run.worker.adapters.in.engine;

import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;

import dev.processplatform.process.graph.domain.model.StartPoint;

/**
 * O Início por onde a execução começa, na entrada do workflow: o que quem a
 * inicia escolheu ou, com {@code definition}, o do evento que ocorreu, com os
 * valores que ele trouxe.
 *
 * <p>
 * NOTE: os valores vão para o estado da execução, e nunca para log, medida nem
 * linha do tempo.
 */
public record StartInput(String node,
    @JsonInclude(JsonInclude.Include.NON_NULL) String definition,
    @JsonInclude(JsonInclude.Include.NON_EMPTY) Map<String, Object> values) {

  public StartInput {
    values = values == null ? Map.of() : values;
  }

  /** A forma do ponto de início; {@code null} quando ninguém escolheu um. */
  public static StartInput of(StartPoint point) {
    return switch (point) {
      case StartPoint.Plain(var node) ->
        node == null ? null : new StartInput(node, null, Map.of());
      case StartPoint.Triggered(var node, var definition, var values) ->
        new StartInput(node, definition, values);
    };
  }

  StartPoint point() {
    return definition == null
        ? new StartPoint.Plain(node)
        : new StartPoint.Triggered(node, definition, values);
  }
}
