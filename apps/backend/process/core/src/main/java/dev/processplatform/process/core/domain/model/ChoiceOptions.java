package dev.processplatform.process.core.domain.model;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

import dev.processplatform.process.graph.domain.port.out.ActivityTypes;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Names;
import dev.processplatform.process.graph.domain.model.OfferedStep;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.process.graph.domain.model.StepField;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Comparison;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Evaluated;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Scope;

/**
 * Os campos de escolha que uma expressão pode comparar, pelo caminho do dado
 * deles, e a opção citada que o campo não tem.
 */
final class ChoiceOptions {

  private static final String SEPARATOR = ".";
  private static final String MATCH = "entrada.opcao.matches(entrada.padrao)";

  private static final ChoiceOptions NONE = new ChoiceOptions(null, Map.of());

  private final ExpressionEngine engine;
  private final Map<String, ChoiceField> fields;

  private record ChoiceField(String label, List<String> options) {
  }

  private ChoiceOptions(ExpressionEngine engine,
      Map<String, ChoiceField> fields) {
    this.engine = engine;
    this.fields = fields;
  }

  static ChoiceOptions none() {
    return NONE;
  }

  /** Os campos dos blocos de um desenho, lidos em {@code etapas}. */
  static ChoiceOptions ofSteps(ExpressionEngine engine, Graph level,
      ActivityTypes activities) {
    Map<String, ChoiceField> found = new HashMap<>();
    OfferedStep.drawnResults(level, Semantics.CURRENT, activities)
        .forEach((stepKey, drawn) -> collect(found,
            ExpressionEngine.STEPS_ROOT + SEPARATOR + stepKey, drawn,
            OfferedStep.fieldKeys(drawn)));
    return new ChoiceOptions(engine, found);
  }

  /** Os campos de um formulário, lidos em {@code formulario}. */
  static ChoiceOptions ofForm(ExpressionEngine engine, List<StepField> drawn) {
    Map<String, ChoiceField> found = new HashMap<>();
    collect(found, ExpressionEngine.FORM_ROOT, drawn,
        OfferedStep.fieldKeys(drawn));
    return new ChoiceOptions(engine, found);
  }

  /**
   * Os campos que a regra de um subcampo compara: os do formulário e, em
   * {@code linha}, os subcampos do grupo dele.
   */
  static ChoiceOptions ofRow(ExpressionEngine engine, List<StepField> drawn,
      List<StepField> subfields) {
    Map<String, ChoiceField> found = new HashMap<>();
    collect(found, ExpressionEngine.FORM_ROOT, drawn,
        OfferedStep.fieldKeys(drawn));
    collect(found, ExpressionEngine.ROW_ROOT, subfields,
        OfferedStep.subfieldKeys(subfields));
    return new ChoiceOptions(engine, found);
  }

  private static void collect(Map<String, ChoiceField> found, String prefix,
      List<StepField> fields, Map<String, String> keys) {
    int position = 0;
    for (StepField field : fields) {
      position++;
      String path = prefix + SEPARATOR + keys.get(field.id());
      if (StepField.CHOICE.equals(field.type())) {
        found.put(path,
            new ChoiceField(field.nameAt(position), optionsOf(field)));
      } else if (field.isGroup()) {
        collect(found, path, field.subfields(),
            OfferedStep.subfieldKeys(field.subfields()));
      }
    }
  }

  private static List<String> optionsOf(StepField field) {
    List<String> written = field.options() == null
        ? List.of()
        : field.options();
    return written.stream().map(Names::trim)
        .filter(option -> !option.isEmpty()).toList();
  }

  /** A primeira opção citada que o campo comparado não tem. */
  Optional<String> problemIn(List<Comparison> comparisons) {
    for (Comparison comparison : comparisons) {
      ChoiceField field = fields.get(comparison.path());
      if (field == null) {
        continue;
      }
      Optional<String> missing = missingOption(comparison, field.options());
      if (missing.isPresent()) {
        return Optional.of("a condição cita a opção \"" + missing.get()
            + "\", que o campo \"" + field.label() + "\" não tem");
      }
    }
    return Optional.empty();
  }

  /**
   * Em {@code ==}, {@code !=} e {@code in}, cada texto citado é uma opção,
   * exata; nas funções de texto, basta que alguma opção satisfaça.
   */
  private Optional<String> missingOption(Comparison comparison,
      List<String> options) {
    List<String> literals = comparison.literals();
    return switch (comparison.operator()) {
      case EQUALS, NOT_EQUALS, IN -> literals.stream()
          .filter(literal -> !options.contains(literal)).findFirst();
      case STARTS_WITH -> unsatisfied(literals, options, String::startsWith);
      case ENDS_WITH -> unsatisfied(literals, options, String::endsWith);
      case CONTAINS -> unsatisfied(literals, options, String::contains);
      case MATCHES -> unsatisfied(literals, options, this::matches);
    };
  }

  private static Optional<String> unsatisfied(List<String> literals,
      List<String> options, BiPredicate<String, String> satisfies) {
    Predicate<String> noOption = literal -> options.stream()
        .noneMatch(option -> satisfies.test(option, literal));
    return literals.stream().filter(noOption).findFirst();
  }

  /**
   * WHY: o padrão é conferido pelo motor que o executa, com a opção e o padrão
   * como dados. A regex do Java aceita outra linguagem e não tem limite de
   * tempo. O padrão que o motor não calcula não casa com opção nenhuma.
   */
  private boolean matches(String option, String pattern) {
    Scope scope = new Scope(Map.of(),
        Map.of("opcao", option, "padrao", pattern));
    return engine.evaluate(MATCH, scope) instanceof Evaluated(Object value)
        && Boolean.TRUE.equals(value);
  }
}
