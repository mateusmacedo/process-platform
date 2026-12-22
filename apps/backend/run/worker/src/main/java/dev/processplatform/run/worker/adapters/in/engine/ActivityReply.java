package dev.processplatform.run.worker.adapters.in.engine;

import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * O resultado da atividade do worker Go (ADR 0044): os valores da saída,
 * pelo nome de cada propriedade do esquema de saída, e o resumo do efeito
 * para a linha do tempo ({@code HTTP 201}).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ActivityReply(Map<String, Object> output, Effect effect) {

  static final String DONE = "Atividade concluída";

  /** O resumo do efeito, como o worker o escreveu. */
  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Effect(String summary) {
  }

  /** Os valores da saída; nenhum quando o worker não mandou a saída. */
  Map<String, Object> values() {
    return output == null ? Map.of() : output;
  }

  /** O resumo do efeito ou, sem ele, que a atividade concluiu. */
  String summary() {
    boolean written = effect != null && effect.summary() != null
        && !effect.summary().isBlank();
    return written ? effect.summary() : DONE;
  }
}
