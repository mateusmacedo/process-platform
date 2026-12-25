package dev.processplatform.process.graph.domain.port.out;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A linguagem das expressões do processo (CEL, no dialeto do ADR 0019): a
 * condição de um ramo, o valor inicial de um campo, a regra que mostra um
 * campo, as entradas e saídas de um subprocesso e o valor de uma chave de
 * correlação, extraído da carga de uma mensagem ou lido dos dados do processo.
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

  /**
   * Nome, na regra que mostra um campo, do grupo com as respostas do mesmo
   * formulário; não existe nas outras expressões.
   */
  String FORM_ROOT = "formulario";

  /**
   * Nome, na expressão que extrai o valor de uma chave de correlação, da carga
   * da mensagem; não existe nas outras expressões.
   */
  String MESSAGE_ROOT = "mensagem";

  /**
   * O teto da regra que mostra um campo, em caracteres e em iterações.
   *
   * <p>
   * INVARIANT: cada adaptador aplica os dois a toda avaliação de
   * {@link Scope#ofForm}, qualquer que seja o limite dele nas outras
   * expressões: com tetos diferentes, um serviço mostraria o campo que o
   * outro oculta.
   */
  int MAX_FORM_RULE_LENGTH = 500;
  int MAX_FORM_RULE_ITERATIONS = 10_000;

  Evaluation evaluate(String expression, Scope scope);

  Check check(String expression);

  /**
   * Confere a regra que mostra um campo, que aceita menos da linguagem: só o
   * que o painel e o backend calculam igual (ADR 0019).
   *
   * <p>
   * NOTE: a linguagem sem essa diferença confere a regra como as outras
   * expressões.
   */
  default Check checkFormRule(String rule) {
    return check(rule);
  }

  /**
   * Confere a expressão que extrai o valor de uma chave de correlação, que só
   * lê a carga da mensagem ({@link #MESSAGE_ROOT}).
   *
   * <p>
   * NOTE: a linguagem que confere só a escrita confere esta como as outras
   * expressões.
   */
  default Check checkMessagePath(String messagePath) {
    return check(messagePath);
  }

  /**
   * Os dados que uma expressão enxerga: as etapas do mesmo nível, pela chave
   * da etapa, e as entradas do subprocesso; ou, na regra que mostra um campo,
   * só as respostas do mesmo formulário, pela chave do campo; ou, na extração
   * do valor de uma chave de correlação, só a carga da mensagem.
   *
   * <p>
   * NOTE: {@code form} é {@code null} fora da regra que mostra um campo, e
   * vazio no formulário que ainda não tem resposta; {@code message} é
   * {@code null} fora da extração, e vazio na mensagem que não leva dados.
   */
  record Scope(Map<String, Map<String, Object>> steps,
      Map<String, Object> input, Map<String, Object> form,
      Map<String, Object> message) {

    public static final Scope EMPTY = new Scope(Map.of(), Map.of());

    public Scope {
      steps = Map.copyOf(Objects.requireNonNull(steps, "steps"));
      input = Map.copyOf(Objects.requireNonNull(input, "input"));
      form = form == null ? null : Map.copyOf(form);
      message = message == null ? null : Map.copyOf(message);
    }

    /** O escopo sem mensagem. */
    public Scope(Map<String, Map<String, Object>> steps,
        Map<String, Object> input, Map<String, Object> form) {
      this(steps, input, form, null);
    }

    /** O escopo das etapas e das entradas, sem formulário. */
    public Scope(Map<String, Map<String, Object>> steps,
        Map<String, Object> input) {
      this(steps, input, null);
    }

    /** O escopo da regra que mostra um campo: só as respostas dadas. */
    public static Scope ofForm(Map<String, Object> answers) {
      return new Scope(Map.of(), Map.of(),
          Objects.requireNonNull(answers, "answers"));
    }

    /** O escopo da extração: só a carga da mensagem, sem valor nulo. */
    public static Scope ofMessage(Map<String, Object> payload) {
      return new Scope(Map.of(), Map.of(), null,
          Objects.requireNonNull(payload, "payload"));
    }

    public boolean readsForm() {
      return form != null;
    }

    public boolean readsMessage() {
      return message != null;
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
