package dev.playground.board.core.domain.model;

import dev.playground.board.core.BoardError;
import dev.playground.board.core.BoardError.FieldRefusal;
import dev.playground.board.core.domain.model.Automation.Definition;
import dev.playground.board.core.domain.model.AutomationAction.ColumnTarget;
import dev.playground.board.core.domain.model.AutomationAction.LabelSource;
import dev.playground.board.core.domain.model.AutomationAction.PersonSource;
import dev.playground.board.core.domain.port.out.CardFieldsValidator;
import dev.playground.process.graph.domain.port.out.ExpressionEngine;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Confere uma definição de automação contra o quadro dela: o gatilho é
 * conhecido, a condição compila, as ações usam colunas, tipos, campos e
 * etiquetas que existem no quadro, e o nome não se repete. Devolve os campos
 * recusados, para o caso de uso responder com 422 e a lista por campo.
 *
 * <p>
 * NOTE: a condição é conferida pela porta {@link ExpressionEngine}, a mesma
 * que a execução usa, para que o que compila aqui seja o que roda depois. O
 * valor de um campo ({@code SetField}) não é conferido contra o tipo do campo
 * nesta etapa.
 */
public final class AutomationCheck {

  public static final int NAME_MAX_LENGTH = 80;
  public static final int MAX_ACTIONS = 10;
  public static final int MAX_CONDITION_LENGTH = 500;
  private static final String TRIGGER_FIELD = "trigger";
  private static final String CONDITION_FIELD = "condition";

  private final Board board;
  private final List<Column> columns;
  private final List<CardType> cardTypes;
  private final BoardBindings bindings;
  private final List<Automation> others;
  private final ExpressionEngine engine;
  private final CardFieldsValidator validator;

  public AutomationCheck(Board board, List<Column> columns,
      List<CardType> cardTypes, BoardBindings bindings,
      List<Automation> others, ExpressionEngine engine,
      CardFieldsValidator validator) {
    this.board = Objects.requireNonNull(board, "board");
    this.columns = List.copyOf(columns);
    this.cardTypes = List.copyOf(cardTypes);
    this.bindings = Objects.requireNonNull(bindings, "bindings");
    this.others = List.copyOf(others);
    this.engine = Objects.requireNonNull(engine, "engine");
    this.validator = Objects.requireNonNull(validator, "validator");
  }

  /**
   * Só a ação de início de processo pede {@code executions:start} de quem salva
   * (ADR 0047); a execução não reconfere essa permissão.
   */
  public static void requireStartGrant(WorkspaceGrants granted,
      Definition definition) {
    boolean startsProcess = definition.actions().stream()
        .anyMatch(AutomationAction.StartProcess.class::isInstance);
    if (startsProcess) {
      granted.require(BoardPermission.START_EXECUTIONS);
    }
  }

  /** Lança {@code automation_invalid} com os campos recusados, se houver. */
  public void requireValid(Definition definition, Optional<AutomationId> self) {
    List<FieldRefusal> refusals = refusals(definition, self);
    if (!refusals.isEmpty()) {
      throw BoardError.automationInvalid("A automação tem campos inválidos.",
          refusals);
    }
  }

  /** Os campos recusados, na ordem dos campos da definição; vazio se é válida. */
  public List<FieldRefusal> refusals(Definition definition,
      Optional<AutomationId> self) {
    List<FieldRefusal> refusals = new ArrayList<>();
    checkName(definition.name(), self, refusals);
    checkTrigger(definition.trigger(), refusals);
    checkCondition(definition.condition(), refusals);
    checkActions(definition.actions(), refusals);
    return refusals;
  }

  private void checkName(String name, Optional<AutomationId> self,
      List<FieldRefusal> refusals) {
    if (name.isEmpty()) {
      refusals.add(new FieldRefusal("name",
          "O nome da automação é obrigatório."));
      return;
    }
    if (name.length() > NAME_MAX_LENGTH) {
      refusals.add(new FieldRefusal("name", "O nome tem no máximo "
          + NAME_MAX_LENGTH + " caracteres."));
    }
    String key = Text.key(name);
    boolean taken = others.stream()
        .filter(other -> self.isEmpty() || !other.id().equals(self.get()))
        .anyMatch(other -> Text.key(other.definition().name()).equals(key));
    if (taken) {
      refusals.add(new FieldRefusal("name",
          "Já existe uma automação com esse nome neste quadro."));
    }
  }

  private void checkTrigger(AutomationTrigger trigger,
      List<FieldRefusal> refusals) {
    if (trigger instanceof AutomationTrigger.Event event && !event.isKnown()) {
      refusals.add(new FieldRefusal(TRIGGER_FIELD, "Gatilho desconhecido: "
          + event.type() + ".v" + event.version() + "."));
    }
    if (trigger instanceof AutomationTrigger.Schedule schedule) {
      checkSchedule(schedule, refusals);
    }
  }

  private void checkSchedule(AutomationTrigger.Schedule schedule,
      List<FieldRefusal> refusals) {
    if (!schedule.isAllowed()) {
      refusals.add(new FieldRefusal(TRIGGER_FIELD, "A agenda precisa de um"
          + " intervalo de 1 minuto a 31 dias."));
    }
    if (!columnExists(schedule.sourceColumn().value())) {
      refusals
          .add(new FieldRefusal(TRIGGER_FIELD, "A coluna de origem da agenda"
              + " não existe neste quadro."));
    }
  }

  private void checkCondition(Optional<String> condition,
      List<FieldRefusal> refusals) {
    if (condition.isEmpty()) {
      return;
    }
    String expression = condition.get();
    if (expression.isBlank()) {
      refusals.add(new FieldRefusal(CONDITION_FIELD, "A condição está vazia;"
          + " deixe-a ausente para a automação valer sempre."));
      return;
    }
    if (expression.length() > MAX_CONDITION_LENGTH) {
      refusals.add(new FieldRefusal(CONDITION_FIELD, "A condição tem no máximo "
          + MAX_CONDITION_LENGTH + " caracteres."));
      return;
    }
    if (engine.check(expression) instanceof ExpressionEngine.Broken broken) {
      refusals.add(new FieldRefusal(CONDITION_FIELD, "A condição não compila: "
          + broken.message()));
    }
  }

  private void checkActions(List<AutomationAction> actions,
      List<FieldRefusal> refusals) {
    if (actions.isEmpty()) {
      refusals.add(new FieldRefusal("actions",
          "Escolha pelo menos uma ação."));
      return;
    }
    if (actions.size() > MAX_ACTIONS) {
      refusals.add(new FieldRefusal("actions", "A automação tem no máximo "
          + MAX_ACTIONS + " ações."));
    }
    for (int index = 0; index < actions.size(); index++) {
      String field = "actions[" + index + "]";
      String problem = problemWith(actions.get(index));
      if (problem != null) {
        refusals.add(new FieldRefusal(field, problem));
      }
    }
  }

  /** O vínculo tem de estar publicado no quadro: só a versão atual conta. */
  private String problemWithBinding(BindingKey key) {
    if (bindings.find(key).isEmpty()) {
      return "O quadro não tem o vínculo " + key.value() + ".";
    }
    return null;
  }

  private String problemWith(AutomationAction action) {
    return switch (action) {
      case AutomationAction.MoveCard move -> problemWithColumn(move.column());
      case AutomationAction.AssignCard assign -> problemWithPerson();
      case AutomationAction.SetField set -> problemWithSetField(set);
      case AutomationAction.AddLabel add -> problemWithLabel(add.label());
      case AutomationAction.StartProcess(var binding) ->
        problemWithBinding(binding);
    };
  }

  private String problemWithColumn(ColumnTarget target) {
    return switch (target) {
      case ColumnTarget.Fixed(var column) -> columnExists(column.value())
          ? null
          : "A coluna escolhida não existe neste quadro.";
      case ColumnTarget.Done done -> board.doneColumn().isEmpty()
          ? "O quadro não tem coluna de conclusão."
          : null;
      case ColumnTarget.EventCardColumn eventColumn -> null;
    };
  }

  private static String problemWithPerson() {
    return null;
  }

  /**
   * O campo tem de existir em algum tipo do quadro, e o valor literal tem de
   * servir a pelo menos um desses tipos. Quem não tem o campo não entra na
   * conta: na execução, o cartão desse tipo falha com o motivo.
   */
  private String problemWithSetField(AutomationAction.SetField set) {
    String nameProblem = problemWithField(set.field());
    if (nameProblem != null) {
      return nameProblem;
    }
    boolean serves = cardTypes.stream()
        .filter(type -> type.fields().find(set.field()).isPresent())
        .anyMatch(type -> servesField(type.fields(), set));
    return serves
        ? null
        : "O valor não serve ao campo " + set.field()
            + " em nenhum tipo de cartão deste quadro.";
  }

  private boolean servesField(CardFields fields,
      AutomationAction.SetField set) {
    CardField field = fields.find(set.field()).orElseThrow();
    return SetFieldLiteral.valueFor(field, set.value())
        .map(value -> validator.refusals(fields, Map.of(field.name(), value))
            .stream()
            .noneMatch(refusal -> refusal.name().equals(field.name())))
        .orElse(false);
  }

  private String problemWithField(String field) {
    if (field.isBlank()) {
      return "Escolha o campo que a ação altera.";
    }
    boolean declared = cardTypes.stream()
        .anyMatch(type -> type.fields().find(field).isPresent());
    return declared
        ? null
        : "Nenhum tipo de cartão deste quadro tem o campo " + field + ".";
  }

  private String problemWithLabel(LabelSource source) {
    return switch (source) {
      case LabelSource.Fixed(var label) -> board.labels().has(label)
          ? null
          : "A etiqueta escolhida não existe neste quadro.";
      case LabelSource.ParentLabels parent -> null;
    };
  }

  private boolean columnExists(String columnId) {
    return columns.stream().anyMatch(column -> column.id().value()
        .equals(columnId));
  }
}
