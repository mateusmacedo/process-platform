package dev.processplatform.process.graph.domain.port.out;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A linguagem das expressões do processo (CEL, no dialeto do ADR 0019): a
 * condição de um ramo, o valor inicial de um campo e as entradas e saídas de
 * um subprocesso.
 *
 * <p>
 * NOTE: os valores que uma expressão enxerga são {@link Double} (qualquer
 * número, inclusive o inteiro escrito na expressão), {@link Boolean} e
 * {@link String} (texto e data no formato {@code AAAA-MM-DD}, que compara
 * como texto), e a lista de um campo de lista é uma {@link List} desses
 * números ou textos (ADR 0041), que a expressão percorre com {@code size()},
 * {@code in} e as macros. O que não dá para calcular ou conferir volta como
 * valor, nunca como exceção, com o motivo seguro para exibir. Não faz I/O e
 * não lê relógio: é determinística.
 */
public interface ExpressionEngine {

  /** Nome, nas expressões, do grupo com os dados das etapas do nível. */
  String STEPS_ROOT = "etapas";

  /** Nome, nas expressões, do grupo com as entradas do subprocesso. */
  String INPUT_ROOT = "entrada";

  Evaluation evaluate(String expression, Scope scope);

  Check check(String expression);

  /**
   * Os dados que uma expressão enxerga: as etapas do mesmo nível, pela chave
   * da etapa, e as entradas do subprocesso.
   */
  record Scope(Map<String, Map<String, Object>> steps,
      Map<String, Object> input) {

    public static final Scope EMPTY = new Scope(Map.of(), Map.of());

    public Scope {
      steps = Map.copyOf(Objects.requireNonNull(steps, "steps"));
      input = Map.copyOf(Objects.requireNonNull(input, "input"));
    }
  }

  sealed interface Evaluation permits Evaluated, NotEvaluated {
  }

  record Evaluated(Object value) implements Evaluation {

    public Evaluated {
      Objects.requireNonNull(value, "value");
    }
  }

  record NotEvaluated(String message) implements Evaluation {

    public NotEvaluated {
      Objects.requireNonNull(message, "message");
    }
  }

  sealed interface Check permits Checked, Broken {
  }

  /**
   * A expressão está bem escrita; {@code references} são os caminhos dos dados
   * que ela lê, como {@code [etapas, pedido, valor]}, sem repetição e na ordem
   * em que aparecem.
   */
  record Checked(List<List<String>> references) implements Check {

    public Checked {
      references = references.stream().map(List::copyOf).toList();
    }
  }

  /** {@code column}, a partir de 1, ou zero quando a linguagem não informa. */
  record Broken(String message, int column) implements Check {

    public Broken {
      Objects.requireNonNull(message, "message");
    }
  }
}
