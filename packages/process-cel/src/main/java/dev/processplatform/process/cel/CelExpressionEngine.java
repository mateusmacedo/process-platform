package dev.processplatform.process.cel;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import dev.cel.common.CelAbstractSyntaxTree;
import dev.cel.common.CelException;
import dev.cel.common.CelOptions;
import dev.cel.common.CelValidationException;
import dev.cel.common.types.CelType;
import dev.cel.common.types.MapType;
import dev.cel.common.types.SimpleType;
import dev.cel.compiler.CelCompiler;
import dev.cel.compiler.CelCompilerFactory;
import dev.cel.parser.CelStandardMacro;
import dev.cel.runtime.CelRuntime;
import dev.cel.runtime.CelRuntimeFactory;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * Adaptador do {@link ExpressionEngine} com a biblioteca CEL do Java
 * ({@code dev.cel:cel}), no dialeto do ADR 0019: os grupos {@code etapas} e
 * {@code entrada}, cada inteiro escrito e cada tamanho tratados como decimal,
 * a data como texto e a lista de um campo de lista como lista (ADR 0041).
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
  private static final CelExpressionEngine DEFAULT = new CelExpressionEngine(
      CelOptions.current().build(), 0);

  /** Tamanho máximo da expressão no limite opt-in; sem limite, zero. */
  public static final int MAX_EXPRESSION_LENGTH = 500;

  private final CelCompiler compiler;
  private final CelRuntime runtime;
  private final int maxExpressionLength;

  /**
   * NOTE: sem limite de iterações, como o {@code process} e o {@code run-worker}
   * já usam. O limite é opt-in pelo construtor com {@code maxIterations}.
   */
  public CelExpressionEngine() {
    this(DEFAULT.compiler, DEFAULT.runtime, 0);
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
   */
  public CelExpressionEngine(int maxIterations) {
    this(CelOptions.current().comprehensionMaxIterations(maxIterations).build(),
        MAX_EXPRESSION_LENGTH);
  }

  private CelExpressionEngine(CelOptions options, int maxExpressionLength) {
    this(buildCompiler(options), buildRuntime(options), maxExpressionLength);
  }

  private CelExpressionEngine(CelCompiler compiler, CelRuntime runtime,
      int maxExpressionLength) {
    this.compiler = compiler;
    this.runtime = runtime;
    this.maxExpressionLength = maxExpressionLength;
  }

  private static CelCompiler buildCompiler(CelOptions options) {
    return CelCompilerFactory.standardCelCompilerBuilder().setOptions(options)
        .setStandardMacros(CelStandardMacro.STANDARD_MACROS)
        .addVar(STEPS_ROOT, DATA_GROUP).addVar(INPUT_ROOT, DATA_GROUP).build();
  }

  private static CelRuntime buildRuntime(CelOptions options) {
    return CelRuntimeFactory.standardCelRuntimeBuilder().setOptions(options)
        .build();
  }

  @Override
  public Evaluation evaluate(String expression, Scope scope) {
    if (tooLong(expression)) {
      return new NotEvaluated(FailureMessages.tooLong(maxExpressionLength));
    }
    CelAbstractSyntaxTree parsed;
    try {
      parsed = parse(expression);
    } catch (CelValidationException e) {
      return new NotEvaluated(FailureMessages.badlyWritten(columnOf(e)));
    }
    return run(parsed, scope);
  }

  @Override
  public Check check(String expression) {
    if (tooLong(expression)) {
      return new Broken(FailureMessages.tooLong(maxExpressionLength), 0);
    }
    try {
      return new Checked(DataReferences.of(parse(expression)));
    } catch (CelValidationException e) {
      int column = columnOf(e);
      return new Broken(FailureMessages.badlyWritten(column), column);
    }
  }

  private boolean tooLong(String expression) {
    return maxExpressionLength > 0 && expression.length() > maxExpressionLength;
  }

  private Evaluation run(CelAbstractSyntaxTree parsed, Scope scope) {
    try {
      CelAbstractSyntaxTree decimal = DecimalSizes
          .of(DecimalLiterals.of(parsed));
      CelAbstractSyntaxTree checked = compiler.check(decimal).getAst();
      Object result = runtime.createProgram(checked).eval(variables(scope));
      return new Evaluated(plain(result));
    } catch (CelException e) {
      return new NotEvaluated(FailureMessages.notComputed(e));
    }
  }

  private CelAbstractSyntaxTree parse(String expression)
      throws CelValidationException {
    return compiler.parse(expression).getAst();
  }

  private static Map<String, Object> variables(Scope scope) {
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
