package dev.processplatform.board.adapters.in.rest;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.FieldRefusal;
import dev.processplatform.board.core.domain.model.Automation.Definition;
import dev.processplatform.board.core.domain.model.AutomationAction;
import dev.processplatform.board.core.domain.model.AutomationAction.CardSubject;
import dev.processplatform.board.core.domain.model.AutomationAction.ColumnTarget;
import dev.processplatform.board.core.domain.model.AutomationAction.LabelSource;
import dev.processplatform.board.core.domain.model.AutomationAction.PersonSource;
import dev.processplatform.board.core.domain.model.AutomationTrigger;
import dev.processplatform.board.core.domain.model.BindingKey;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.LabelId;
import dev.processplatform.board.core.domain.model.PersonId;

/**
 * A definição de uma automação no corpo do pedido e na resposta. Os campos
 * recusados saem com o nome do caminho, como {@code actions[0].target}, e o
 * erro é {@code automation_invalid} (422).
 *
 * <p>
 * NOTE: as ações são planas, com o tipo, o cartão alvo e uma referência
 * ({@code target}) que muda de sentido conforme o tipo: uma coluna, um
 * responsável ou uma etiqueta. A tabela está no guia da API.
 */
@Schema(description = "A definição de uma automação: gatilho, condição"
    + " opcional e ações em ordem")
public record AutomationBody(
    String name,
    Boolean enabled,
    TriggerBody trigger,
    String condition,
    List<ActionBody> actions) {

  private static final String TRIGGER_FIELD = "trigger";
  private static final String FIXED_KIND = "fixed";
  private static final String TARGET_SUFFIX = ".target";

  @Schema(description = "Gatilho: kind event (type e version) ou schedule"
      + " (intervalSeconds de 60 a 2678400, e sourceColumnId, a coluna cujos"
      + " cartões recebem as ações a cada disparo)")
  public record TriggerBody(String kind, String type, Integer version,
      Long intervalSeconds, String sourceColumnId) {

    static TriggerBody of(AutomationTrigger trigger) {
      if (trigger instanceof AutomationTrigger.Event(var type, var version)) {
        return new TriggerBody("event", type, version, null, null);
      }
      AutomationTrigger.Schedule schedule = (AutomationTrigger.Schedule) trigger;
      return new TriggerBody("schedule", null, null,
          schedule.interval().getSeconds(), schedule.sourceColumn().value());
    }
  }

  @Schema(description = "Uma ação: type, subject (EVENT_CARD ou"
      + " PARENT_OF_EVENT_CARD) e target conforme o tipo; em start_process,"
      + " value é a chave do vínculo do quadro")
  public record ActionBody(String type, String subject, String field,
      String value, RefBody target) {
  }

  @Schema(description = "Referência: fixed com id, done, event_card_column,"
      + " parent_assignee, parent_labels")
  public record RefBody(String kind, String id) {
  }

  Definition toDefinition() {
    List<FieldRefusal> refusals = new ArrayList<>();
    Optional<AutomationTrigger> trigger = trigger(refusals);
    List<AutomationAction> actions = new ArrayList<>();
    if (this.actions != null) {
      for (int index = 0; index < this.actions.size(); index++) {
        action(this.actions.get(index), index, refusals)
            .ifPresent(actions::add);
      }
    }
    if (!refusals.isEmpty()) {
      throw BoardError.automationInvalid("A automação tem campos inválidos.",
          refusals);
    }
    return new Definition(name == null ? "" : name,
        enabled == null || enabled, trigger.get(),
        condition == null ? Optional.empty() : Optional.of(condition),
        actions);
  }

  private Optional<AutomationTrigger> trigger(List<FieldRefusal> refusals) {
    if (trigger == null || trigger.kind() == null) {
      refusals.add(new FieldRefusal(TRIGGER_FIELD, "Escolha o gatilho."));
      return Optional.empty();
    }
    return switch (trigger.kind()) {
      case "event" -> eventTrigger(refusals);
      case "schedule" -> scheduleTrigger(refusals);
      default -> {
        refusals.add(new FieldRefusal("trigger.kind",
            "Gatilho desconhecido: " + trigger.kind() + "."));
        yield Optional.empty();
      }
    };
  }

  private Optional<AutomationTrigger> eventTrigger(
      List<FieldRefusal> refusals) {
    if (trigger.type() == null || trigger.version() == null) {
      refusals.add(new FieldRefusal(TRIGGER_FIELD, "O evento precisa de type e"
          + " version."));
      return Optional.empty();
    }
    return Optional.of(new AutomationTrigger.Event(trigger.type(),
        trigger.version()));
  }

  private Optional<AutomationTrigger> scheduleTrigger(
      List<FieldRefusal> refusals) {
    if (trigger.intervalSeconds() == null) {
      refusals.add(new FieldRefusal(TRIGGER_FIELD, "A agenda precisa de"
          + " intervalSeconds."));
    }
    if (trigger.sourceColumnId() == null
        || trigger.sourceColumnId().isBlank()) {
      refusals.add(new FieldRefusal(TRIGGER_FIELD, "Escolha a coluna de origem"
          + " da agenda."));
    }
    if (!refusals.isEmpty()) {
      return Optional.empty();
    }
    return Optional.of(new AutomationTrigger.Schedule(
        Duration.ofSeconds(trigger.intervalSeconds()),
        new ColumnId(trigger.sourceColumnId())));
  }

  private static Optional<AutomationAction> action(ActionBody body, int index,
      List<FieldRefusal> refusals) {
    String field = "actions[" + index + "]";
    if (body == null || body.type() == null) {
      refusals.add(new FieldRefusal(field + ".type", "Escolha o tipo da"
          + " ação."));
      return Optional.empty();
    }
    return switch (body.type()) {
      case "move_card" -> subject(body, field, refusals)
          .flatMap(subject -> columnTarget(body.target(), field, refusals)
              .map(column -> new AutomationAction.MoveCard(subject, column)));
      case "assign_card" -> subject(body, field, refusals)
          .flatMap(subject -> personSource(body.target(), field, refusals)
              .map(person -> new AutomationAction.AssignCard(subject, person)));
      case "add_label" -> subject(body, field, refusals)
          .flatMap(subject -> labelSource(body.target(), field, refusals)
              .map(label -> new AutomationAction.AddLabel(subject, label)));
      case "set_field" -> subject(body, field, refusals)
          .map(subject -> new AutomationAction.SetField(subject,
              body.field() == null ? "" : body.field(),
              body.value() == null ? "" : body.value()));
      case "start_process" -> bindingKey(body.value(), field, refusals)
          .map(AutomationAction.StartProcess::new);
      default -> {
        refusals.add(new FieldRefusal(field + ".type", "Tipo de ação"
            + " desconhecido: " + body.type() + "."));
        yield Optional.empty();
      }
    };
  }

  /** A chave do vínculo do início de processo; vazia ou malformada é recusada. */
  private static Optional<BindingKey> bindingKey(String value, String field,
      List<FieldRefusal> refusals) {
    try {
      return Optional.of(new BindingKey(value));
    } catch (BoardError | NullPointerException e) {
      refusals.add(new FieldRefusal(field + ".binding",
          "Escolha o vínculo do processo."));
      return Optional.empty();
    }
  }

  private static Optional<CardSubject> subject(ActionBody body, String field,
      List<FieldRefusal> refusals) {
    try {
      return Optional.of(CardSubject.valueOf(body.subject()));
    } catch (IllegalArgumentException | NullPointerException e) {
      refusals.add(new FieldRefusal(field + ".subject", "Escolha o cartão"
          + " que a ação altera."));
      return Optional.empty();
    }
  }

  private static Optional<ColumnTarget> columnTarget(RefBody target,
      String field, List<FieldRefusal> refusals) {
    String kind = kindOf(target);
    return switch (kind) {
      case FIXED_KIND -> idOf(target, field, refusals)
          .map(id -> new ColumnTarget.Fixed(new ColumnId(id)));
      case "done" -> Optional.of(new ColumnTarget.Done());
      case "event_card_column" ->
        Optional.of(new ColumnTarget.EventCardColumn());
      default -> refused(field + TARGET_SUFFIX, "Escolha a coluna de destino.",
          refusals);
    };
  }

  private static Optional<PersonSource> personSource(RefBody target,
      String field, List<FieldRefusal> refusals) {
    String kind = kindOf(target);
    return switch (kind) {
      case FIXED_KIND -> idOf(target, field, refusals)
          .map(id -> new PersonSource.Fixed(new PersonId(id)));
      case "parent_assignee" -> Optional.of(new PersonSource.ParentAssignee());
      default -> refused(field + TARGET_SUFFIX, "Escolha o responsável.",
          refusals);
    };
  }

  private static Optional<LabelSource> labelSource(RefBody target,
      String field, List<FieldRefusal> refusals) {
    String kind = kindOf(target);
    return switch (kind) {
      case FIXED_KIND -> idOf(target, field, refusals)
          .map(id -> new LabelSource.Fixed(new LabelId(id)));
      case "parent_labels" -> Optional.of(new LabelSource.ParentLabels());
      default ->
        refused(field + TARGET_SUFFIX, "Escolha a etiqueta.", refusals);
    };
  }

  private static <T> Optional<T> refused(String name, String message,
      List<FieldRefusal> refusals) {
    refusals.add(new FieldRefusal(name, message));
    return Optional.empty();
  }

  private static Optional<String> idOf(RefBody target, String field,
      List<FieldRefusal> refusals) {
    if (target.id() == null || target.id().isBlank()) {
      return refused(field + ".target.id", "Informe o id da referência.",
          refusals);
    }
    return Optional.of(target.id());
  }

  private static String kindOf(RefBody target) {
    return target == null || target.kind() == null ? "" : target.kind();
  }
}
