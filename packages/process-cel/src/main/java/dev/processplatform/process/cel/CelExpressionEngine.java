package dev.processplatform.process.cel;

import java.util.ArrayList;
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
import dev.cel.compiler.CelCompiler;
import dev.cel.compiler.CelCompilerBuilder;
import dev.cel.compiler.CelCompilerFactory;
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
 * valor de uma chave de correlação, só a {@code mensagem}.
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
  private static final Dialect UNLIMITED = Dialect.of(
      CelOptions.current().build(), 0, DATA_ROOTS);
  private static final Dialect UNLIMITED_MESSAGE = Dialect.of(
      CelOptions.current().build(), 0, MESSAGE_ROOTS);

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

  /** Tamanho máximo da expressão no limite opt-in; sem limite, zero. */
  public static final int MAX_EXPRESSION_LENGTH = 500;

  private final Dialect data;
  private final Dialect message;

  /**
   * O que uma expressão pode ler e até onde ela vai: {@code maxLength} zero
   * não limita o tamanho, e {@code formRule} é o dialeto da regra que mostra um
   * campo, com menos funções e as voltas contadas por fora da biblioteca.
   */
  private record Dialect(CelCompiler compiler, CelRuntime runtime,
      int maxLength, boolean formRule) {

    static Dialect of(CelOptions options, int maxLength,
        List<String> roots) {
      return of(options, maxLength, roots, false);
    }

    static Dialect ofFormRule(CelOptions options, int maxLength) {
      return of(options, maxLength, List.of(FORM_ROOT), true);
    }

    private static Dialect of(CelOptions options, int maxLength,
        List<String> roots, boolean formRule) {
      CelCompilerBuilder compiler = CelCompilerFactory
          .standardCelCompilerBuilder().setOptions(options)
          .setStandardMacros(CelStandardMacro.STANDARD_MACROS);
      for (String root : roots) {
        compiler.addVar(root, DATA_GROUP);
      }
      CelRuntime runtime = CelRuntimeFactory.standardCelRuntimeBuilder()
          .setOptions(options).build();
      return new Dialect(compiler.build(), runtime, maxLength, formRule);
    }

    boolean refusesLengthOf(String expression) {
      return maxLength > 0 && expression.length() > maxLength;
    }

    CelAbstractSyntaxTree parse(String expression)
        throws CelValidationException {
      return compiler.parse(expression).getAst();
    }

    Optional<String> refusedIn(CelAbstractSyntaxTree parsed) {
      return formRule
          ? FormRuleFunctions.refusedIn(parsed)
          : Optional.empty();
    }

    Evaluation compute(CelAbstractSyntaxTree parsed,
        Map<String, Object> variables) throws CelException {
      CelAbstractSyntaxTree decimal = DecimalSizes
          .of(DecimalLiterals.of(parsed));
      CelAbstractSyntaxTree checked = compiler.check(decimal).getAst();
      CelRuntime.Program program = runtime.createProgram(checked);
      if (!formRule) {
        return new Evaluated(plain(program.eval(variables)));
      }
      LoopCount loops = LoopCount.of(checked);
      Object result = program.trace(variables, loops);
      return loops.passed(MAX_FORM_RULE_ITERATIONS)
          ? new NotEvaluated(FailureMessages.ITERATION_LIMIT)
          : new Evaluated(plain(result));
    }
  }

  /**
   * NOTE: sem limite de iterações, como o {@code process} e o {@code run-worker}
   * já usam. O limite é opt-in pelo construtor com {@code maxIterations}.
   */
  public CelExpressionEngine() {
    this(UNLIMITED, UNLIMITED_MESSAGE);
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
        limited(maxIterations, MESSAGE_ROOTS));
  }

  private CelExpressionEngine(Dialect data, Dialect message) {
    this.data = data;
    this.message = message;
  }

  private static Dialect limited(int maxIterations, List<String> roots) {
    return Dialect.of(
        CelOptions.current().comprehensionMaxIterations(maxIterations).build(),
        MAX_EXPRESSION_LENGTH, roots);
  }

  @Override
  public Evaluation evaluate(String expression, Scope scope) {
    Dialect dialect = dialectOf(scope);
    if (dialect.refusesLengthOf(expression)) {
      return new NotEvaluated(FailureMessages.tooLong(dialect.maxLength()));
    }
    CelAbstractSyntaxTree parsed;
    try {
      parsed = dialect.parse(expression);
    } catch (CelValidationException e) {
      return new NotEvaluated(FailureMessages.badlyWritten(columnOf(e)));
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
    return scope.readsMessage() ? message : data;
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
      return new Checked(DataReferences.of(parsed));
    } catch (CelValidationException e) {
      int column = columnOf(e);
      return new Broken(FailureMessages.badlyWritten(column), column);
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
      return Map.of(FORM_ROOT, scope.form());
    }
    if (scope.readsMessage()) {
      return Map.of(MESSAGE_ROOT, scope.message());
    }
    return Map.of(STEPS_ROOT, scope.steps(), INPUT_ROOT, scope.input());
  }

  private static int columnOf(CelValidationException failure) {
    return failure.getErrors().get(0).getSourceLocation().getColumn() + 1;
  }

  /**
   * NOTE: o número sai como {@code double} também dentro de uma lista, como
   * o tamanho de cada texto em {@code nomes.map(n, size(n))}.
   */
  private static Object plain(Object result) {
    if (result instanceof Number number) {
      return number.doubleValue();
    }
    if (result instanceof List<?> items) {
      List<Object> plainItems = new ArrayList<>();
      for (Object item : items) {
        plainItems.add(plain(item));
      }
      return plainItems;
    }
    return result;
  }
}
