package dev.processplatform.process.graph.domain.port.out;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * A linguagem das expressões do processo (CEL, no dialeto do ADR 0019): a
 * condição de um ramo, o valor inicial de um campo, a regra que mostra um
 * campo, as entradas e saídas de um subprocesso e o valor de uma chave de
 * correlação, extraído da carga de uma mensagem ou lido dos dados do processo,
 * e o script de uma etapa.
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
   * Nome, na regra que mostra um subcampo, do grupo com as respostas dos
   * subcampos anteriores da mesma linha; não existe nas outras expressões.
   */
  String ROW_ROOT = "linha";

  /**
   * Nome, na expressão que extrai o valor de uma chave de correlação, da carga
   * da mensagem; não existe nas outras expressões.
   */
  String MESSAGE_ROOT = "mensagem";

  /**
   * Nome, na expressão de uma atividade que repete, do grupo com o item e as
   * contagens da repetição; não existe nas outras expressões.
   */
  String REPETITION_ROOT = "repeticao";

  /**
   * Nome, na expressão de um candidato da tarefa, do grupo com os dados da
   * execução; não existe nas outras expressões.
   */
  String EXECUTION_ROOT = "execucao";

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

  /**
   * O teto do script de uma etapa, em caracteres e em iterações.
   *
   * <p>
   * INVARIANT: cada adaptador aplica os dois a cada script, qualquer que seja
   * o limite dele nas outras expressões: o script roda dentro da tarefa do
   * workflow, que é de todas as execuções.
   */
  int MAX_SCRIPT_LENGTH = 4_000;
  int MAX_SCRIPT_ITERATIONS = 10_000;

  Evaluation evaluate(String expression, Scope scope);

  /**
   * Calcula o script de uma etapa: uma expressão que lê as etapas e as
   * entradas e devolve um mapa com os resultados, com {@code cel.bind} para
   * dar nome a um valor no meio.
   *
   * <p>
   * NOTE: a linguagem sem essa diferença calcula o script como as outras
   * expressões.
   */
  default Evaluation evaluateScript(String script, Scope scope) {
    return evaluate(script, scope);
  }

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
   * Confere a escrita do script de uma etapa.
   *
   * <p>
   * NOTE: a linguagem sem essa diferença confere o script como as outras
   * expressões.
   */
  default Check checkScript(String script) {
    return check(script);
  }

  /**
   * As chaves do mapa que o script devolve, quando ele termina num mapa
   * escrito com chaves de texto; vazio quando só o cálculo as diz.
   */
  default Optional<List<String>> scriptKeysOf(String script) {
    return Optional.empty();
  }

  /**
   * Os dados que uma expressão enxerga: as etapas do mesmo nível, pela chave
   * da etapa, e as entradas do subprocesso; ou, na regra que mostra um campo,
   * só as respostas do mesmo formulário, pela chave do campo, e, na regra de
   * um subcampo, também as da mesma linha; ou, na extração
   * do valor de uma chave de correlação, só a carga da mensagem. A atividade
   * que repete soma às etapas e às entradas os dados da repetição, e a
   * expressão de um candidato da tarefa, os da execução.
   *
   * <p>
   * NOTE: {@code form} é {@code null} fora da regra que mostra um campo, e
   * vazio no formulário que ainda não tem resposta; {@code message} é
   * {@code null} fora da extração, e vazio na mensagem que não leva dados;
   * {@code repetition} é {@code null} fora da atividade que repete, e
   * {@code execution}, fora da expressão de um candidato; {@code row} é
   * {@code null} fora da regra de um subcampo.
   */
  record Scope(Map<String, Map<String, Object>> steps,
      Map<String, Object> input, Map<String, Object> form,
      Map<String, Object> message, Map<String, Object> repetition,
      Map<String, Object> execution, Map<String, Object> row) {

    public static final Scope EMPTY = new Scope(Map.of(), Map.of());

    public Scope {
      steps = Map.copyOf(Objects.requireNonNull(steps, "steps"));
      input = Map.copyOf(Objects.requireNonNull(input, "input"));
      form = form == null ? null : Map.copyOf(form);
      message = message == null ? null : Map.copyOf(message);
      repetition = repetition == null ? null : Map.copyOf(repetition);
      execution = execution == null ? null : Map.copyOf(execution);
      row = row == null ? null : Map.copyOf(row);
    }

    /** O escopo sem linha de grupo. */
    public Scope(Map<String, Map<String, Object>> steps,
        Map<String, Object> input, Map<String, Object> form,
        Map<String, Object> message, Map<String, Object> repetition,
        Map<String, Object> execution) {
      this(steps, input, form, message, repetition, execution, null);
    }

    /** O escopo sem mensagem, repetição nem execução. */
    public Scope(Map<String, Map<String, Object>> steps,
        Map<String, Object> input, Map<String, Object> form) {
      this(steps, input, form, null, null, null);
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

    /** O escopo da regra que mostra um subcampo numa linha do grupo. */
    public static Scope ofRow(Map<String, Object> answers,
        Map<String, Object> row) {
      return new Scope(Map.of(), Map.of(),
          Objects.requireNonNull(answers, "answers"), null, null, null,
          Objects.requireNonNull(row, "row"));
    }

    /** O escopo da extração: só a carga da mensagem, sem valor nulo. */
    public static Scope ofMessage(Map<String, Object> payload) {
      return new Scope(Map.of(), Map.of(), null,
          Objects.requireNonNull(payload, "payload"), null, null);
    }

    /** O mesmo escopo, com os dados da repetição, sem valor nulo. */
    public Scope withRepetition(Map<String, Object> attributes) {
      return new Scope(steps, input, form, message,
          Objects.requireNonNull(attributes, "attributes"), execution);
    }

    /** O mesmo escopo, com os dados da execução, sem valor nulo. */
    public Scope withExecution(Map<String, Object> attributes) {
      return new Scope(steps, input, form, message, repetition,
          Objects.requireNonNull(attributes, "attributes"));
    }

    public boolean readsForm() {
      return form != null;
    }

    public boolean readsMessage() {
      return message != null;
    }

    public boolean readsRepetition() {
      return repetition != null;
    }

    public boolean readsExecution() {
      return execution != null;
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
   * em que aparecem, e {@code comparisons}, as comparações de um desses dados
   * com textos escritos na expressão.
   */
  record Checked(List<List<String>> references,
      List<Comparison> comparisons) implements Check {

    public Checked {
      references = references.stream().map(List::copyOf).toList();
      comparisons = List.copyOf(comparisons);
    }

    /** A expressão que não compara dado nenhum com texto. */
    public Checked(List<List<String>> references) {
      this(references, List.of());
    }
  }

  /**
   * Um dado comparado com textos escritos na expressão. {@code path} é o
   * caminho de {@code references} com os nomes unidos por ponto, como
   * {@code etapas.pedido.prioridade}; dentro de {@code all}, {@code exists},
   * {@code filter} e {@code map} sobre um grupo, é o caminho do grupo seguido
   * do subcampo. Em {@link Operator#IN}, {@code literals} são os textos da
   * lista; nos outros, o único texto comparado.
   */
  record Comparison(String path, Operator operator, List<String> literals) {

    public Comparison {
      Objects.requireNonNull(path, "path");
      Objects.requireNonNull(operator, "operator");
      literals = List.copyOf(literals);
    }
  }

  enum Operator {
    EQUALS,
    NOT_EQUALS,
    IN,
    STARTS_WITH,
    ENDS_WITH,
    CONTAINS,
    MATCHES
  }

  /** {@code column}, a partir de 1, ou zero quando a linguagem não informa. */
  record Broken(String message, int column) implements Check {

    public Broken {
      Objects.requireNonNull(message, "message");
    }
  }
}
