package dev.playground.process.adapters.out.expression;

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
import dev.playground.process.core.domain.port.out.ExpressionEngine;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.Map;

/**
 * Adaptador do {@link ExpressionEngine} com a biblioteca CEL do Java
 * ({@code dev.cel:cel}), no dialeto do ADR 0019: os grupos {@code etapas} e
 * {@code entrada}, todo inteiro escrito tratado como decimal e a data como
 * texto.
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
@ApplicationScoped
public class CelExpressionEngine implements ExpressionEngine {

  private static final CelOptions OPTIONS = CelOptions.current().build();
  private static final CelType DATA_GROUP = MapType.create(SimpleType.STRING,
      SimpleType.DYN);
  private static final CelCompiler COMPILER = CelCompilerFactory
      .standardCelCompilerBuilder().setOptions(OPTIONS)
      .setStandardMacros(CelStandardMacro.STANDARD_MACROS)
      .addVar(STEPS_ROOT, DATA_GROUP).addVar(INPUT_ROOT, DATA_GROUP).build();
  private static final CelRuntime RUNTIME = CelRuntimeFactory
      .standardCelRuntimeBuilder().setOptions(OPTIONS).build();

  @Override
  public Evaluation evaluate(String expression, Scope scope) {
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
    try {
      return new Checked(DataReferences.of(parse(expression)));
    } catch (CelValidationException e) {
      int column = columnOf(e);
      return new Broken(FailureMessages.badlyWritten(column), column);
    }
  }

  private static Evaluation run(CelAbstractSyntaxTree parsed, Scope scope) {
    try {
      CelAbstractSyntaxTree checked = COMPILER
          .check(DecimalLiterals.of(parsed)).getAst();
      Object result = RUNTIME.createProgram(checked)
          .eval(variables(scope));
      return new Evaluated(plain(result));
    } catch (CelException e) {
      return new NotEvaluated(FailureMessages.notComputed(e));
    }
  }

  private static CelAbstractSyntaxTree parse(String expression)
      throws CelValidationException {
    return COMPILER.parse(expression).getAst();
  }

  private static Map<String, Object> variables(Scope scope) {
    return Map.of(STEPS_ROOT, scope.steps(), INPUT_ROOT, scope.input());
  }

  private static int columnOf(CelValidationException failure) {
    return failure.getErrors().get(0).getSourceLocation().getColumn() + 1;
  }

  private static Object plain(Object result) {
    if (result instanceof Number number) {
      return number.doubleValue();
    }
    return result;
  }
}
