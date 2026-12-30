package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/** As células dos grupos num pedido, antes de ele ser gravado. */
public final class GroupCells {

  private GroupCells() {
  }

  /**
   * Os mesmos valores, pelo id do campo, sem as células que a regra de
   * exibição oculta em cada linha; o que não tem a forma de linhas segue como
   * está, para ser recusado.
   */
  public static Map<String, Object> withoutHidden(List<StepField> fields,
      Map<String, Object> values, ExpressionEngine expressions) {
    FormVisibility.View view = FormVisibility.read(fields, values,
        expressions);
    Map<String, Object> kept = new LinkedHashMap<>(values);
    for (StepField field : view.fields()) {
      if (field.isGroup() && values.get(field.id()) instanceof List<?> rows) {
        kept.put(field.id(), shownRows(field, rows, view.rowsOf(field)));
      }
    }
    return kept;
  }

  private static List<Object> shownRows(StepField group, List<?> rows,
      RowRules rules) {
    List<Object> kept = new ArrayList<>();
    for (Object row : rows) {
      kept.add(row instanceof Map<?, ?> cells
          ? shownCells(group, cells, rules)
          : row);
    }
    return kept;
  }

  private static Map<Object, Object> shownCells(StepField group,
      Map<?, ?> cells, RowRules rules) {
    Set<String> hidden = new LinkedHashSet<>();
    group.subfields().forEach(subfield -> hidden.add(subfield.id()));
    rules.shown(group.subfields(), cells)
        .forEach(subfield -> hidden.remove(subfield.id()));
    Map<Object, Object> kept = new LinkedHashMap<>(cells);
    hidden.forEach(kept::remove);
    return kept;
  }
}
