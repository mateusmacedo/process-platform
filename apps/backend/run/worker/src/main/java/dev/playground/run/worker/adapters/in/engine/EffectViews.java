package dev.playground.run.worker.adapters.in.engine;

import dev.playground.process.graph.domain.model.Duration;
import dev.playground.process.graph.domain.model.RunOpenStep;
import dev.playground.process.graph.domain.model.RunStep;
import dev.playground.process.graph.domain.model.StepAssignee;
import dev.playground.process.graph.domain.model.StepField;
import dev.playground.run.core.domain.model.TaskAssignee;
import dev.playground.run.worker.adapters.in.engine.EffectView.AssigneeView;
import dev.playground.run.worker.adapters.in.engine.EffectView.ExceptionView;
import dev.playground.run.worker.adapters.in.engine.EffectView.FieldView;
import dev.playground.run.worker.adapters.in.engine.EffectView.FormView;
import dev.playground.run.worker.adapters.in.engine.EffectView.ItemView;
import dev.playground.run.worker.adapters.in.engine.EffectView.OptionView;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A etapa aberta do interpretador na forma que o workflow projeta: o
 * formulário vem da mesma projeção de etapas abertas que a simulação mostra
 * ({@code RunOpenSteps}, ADR 0039), com o responsável resolvido e o
 * instante em que a etapa vence.
 */
final class EffectViews {

  private static final Map<String, ChronoUnit> UNITS = Map.of("minutes",
      ChronoUnit.MINUTES, "hours", ChronoUnit.HOURS, "days", ChronoUnit.DAYS,
      "weeks", ChronoUnit.WEEKS);

  private EffectViews() {
  }

  /**
   * A etapa aberta, com o responsável resolvido pelo responsável do cartão
   * ({@code cardAssignee}, que pode faltar) e o vencimento, que falta na
   * etapa sem prazo.
   */
  static EffectView.StepOpened opened(RunOpenStep open, String cardAssignee,
      Instant dueAt) {
    return new EffectView.StepOpened(open.token(), open.step(),
        nameOr(open.name(), open.step()), formOf(open),
        assigneeOf(open.assignee(), cardAssignee),
        dueAt == null ? null : dueAt.toString());
  }

  /**
   * O responsável da tarefa: o papel e a pessoa seguem como estão; o
   * responsável do cartão vira a pessoa dele e, no cartão sem responsável,
   * falta, como na etapa sem responsável: a tarefa é de qualquer membro com
   * a permissão.
   */
  static AssigneeView assigneeOf(StepAssignee assignee, String cardAssignee) {
    if (assignee == null) {
      return null;
    }
    return switch (assignee.kind()) {
      case ROLE -> new AssigneeView(TaskAssignee.Kind.ROLE.value(),
          assignee.id());
      case PERSON -> new AssigneeView(TaskAssignee.Kind.PERSON.value(),
          assignee.id());
      case CARD_ASSIGNEE -> cardAssignee == null
          ? null
          : new AssigneeView(TaskAssignee.Kind.PERSON.value(), cardAssignee);
    };
  }

  /**
   * O instante em que a etapa vence: a abertura mais o prazo de atendimento,
   * contado no calendário em UTC; sem prazo, {@code null}.
   *
   * <p>
   * NOTE: o prazo chega já válido ({@code RunOpenStep.Times}): quantidade
   * inteira numa unidade conhecida.
   */
  static Instant dueAt(Instant openedAt, Duration dueIn) {
    if (dueIn == null) {
      return null;
    }
    long amount = (long) dueIn.amount();
    ChronoUnit unit = UNITS.get(dueIn.unit());
    return openedAt.atOffset(ZoneOffset.UTC).plus(amount, unit).toInstant();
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
          field.required(), optionsOf(field), field.itemType()));
    }
    RunOpenStep.Item item = open.item();
    return new FormView(open.kind().value(),
        open.resolution().name().toLowerCase(Locale.ROOT), choices,
        exceptions, fields, open.initialValues(),
        item == null ? null : new ItemView(item.index(), item.value()));
  }

  private static List<String> optionsOf(StepField field) {
    if (!StepField.CHOICE.equals(field.type()) || field.options() == null) {
      return List.of();
    }
    return field.options();
  }
}
