package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Scope;

/**
 * A regra de exibição dos subcampos numa linha de grupo: cada uma lê, em
 * {@code formulario}, os campos do topo anteriores ao grupo e, em
 * {@code linha}, os subcampos anteriores da mesma linha que aparecem.
 *
 * <p>
 * INVARIANT: é a única leitura dessa regra; a decisão da tarefa, a execução e
 * a simulação passam por ela.
 */
public final class RowRules {

  /** Sem contexto de formulário: todo subcampo aparece. */
  public static final RowRules ALL = new RowRules(Map.of(), null);

  private final Map<String, Object> form;
  private final ExpressionEngine expressions;

  private RowRules(Map<String, Object> form, ExpressionEngine expressions) {
    this.form = form;
    this.expressions = expressions;
  }

  static RowRules after(Map<String, Object> form,
      ExpressionEngine expressions) {
    return new RowRules(Map.copyOf(form), expressions);
  }

  /** Os subcampos que aparecem na linha; {@code cells} vem pelo id. */
  public List<StepField> shown(List<StepField> subfields, Map<?, ?> cells) {
    if (expressions == null) {
      return subfields;
    }
    Map<String, Object> answers = new LinkedHashMap<>();
    List<StepField> shown = new ArrayList<>();
    for (StepField subfield : subfields) {
      if (FormVisibility.isShown(subfield, Scope.ofRow(form, answers),
          expressions)) {
        shown.add(subfield);
        RunFieldValues
            .answerOf(subfield, GroupRows.answerIn(subfield, cells), ALL)
            .ifPresent(answer -> answers
                .put(RunFieldValues.keyOf(subfield), answer));
      }
    }
    return List.copyOf(shown);
  }
}
