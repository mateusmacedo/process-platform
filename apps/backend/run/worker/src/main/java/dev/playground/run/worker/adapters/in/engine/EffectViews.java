package dev.playground.run.worker.adapters.in.engine;

import dev.playground.process.graph.domain.model.RunOpenStep;
import dev.playground.process.graph.domain.model.RunStep;
import dev.playground.process.graph.domain.model.StepField;
import dev.playground.run.worker.adapters.in.engine.EffectView.ExceptionView;
import dev.playground.run.worker.adapters.in.engine.EffectView.FieldView;
import dev.playground.run.worker.adapters.in.engine.EffectView.FormView;
import dev.playground.run.worker.adapters.in.engine.EffectView.OptionView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * A etapa aberta do interpretador na forma que o workflow projeta: o
 * formulário vem da mesma projeção de etapas abertas que a simulação mostra
 * ({@code RunOpenSteps}, ADR 0039).
 */
final class EffectViews {

  private EffectViews() {
  }

  static EffectView.StepOpened opened(RunOpenStep open) {
    return new EffectView.StepOpened(open.token(), open.step(),
        nameOr(open.name(), open.step()), formOf(open));
  }

  /** O nome que a tela mostra, ou o endereço quando o nome está em branco. */
  static String nameOr(String name, String fallback) {
    if (name == null || name.isBlank()) {
      return fallback;
    }
    return name;
  }

  private static FormView formOf(RunOpenStep open) {
    List<OptionView> choices = new ArrayList<>();
    for (RunOpenStep.Choice choice : open.choices()) {
      choices.add(new OptionView(choice.id(),
          nameOr(choice.name(), choice.id())));
    }
    List<ExceptionView> exceptions = new ArrayList<>();
    for (RunStep.Boundary boundary : open.exceptions()) {
      exceptions.add(new ExceptionView(boundary.id(),
          nameOr(boundary.name(), boundary.id()), boundary.interrupting()));
    }
    List<FieldView> fields = new ArrayList<>();
    for (StepField field : open.fields()) {
      fields.add(new FieldView(field.id(), field.label(), field.type(),
          field.required(), optionsOf(field)));
    }
    return new FormView(open.kind().value(),
        open.resolution().name().toLowerCase(Locale.ROOT), choices,
        exceptions, fields, open.initialValues());
  }

  private static List<String> optionsOf(StepField field) {
    if (!StepField.CHOICE.equals(field.type()) || field.options() == null) {
      return List.of();
    }
    return field.options();
  }
}
