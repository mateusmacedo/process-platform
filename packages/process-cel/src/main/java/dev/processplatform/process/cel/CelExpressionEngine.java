package dev.processplatform.process.cel;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import dev.cel.common.CelAbstractSyntaxTree;
import dev.cel.common.CelException;
import dev.cel.common.CelOptions;
import dev.cel.common.CelValidationException;
import dev.cel.common.types.CelType;
import dev.cel.common.types.MapType;
import dev.cel.common.types.SimpleType;
import dev.cel.common.values.NullValue;
import dev.cel.compiler.CelCompiler;
import dev.cel.compiler.CelCompilerBuilder;
import dev.cel.compiler.CelCompilerFactory;
import dev.cel.extensions.CelExtensions;
import dev.cel.parser.CelStandardMacro;
import dev.cel.runtime.CelRuntime;
import dev.cel.runtime.CelRuntimeFactory;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * Adaptador do {@link ExpressionEngine} com a biblioteca CEL do Java
 * ({@code dev.cel:cel}), no dialeto do ADR 0019: os grupos {@code etapas} e
 * {@code entrada}, cada inteiro escrito e cada tamanho tratados como decimal,
 * a data como texto e a lista de um campo de lista como lista (ADR 0041). A
 * regra que mostra um campo lê só o grupo {@code formulario}, e a extração do
 * valor de uma chave de correlação, só a {@code mensagem}. A atividade que
 * repete lê também o grupo {@code repeticao}, e a expressão de um candidato da
 * tarefa, o grupo {@code execucao} e, na instância de uma etapa que se repete,
 * os dois. O script de uma etapa lê o que as outras
 * expressões leem e tem também o {@code cel.bind}.
 *
 * <p>
 * WHY: a versão é a 0.13.1 porque a 0.14 e a 0.15 falham na carga com
 * {@code ProtobufRuntimeVersionException} contra o protobuf 4.35.0 que a
 * plataforma do Quarkus 3.40 impõe. Ao subir o Quarkus, confira se a versão
 * nova carrega antes de trocá-la.
 *
 * <p>
 * NOTE: o compilador e o runtime são imutáveis e seguros entre threads, então
 * são criados uma vez. A conferência dos tipos usa o grupo de dados como
 * {@code map<string, dyn>}: um tipo que não combina aparece ao calcular, como
 * no adaptador do painel, e {@link #check} só confere a escrita.
 */
public class CelExpressionEngine implements ExpressionEngine {

  private static final CelType DATA_GROUP = MapType.create(SimpleType.STRING,
      SimpleType.DYN);
  private static final List<String> DATA_ROOTS = List.of(STEPS_ROOT,
      INPUT_ROOT);
  private static final List<String> MESSAGE_ROOTS = List.of(MESSAGE_ROOT);
  private static final List<String> REPETITION_ROOTS = List.of(STEPS_ROOT,
      INPUT_ROOT, REPETITION_ROOT);
  private static final List<String> EXECUTION_ROOTS = List.of(STEPS_ROOT,
      INPUT_ROOT, EXECUTION_ROOT);
  private static final List<String> INSTANCE_CANDIDATE_ROOTS = List
      .of(STEPS_ROOT, INPUT_ROOT, REPETITION_ROOT, EXECUTION_ROOT);
  private static final Dialect UNLIMITED = Dialect.of(
      CelOptions.current().build(), 0, DATA_ROOTS);
  private static final Dialect UNLIMITED_MESSAGE = Dialect.of(
      CelOptions.current().build(), 0, MESSAGE_ROOTS);
  private static final Dialect UNLIMITED_REPETITION = Dialect.of(
      CelOptions.current().build(), 0, REPETITION_ROOTS);
  private static final Dialect UNLIMITED_EXECUTION = Dialect.of(
      CelOptions.current().build(), 0, EXECUTION_ROOTS);
  private static final Dialect UNLIMITED_INSTANCE_CANDIDATE = Dialect.of(
      CelOptions.current().build(), 0, INSTANCE_CANDIDATE_ROOTS);

  /**
   * WHY: a regra que mostra um campo tem o próprio dialeto, igual em toda
   * instância: o teto não depende de quem cria o motor, e os grupos das
   * etapas, do formulário e da mensagem nunca se misturam numa expressão.
   *
   * <p>
   * NOTE: a biblioteca para uma volta depois do teto, para a contagem saber
   * que ele passou ({@link LoopCount}).
   */
  private static final Dialect FORM_RULE = Dialect.ofFormRule(
      CelOptions.current()
          .comprehensionMaxIterations(MAX_FORM_RULE_ITERATIONS + 1).build(),
      MAX_FORM_RULE_LENGTH);

  /**
   * WHY: o script também tem o próprio dialeto, igual em toda instância: ele
   * roda dentro da tarefa do workflow, e o teto não depende de quem cria o
   * motor.
   */
  private static final Dialect SCRIPT = Dialect.ofScript(CelOptions.current()
      .comprehensionMaxIterations(MAX_SCRIPT_ITERATIONS + 1).build());

  /** Tamanho máximo da expressão no limite opt-in; sem limite, zero. */
  public static final int MAX_EXPRESSION_LENGTH = 500;

  private final Dialect data;
  private final Dialect message;
  private final Dialect repetition;
  private final Dialect execution;
  private final Dialect instanceCandidate;

  /**
   * O que uma expressão pode ler e até onde ela vai: {@code maxLength} zero
   * não limita o tamanho. A regra que mostra um campo ({@link Kind#FORM_RULE})
   * tem menos funções e as voltas contadas por fora da biblioteca, e o script
   * ({@link Kind#SCRIPT}), as voltas e o tamanho de cada valor.
   */
  private record Dialect(CelCompiler compiler, CelRuntime runtime,
      int maxLength, Kind kind) {

    private enum Kind {
      DATA,
      FORM_RULE,
      SCRIPT
    }

    static Dialect of(CelOptions options, int maxLength,
        List<String> roots) {
      return of(options, maxLength, roots, Kind.DATA);
    }

    static Dialect ofFormRule(CelOptions options, int maxLength) {
      return of(options, maxLength, List.of(FORM_ROOT, ROW_ROOT),
          Kind.FORM_RULE);
    }

    static Dialect ofScript(CelOptions options) {
      return of(options, MAX_SCRIPT_LENGTH, DATA_ROOTS, Kind.SCRIPT);
    }

    private static Dialect of(CelOptions options, int maxLength,
        List<String> roots, Kind kind) {
      CelCompilerBuilder compiler = CelCompilerFactory
          .standardCelCompilerBuilder().setOptions(options)
          .setStandardMacros(CelStandardMacro.STANDARD_MACROS);
      for (String root : roots) {
        compiler.addVar(root, DATA_GROUP);
      }
      if (kind == Kind.SCRIPT) {
        compiler.addLibraries(CelExtensions.bindings());
      }
      CelRuntime runtime = CelRuntimeFactory.standardCelRuntimeBuilder()
          .setOptions(options).build();
      return new Dialect(compiler.build(), runtime, maxLength, kind);
    }

    boolean refusesLengthOf(String expression) {
      return maxLength > 0 && expression.length() > maxLength;
    }

    CelAbstractSyntaxTree parse(String expression)
        throws CelValidationException {
      return compiler.parse(expression).getAst();
    }

    Optional<String> refusedIn(CelAbstractSyntaxTree parsed) {
      return kind == Kind.FORM_RULE
          ? FormRuleFunctions.refusedIn(parsed)
          : Optional.empty();
    }

    Evaluation compute(CelAbstractSyntaxTree parsed,
        Map<String, Object> variables) throws CelException {
      CelAbstractSyntaxTree decimal = DecimalSizes
          .of(DecimalLiterals.of(parsed));
      CelAbstractSyntaxTree checked = compiler.check(decimal).getAst();
      CelRuntime.Program program = runtime.createProgram(checked);
      return switch (kind) {
        case DATA -> new Evaluated(plain(program.eval(variables)));
        case FORM_RULE -> ruled(checked, program, variables);
        case SCRIPT -> scripted(checked, program, variables);
      };
    }

    private static Evaluation ruled(CelAbstractSyntaxTree checked,
        CelRuntime.Program program, Map<String, Object> variables)
        throws CelException {
      LoopCount loops = LoopCount.of(checked);
      Object result = program.trace(variables, loops);
      return loops.passed(MAX_FORM_RULE_ITERATIONS)
          ? new NotEvaluated(FailureMessages.ITERATION_LIMIT)
          : new Evaluated(plain(result));
    }

    private static Evaluation scripted(CelAbstractSyntaxTree checked,
        CelRuntime.Program program, Map<String, Object> variables) {
      ScriptLimits limits = ScriptLimits.of(checked);
      try {
        Object result = program.trace(variables, limits);
        return limits.problem().<Evaluation>map(NotEvaluated::new)
            .orElseGet(() -> new Evaluated(plain(result)));
      } catch (CelException failure) {
        return new NotEvaluated(limits.problem()
            .orElseGet(() -> FailureMessages.notComputed(failure)));
      }
    }
  }

  /**
   * NOTE: sem limite de iterações, como o {@code process} e o {@code run-worker}
   * já usam. O limite é opt-in pelo construtor com {@code maxIterations}.
   */
  public CelExpressionEngine() {
    this(UNLIMITED, UNLIMITED_MESSAGE, UNLIMITED_REPETITION,
        UNLIMITED_EXECUTION, UNLIMITED_INSTANCE_CANDIDATE);
  }

  /**
   * Limite de iterações das macros de lista ({@code all}, {@code exists},
   * {@code map}, {@code filter}) por avaliação. Quando estoura, a avaliação vira
   * {@link NotEvaluated} com o motivo de limite, e não exceção.
   *
   * <p>
   * WHY: a 0.13.1 não tem limite de custo em tempo de execução; o limite de
   * iterações é o único teto que a biblioteca aplica dentro da avaliação. Um
   * prazo de parede fica com quem chama, e ele não interrompe a thread do CEL.
   *
   * <p>
   * NOTE: a regra que mostra um campo não segue este limite, e sim o da porta
   * ({@link ExpressionEngine#MAX_FORM_RULE_ITERATIONS}).
   */
  public CelExpressionEngine(int maxIterations) {
    this(limited(maxIterations, DATA_ROOTS),
        limited(maxIterations, MESSAGE_ROOTS),
        limited(maxIterations, REPETITION_ROOTS),
        limited(maxIterations, EXECUTION_ROOTS),
        limited(maxIterations, INSTANCE_CANDIDATE_ROOTS));
  }

  private CelExpressionEngine(Dialect data, Dialect message,
      Dialect repetition, Dialect execution, Dialect instanceCandidate) {
    this.data = data;
    this.message = message;
    this.repetition = repetition;
    this.execution = execution;
    this.instanceCandidate = instanceCandidate;
  }

  private static Dialect limited(int maxIterations, List<String> roots) {
    return Dialect.of(
        CelOptions.current().comprehensionMaxIterations(maxIterations).build(),
        MAX_EXPRESSION_LENGTH, roots);
  }

  @Override
  public Evaluation evaluate(String expression, Scope scope) {
    return evaluate(dialectOf(scope), expression, scope);
  }

  @Override
  public Evaluation evaluateScript(String script, Scope scope) {
    return evaluate(SCRIPT, script, scope);
  }

  private static Evaluation evaluate(Dialect dialect, String expression,
      Scope scope) {
    if (dialect.refusesLengthOf(expression)) {
      return new NotEvaluated(FailureMessages.tooLong(dialect.maxLength()));
    }
    CelAbstractSyntaxTree parsed;
    try {
      parsed = dialect.parse(expression);
    } catch (CelValidationException e) {
      return new NotEvaluated(badlyWritten(dialect, e));
    }
    Optional<String> refused = dialect.refusedIn(parsed);
    if (refused.isPresent()) {
      return new NotEvaluated(FailureMessages.outsideFormRule(refused.get()));
    }
    return run(dialect, parsed, scope);
  }

  private Dialect dialectOf(Scope scope) {
    if (scope.readsForm()) {
      return FORM_RULE;
    }
    if (scope.readsMessage()) {
      return message;
    }
    if (scope.readsExecution()) {
      return scope.readsRepetition() ? instanceCandidate : execution;
    }
    return scope.readsRepetition() ? repetition : data;
  }

  @Override
  public Check check(String expression) {
    return check(data, expression);
  }

  @Override
  public Check checkFormRule(String rule) {
    return check(FORM_RULE, rule);
  }

  @Override
  public Check checkMessagePath(String messagePath) {
    return check(message, messagePath);
  }

  @Override
  public Check checkScript(String script) {
    return check(SCRIPT, script);
  }

  @Override
  public Optional<List<String>> scriptKeysOf(String script) {
    if (SCRIPT.refusesLengthOf(script)) {
      return Optional.empty();
    }
    try {
      return ScriptKeys.of(SCRIPT.parse(script));
    } catch (CelValidationException badlyWritten) {
      return Optional.empty();
    }
  }

  private static Check check(Dialect dialect, String expression) {
    if (dialect.refusesLengthOf(expression)) {
      return new Broken(FailureMessages.tooLong(dialect.maxLength()), 0);
    }
    try {
      CelAbstractSyntaxTree parsed = dialect.parse(expression);
      Optional<String> refused = dialect.refusedIn(parsed);
      if (refused.isPresent()) {
        return new Broken(FailureMessages.outsideFormRule(refused.get()), 0);
      }
      return DataReferences.of(parsed);
    } catch (CelValidationException e) {
      return new Broken(badlyWritten(dialect, e), columnOf(e));
    }
  }

  private static Evaluation run(Dialect dialect, CelAbstractSyntaxTree parsed,
      Scope scope) {
    try {
      return dialect.compute(parsed, variables(scope));
    } catch (CelException e) {
      return new NotEvaluated(FailureMessages.notComputed(e));
    }
  }

  private static Map<String, Object> variables(Scope scope) {
    if (scope.readsForm()) {
      return scope.row() == null
          ? Map.of(FORM_ROOT, scope.form())
          : Map.of(FORM_ROOT, scope.form(), ROW_ROOT, scope.row());
    }
    if (scope.readsMessage()) {
      return Map.of(MESSAGE_ROOT, scope.message());
    }
    Map<String, Object> variables = new LinkedHashMap<>();
    variables.put(STEPS_ROOT, stepsOf(scope));
    variables.put(INPUT_ROOT, scope.input());
    if (scope.readsRepetition()) {
      variables.put(REPETITION_ROOT, scope.repetition());
    }
    if (scope.readsExecution()) {
      variables.put(EXECUTION_ROOT, scope.execution());
    }
    return variables;
  }

  private static Map<String, Object> stepsOf(Scope scope) {
    Map<String, Object> steps = new LinkedHashMap<>();
    scope.steps().forEach(
        (step, values) -> steps.put(step, withReadableLists(values)));
    return steps;
  }

  private static Map<String, Object> withReadableLists(
      Map<String, Object> values) {
    Map<String, Object> readable = new LinkedHashMap<>(values);
    readable.replaceAll((key, value) -> value instanceof List<?> items
        ? readable(items)
        : value);
    return readable;
  }

  /**
   * WHY: a biblioteca recusa o {@code null} do Java ao percorrer uma lista
   * ({@code filter}, {@code exists}), e a etapa que se repete deixa vazia a
   * posição de quem não respondeu.
   */
  private static List<Object> readable(List<?> items) {
    List<Object> readable = new ArrayList<>();
    for (Object item : items) {
      readable.add(item == null ? NullValue.NULL_VALUE : item);
    }
    return readable;
  }

  private static String badlyWritten(Dialect dialect,
      CelValidationException failure) {
    int column = columnOf(failure);
    return dialect == SCRIPT
        ? FailureMessages.badlyWritten(lineOf(failure), column)
        : FailureMessages.badlyWritten(column);
  }

  private static int lineOf(CelValidationException failure) {
    return failure.getErrors().get(0).getSourceLocation().getLine();
  }

  private static int columnOf(CelValidationException failure) {
    return failure.getErrors().get(0).getSourceLocation().getColumn() + 1;
  }

  /**
   * NOTE: o número sai como {@code double} também dentro de uma lista, como
   * o tamanho de cada texto em {@code nomes.map(n, size(n))}, e de um mapa,
   * como o que o script devolve.
   */
  private static Object plain(Object result) {
    if (result instanceof Number number) {
      return number.doubleValue();
    }
    if (result instanceof List<?> items) {
      List<Object> plainItems = new ArrayList<>();
      for (Object item : items) {
        plainItems.add(plainWithin(item));
      }
      return plainItems;
    }
    if (result instanceof Map<?, ?> entries) {
      Map<String, Object> plainEntries = new LinkedHashMap<>();
      entries.forEach((key, value) -> plainEntries.put(String.valueOf(key),
          plainWithin(value)));
      return plainEntries;
    }
    return result;
  }

  private static Object plainWithin(Object value) {
    return value instanceof NullValue ? null : plain(value);
  }
}
