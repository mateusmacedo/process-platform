package dev.processplatform.process.graph.domain.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Por onde uma execução começa, escolhido por quem a inicia (BPMN 10.4.2): os
 * Inícios de um processo são alternativos, e cada execução passa por um só.
 */
public sealed interface StartPoint {

  /** O id do Início, ou {@code null} quando quem inicia não escolheu um. */
  String node();

  /**
   * O Início sem gatilho, da pessoa, do vínculo ou do processo que chama. Sem
   * {@code node}, vale o único Início sem gatilho do processo.
   */
  record Plain(String node) implements StartPoint {
  }

  /**
   * O Início cujo evento ocorreu: {@code definition} é o id da definição de
   * evento dele, e {@code values}, os dados que a mensagem ou o sinal trouxe,
   * vazios no tempo.
   */
  record Triggered(String node, String definition, Map<String, Object> values)
      implements
        StartPoint {

    public Triggered {
      Objects.requireNonNull(node, "node");
      Objects.requireNonNull(definition, "definition");
      values = values == null
          ? Map.of()
          : Collections.unmodifiableMap(new LinkedHashMap<>(values));
    }
  }

  /** O começo de quem não escolhe: o único Início sem gatilho. */
  static StartPoint unchosen() {
    return new Plain(null);
  }
}
