package dev.processplatform.run.worker.adapters.in.engine;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.stream.Stream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import dev.processplatform.process.graph.domain.model.CalendarText;
import dev.processplatform.process.graph.domain.model.Duration;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunOpenStep;
import dev.processplatform.process.graph.domain.model.RunStep;
import dev.processplatform.process.graph.domain.model.StepAssignee;
import dev.processplatform.process.graph.domain.model.StepField;
import dev.processplatform.process.graph.domain.model.TaskBrief;
import dev.processplatform.run.core.domain.model.Incident;
import dev.processplatform.run.core.domain.model.TaskAssignee;
import dev.processplatform.run.core.domain.model.TaskForm;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.AssigneeView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.CheckView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ExceptionView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.FieldView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.FileView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.FormView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ItemView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.OptionView;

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

  static final String TASK_EXPIRED = "task-expired";
  static final String CAPACITY_EXPIRED = "capacity-expired";
  static final String CHILD_FAILED = "child-failed";

  private EffectViews() {
  }

  /**
   * A etapa aberta, com o responsável resolvido pelo responsável do cartão
   * ({@code cardAssignee}, que pode faltar) e o vencimento, que falta na
   * etapa sem prazo; os candidatos do desenho vão no lugar do responsável.
   */
  static EffectView.StepOpened opened(RunOpenStep open, String cardAssignee,
      Instant dueAt) {
    return CandidateViews.offered(
        reopened(open, assigneeOf(open.assignee(), cardAssignee), dueAt),
        open.candidates(), cardAssignee);
  }

  /**
   * A etapa reaberta como ativação nova pela reatribuição (ADR 0043), com o
   * responsável escolhido já resolvido ({@code null} é a tarefa de qualquer
   * membro) e o vencimento.
   */
  static EffectView.StepOpened reopened(RunOpenStep open,
      AssigneeView assignee, Instant dueAt) {
    return new EffectView.StepOpened(open.token(), open.step(),
        nameOr(open.name(), open.step()), formOf(open), assignee,
        dueAt == null ? null : dueAt.toString());
  }

  /**
   * A tarefa aberta com o que a pessoa lê para fazê-la; a que não tem nada a
   * ler além do formulário fica como estava.
   */
  static EffectView.StepOpened briefed(EffectView.StepOpened opened,
      TaskBrief brief) {
    TaskBriefView view = TaskBriefViews.viewOf(brief, opened.form());
    if (TaskBriefView.NONE.equals(view)) {
      return opened;
    }
    return new EffectView.StepOpened(opened.activation(), opened.step(),
        opened.stepName(), opened.form().withBrief(view), opened.assignee(),
        opened.dueAt(), opened.candidates());
  }

  /**
   * O incidente da tarefa vencida (ADR 0043), na ativação dela, com o
   * formulário da etapa para o {@code confirm} e as saídas do {@code skip}.
   */
  static EffectView.IncidentOpened taskIncident(RunOpenStep open,
      String incident) {
    return new EffectView.IncidentOpened(open.token(), incident, open.step(),
        nameOr(open.name(), open.step()), TASK_EXPIRED, null, formOf(open),
        null);
  }

  /**
   * O incidente da execução filha que falhou ou foi cancelada (ADR 0043), na
   * ativação da etapa que a esperava, com um campo de texto por saída do
   * subprocesso para o {@code confirm}.
   */
  static EffectView.IncidentOpened childIncident(RunOpenStep open,
      String incident) {
    return new EffectView.IncidentOpened(open.token(), incident, open.step(),
        nameOr(open.name(), open.step()), CHILD_FAILED, null, formOf(open),
        null);
  }

  /**
   * A etapa que passou a esperar a atividade do worker Go (ADR 0044), com o
   * nome versionado escrito no bloco, o título dela, o nome da conexão e a
   * chave do efeito da tentativa.
   */
  static EffectView.ActivityStarted activityStarted(RunOpenStep open,
      String activityType, String activityTitle, String connectionName,
      String effectKey) {
    return new EffectView.ActivityStarted(open.token(), open.step(),
        nameOr(open.name(), open.step()), activityType, activityTitle,
        connectionName, effectKey);
  }

  /**
   * O incidente da atividade que falhou ou ficou com o efeito incerto
   * (ADR 0044), na ativação dela, com um campo por propriedade da saída para
   * o {@code confirm} e o motivo do worker; {@code acceptsFailure} oferece o
   * registro do efeito incerto como falha.
   */
  static EffectView.IncidentOpened activityIncident(RunOpenStep open,
      String incident, Incident.Cause cause, Incident.Detail detail,
      boolean acceptsFailure) {
    return new EffectView.IncidentOpened(open.token(), incident, open.step(),
        nameOr(open.name(), open.step()), cause.value(), null, formOf(open),
        new EffectView.DetailView(detail.code().orElse(null), detail.message()),
        acceptsFailure);
  }

  /**
   * O incidente do erro sem captura, na ficha parada onde ele saiu: não há
   * etapa para preencher, só confirmar o fim do caminho.
   */
  static EffectView.IncidentOpened unhandledErrorIncident(RunOpenStep failed,
      String incident, RunEffect.ErrorUnresolved error) {
    String message = "O erro \"" + error.errorName()
        + "\" não foi capturado.";
    return new EffectView.IncidentOpened(failed.token(), incident,
        failed.step(), nameOr(failed.name(), failed.step()),
        Incident.Cause.UNHANDLED_ERROR.value(), null, null,
        new EffectView.DetailView(error.errorCode(), message));
  }

  /**
   * O incidente do ciclo que passou do máximo de voltas, na Convergência em
   * que a volta entra: não há etapa para preencher, só mandar repetir.
   */
  static EffectView.IncidentOpened cycleIncident(RunOpenStep stopped,
      String incident, int maxPasses) {
    String name = nameOr(stopped.name(), stopped.step());
    String message = "O ciclo passou " + maxPasses + " vezes por \"" + name
        + "\" sem seguir adiante.";
    return new EffectView.IncidentOpened(stopped.token(), incident,
        stopped.step(), name, Incident.Cause.CYCLE_LIMIT.value(), null, null,
        new EffectView.DetailView(null, message));
  }

  /** A etapa que o próprio motor concluiu, sem ativação, como a decisão. */
  static EffectView.DecisionTaken resolvedByEngine(
      RunEffect.StepResolved resolved) {
    return new EffectView.DecisionTaken(null, resolved.step(),
        nameOr(resolved.name(), resolved.step()), List.of());
  }

  static EffectView.ErrorThrown errorThrown(RunEffect.ErrorThrown thrown) {
    return new EffectView.ErrorThrown(thrown.step(),
        nameOr(thrown.name(), thrown.step()), thrown.errorCode(),
        thrown.errorName(), thrown.origin().name().toLowerCase(Locale.ROOT));
  }

  static EffectView.SignalThrown signalThrown(RunEffect.SignalThrown thrown) {
    return new EffectView.SignalThrown(thrown.step(),
        nameOr(thrown.name(), thrown.step()), thrown.signalName(),
        thrown.values());
  }

  static EffectView.SignalCaught signalCaught(RunEffect.SignalCaught caught) {
    return new EffectView.SignalCaught(caught.step(),
        nameOr(caught.name(), caught.step()), caught.exception(),
        nameOr(caught.exceptionName(), caught.exception()),
        caught.signalName(), caught.interrupting());
  }

  static EffectView.EscalationThrown escalationThrown(
      RunEffect.EscalationThrown thrown) {
    return new EffectView.EscalationThrown(thrown.step(),
        nameOr(thrown.name(), thrown.step()), thrown.escalationCode(),
        thrown.escalationName(),
        thrown.origin().name().toLowerCase(Locale.ROOT));
  }

  static EffectView.EscalationCaught escalationCaught(
      RunEffect.EscalationCaught caught, boolean anyCode) {
    return new EffectView.EscalationCaught(caught.step(),
        nameOr(caught.name(), caught.step()), caught.exception(),
        nameOr(caught.exceptionName(), caught.exception()),
        caught.escalationCode(), caught.interrupting(), anyCode);
  }

  static EffectView.EscalationUnresolved escalationUnresolved(
      RunEffect.EscalationUnresolved unresolved) {
    return new EffectView.EscalationUnresolved(unresolved.step(),
        nameOr(unresolved.name(), unresolved.step()),
        unresolved.escalationCode(), unresolved.escalationName(),
        unresolved.origin().name().toLowerCase(Locale.ROOT));
  }

  static EffectView.ErrorCaught errorCaught(RunEffect.ErrorCaught caught,
      boolean anyCode) {
    return new EffectView.ErrorCaught(caught.step(),
        nameOr(caught.name(), caught.step()), caught.exception(),
        nameOr(caught.exceptionName(), caught.exception()), caught.errorCode(),
        anyCode);
  }

  /**
   * A tarefa que desfaz a etapa concluída do endereço dado (ADR 0043): só
   * concluir, sem campos, com o que desfazer como descrição e quem desfaz já
   * resolvido; sem quem desfaz no desenho, vale o responsável do cartão, e o
   * cartão sem responsável deixa a tarefa de qualquer membro.
   */
  static EffectView.CompensationStarted compensationStarted(String activation,
      String step, String stepName, String undo, StepAssignee undoer,
      String cardAssignee) {
    StepAssignee chosen = undoer == null ? StepAssignee.CARD_ASSIGNEE : undoer;
    FormView form = new FormView(TaskForm.StepKind.COMPENSATION.value(),
        TaskForm.Resolution.COMPLETE.value(), List.of(), List.of(), List.of(),
        Map.of(), null, undo);
    return new EffectView.CompensationStarted(activation, step, stepName,
        form, assigneeOf(chosen, cardAssignee));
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

  /** O temporizador que espera o relógio até {@code dueAt}, sem tarefa. */
  static EffectView.TimerStarted timerStarted(RunOpenStep open,
      Instant dueAt) {
    return new EffectView.TimerStarted(open.token(), open.step(),
        nameOr(open.name(), open.step()), dueAt.toString());
  }

  /**
   * A espera por evento que espera o sinal, sem tarefa, com o evento
   * aguardado e o vencimento, que falta na espera sem prazo.
   */
  static EffectView.SignalWaitStarted signalWaitStarted(RunOpenStep open,
      Instant dueAt) {
    return new EffectView.SignalWaitStarted(open.token(), open.step(),
        nameOr(open.name(), open.step()), open.eventName(),
        dueAt == null ? null : dueAt.toString());
  }

  /**
   * O instante em que o temporizador vence: a abertura mais a duração, ou a
   * data e o horário dele ({@link CalendarText#momentOf}); {@code null} sem
   * nenhum dos dois válido.
   */
  static Instant timerDueAt(Instant openedAt, RunOpenStep.Times times) {
    if (times.duration() != null) {
      return dueAt(openedAt, times.duration());
    }
    return CalendarText.momentOf(times.until());
  }

  /** O nome que a tela mostra, ou o endereço quando o nome está em branco. */
  static String nameOr(String name, String fallback) {
    if (name == null || name.isBlank()) {
      return fallback;
    }
    return name;
  }

  static ExceptionView exceptionOf(RunStep.Boundary boundary) {
    return new ExceptionView(boundary.id(),
        nameOr(boundary.name(), boundary.id()), boundary.interrupting());
  }

  private static FormView formOf(RunOpenStep open) {
    List<OptionView> choices = new ArrayList<>();
    for (RunOpenStep.Choice choice : open.choices()) {
      choices.add(new OptionView(choice.id(),
          nameOr(choice.name(), choice.id())));
    }
    List<ExceptionView> exceptions = new ArrayList<>();
    for (RunStep.Boundary boundary : open.exceptions()) {
      exceptions.add(exceptionOf(boundary));
    }
    RunOpenStep.Item item = open.item();
    return new FormView(open.kind().value(),
        open.resolution().name().toLowerCase(Locale.ROOT), choices,
        exceptions, fieldsOf(open.fields()), open.initialValues(),
        item == null ? null : new ItemView(item.index(), item.value()), null,
        null, RepetitionViews.instanceOf(open.repetition()));
  }

  /**
   * Os campos do formulário, com a chave de cada um só quando algum tem regra
   * de exibição (ADR 0019).
   *
   * <p>
   * WHY: toda versão compilada dá chave aos campos; levá-la sempre mudaria o
   * evento do formulário sem regra e o hash da projeção que uma execução já
   * aberta pede de novo.
   */
  private static List<FieldView> fieldsOf(List<StepField> fields) {
    boolean conditional = fields.stream()
        .flatMap(field -> Stream.concat(Stream.of(field),
            field.subfields().stream()))
        .anyMatch(StepField::hasVisibilityRule);
    return fieldsOf(fields, conditional);
  }

  private static List<FieldView> fieldsOf(List<StepField> fields,
      boolean conditional) {
    List<FieldView> views = new ArrayList<>();
    for (StepField field : fields) {
      views.add(new FieldView(field.id(), field.label(), field.type(),
          field.required(), optionsOf(field), field.itemType(),
          conditional ? field.key() : null, field.visibleWhen(),
          fieldsOf(field.subfields(), conditional), fileOf(field),
          checkOf(field)));
    }
    return views;
  }

  private static CheckView checkOf(StepField field) {
    if (!field.hasCheck()) {
      return null;
    }
    return new CheckView(field.check().connectionId(), field.check().path(),
        field.check().message(), field.check().whenUnavailable());
  }

  private static FileView fileOf(StepField field) {
    return field.isFile()
        ? new FileView(field.file().types(), field.file().maxBytes())
        : null;
  }

  private static List<String> optionsOf(StepField field) {
    if (!StepField.CHOICE.equals(field.type()) || field.options() == null) {
      return List.of();
    }
    return field.options();
  }
}
