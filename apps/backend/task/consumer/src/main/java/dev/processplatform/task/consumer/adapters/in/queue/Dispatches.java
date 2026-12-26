package dev.processplatform.task.consumer.adapters.in.queue;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.process.graph.domain.model.FieldCheck;
import dev.processplatform.process.graph.domain.model.FileRules;
import dev.processplatform.task.core.domain.model.ActivationId;
import dev.processplatform.task.core.domain.model.BoardId;
import dev.processplatform.task.core.domain.model.CardId;
import dev.processplatform.task.core.domain.model.PersonId;
import dev.processplatform.task.core.domain.model.ProcessRef;
import dev.processplatform.task.core.domain.model.RoleId;
import dev.processplatform.task.core.domain.model.RunId;
import dev.processplatform.task.core.domain.model.TaskAssignee;
import dev.processplatform.task.core.domain.model.TaskCandidates;
import dev.processplatform.task.core.domain.model.TaskDispatch;
import dev.processplatform.task.core.domain.model.TaskForm;
import dev.processplatform.task.core.domain.model.TaskForm.ExceptionOption;
import dev.processplatform.task.core.domain.model.TaskForm.FieldType;
import dev.processplatform.task.core.domain.model.TaskForm.FormField;
import dev.processplatform.task.core.domain.model.TaskForm.ItemType;
import dev.processplatform.task.core.domain.model.TaskForm.Option;
import dev.processplatform.task.core.domain.model.TaskForm.Resolution;
import dev.processplatform.task.core.domain.model.TaskForm.StepKind;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.TaskPresentation;
import dev.processplatform.task.core.domain.model.TaskPriority;

/**
 * O corpo do {@code task.dispatched.v1} no pedido de abertura da tarefa, com
 * o formulário que o esquema traz achatado no corpo.
 *
 * <p>
 * NOTE: a mensagem sem {@code initialValues} (anterior a eles) abre o
 * formulário vazio; sem {@code candidates} nem {@code assignee}, a tarefa é de
 * qualquer membro com a permissão (com {@code candidates} vazio, é de ninguém,
 * {@link DispatchCandidates}); sem {@code dueAt}, ela não vence; sem
 * {@code description}, ela não tem descrição; sem {@code subject},
 * {@code instructions} e {@code expectedResult}, ela se apresenta só pelo
 * nome da etapa; sem {@code priority}, ela abre com a prioridade padrão. O
 * responsável do cartão chega já como a pessoa dele, resolvida pelo
 * {@code run}.
 */
final class Dispatches {

  private Dispatches() {
  }

  static TaskDispatch of(InboxMessage message) {
    JsonNode body = message.body();
    return new TaskDispatch(message.workspace(),
        new TaskId(message.text("taskId")), new RunId(message.text("runId")),
        new ActivationId(message.text("activationId")),
        new CardId(message.text("cardId")),
        new BoardId(message.text("boardId")),
        new ProcessRef(message.text("processId"),
            Math.toIntExact(MessageValues.whole(body, "processVersion"))),
        message.text("step"), message.text("stepName"), formOf(body),
        candidatesOf(body), dueOf(body.path("dueAt")),
        priorityOf(body), ProcessDataBodies.of(body));
  }

  private static TaskPriority priorityOf(JsonNode body) {
    if (!body.hasNonNull("priority")) {
      return TaskPriority.DEFAULT;
    }
    return new TaskPriority(
        Math.toIntExact(MessageValues.whole(body, "priority")));
  }

  private static TaskCandidates candidatesOf(JsonNode body) {
    return DispatchCandidates.in(body)
        .orElseGet(() -> TaskCandidates.of(assigneeOf(body.path("assignee"))));
  }

  private static TaskAssignee assigneeOf(JsonNode assignee) {
    if (assignee.isMissingNode() || assignee.isNull()) {
      return TaskAssignee.anyone();
    }
    String id = MessageValues.text(assignee, "id");
    return switch (MessageValues.text(assignee, "kind")) {
      case "person" -> TaskAssignee.person(new PersonId(id));
      case "role" -> TaskAssignee.role(new RoleId(id));
      default -> throw new IllegalArgumentException(
          "tipo de responsável desconhecido: " + assignee.path("kind"));
    };
  }

  private static Optional<Instant> dueOf(JsonNode due) {
    if (due.isMissingNode() || due.isNull()) {
      return Optional.empty();
    }
    try {
      return Optional.of(Instant.parse(due.asText()));
    } catch (DateTimeParseException malformed) {
      throw new IllegalArgumentException(
          "a mensagem traz um dueAt que não é um instante: " + due, malformed);
    }
  }

  private static TaskForm formOf(JsonNode body) {
    return new TaskForm(
        MessageValues.named(StepKind.values(), StepKind::value,
            MessageValues.text(body, "nodeKind")),
        MessageValues.named(Resolution.values(), Resolution::value,
            MessageValues.text(body, "resolution")),
        options(body.path("choices")), exceptions(body.path("exceptions")),
        fields(body.path("fields")), initials(body.path("initialValues")),
        itemOf(body.path("item")), descriptionOf(body.path("description")),
        new TaskPresentation(optionalText(body, "subject"),
            optionalText(body, "instructions"),
            optionalText(body, "expectedResult")),
        DispatchedInstance.of(body.path("repetition")));
  }

  /** O texto que explica a tarefa; sem ele, a tarefa não tem descrição. */
  private static Optional<String> descriptionOf(JsonNode description) {
    if (description.isMissingNode() || description.isNull()) {
      return Optional.empty();
    }
    return Optional.of(description.asText());
  }

  /**
   * O valor inicial é texto, marca ou lista de textos, como o esquema aceita.
   */
  private static Map<String, Object> initials(JsonNode listed) {
    Map<String, Object> initials = new LinkedHashMap<>();
    for (Map.Entry<String, JsonNode> entry : listed.properties()) {
      initials.put(entry.getKey(), initialOf(entry.getValue()));
    }
    return initials;
  }

  private static Object initialOf(JsonNode value) {
    if (value.isBoolean()) {
      return value.booleanValue();
    }
    if (value.isArray()) {
      return choicesOf(value);
    }
    return value.asText();
  }

  /** NOTE: a exceção sem {@code interrupting} é interruptiva, como no desenho. */
  private static List<ExceptionOption> exceptions(JsonNode listed) {
    List<ExceptionOption> exceptions = new ArrayList<>();
    for (JsonNode exception : listed) {
      exceptions.add(new ExceptionOption(MessageValues.text(exception, "id"),
          MessageValues.text(exception, "name"),
          exception.path("interrupting").asBoolean(true)));
    }
    return exceptions;
  }

  private static List<Option> options(JsonNode listed) {
    List<Option> options = new ArrayList<>();
    for (JsonNode option : listed) {
      options.add(new Option(MessageValues.text(option, "id"),
          MessageValues.text(option, "name")));
    }
    return options;
  }

  /** Os campos da etapa ou, no grupo, os subcampos dele. */
  private static List<FormField> fields(JsonNode listed) {
    List<FormField> fields = new ArrayList<>();
    for (JsonNode field : listed) {
      fields.add(new FormField(MessageValues.text(field, "id"),
          field.path("label").asText(""),
          MessageValues.named(FieldType.values(), FieldType::value,
              MessageValues.text(field, "type")),
          field.path("required").asBoolean(false),
          choicesOf(field.path("options")), itemTypeOf(field),
          optionalText(field, "key"), optionalText(field, "visibleWhen"),
          fields(field.path("fields")), fileRulesOf(field), checkOf(field)));
    }
    return fields;
  }

  private static Optional<FileRules> fileRulesOf(JsonNode field) {
    if (!field.hasNonNull("file")) {
      return Optional.empty();
    }
    JsonNode file = field.path("file");
    return Optional.of(new FileRules(choicesOf(file.path("types")),
        Math.toIntExact(MessageValues.whole(file, "maxBytes"))));
  }

  private static Optional<FieldCheck> checkOf(JsonNode field) {
    if (!field.hasNonNull("check")) {
      return Optional.empty();
    }
    JsonNode check = field.path("check");
    return Optional.of(new FieldCheck(
        MessageValues.text(check, "connectionId"),
        MessageValues.text(check, "path"), MessageValues.text(check, "message"),
        optionalText(check, "whenUnavailable").orElse(null)));
  }

  /** O item do "para cada"; sem ele, a tarefa não é de um item. */
  private static Optional<TaskForm.Item> itemOf(JsonNode item) {
    if (item.isMissingNode() || item.isNull()) {
      return Optional.empty();
    }
    JsonNode value = item.path("value");
    Object read = value.isNumber() ? value.numberValue() : value.asText();
    return Optional.of(new TaskForm.Item(
        Math.toIntExact(MessageValues.whole(item, "index")), read));
  }

  private static Optional<String> optionalText(JsonNode node, String field) {
    if (!node.hasNonNull(field)) {
      return Optional.empty();
    }
    return Optional.of(MessageValues.text(node, field));
  }

  private static Optional<ItemType> itemTypeOf(JsonNode field) {
    if (!field.hasNonNull("itemType")) {
      return Optional.empty();
    }
    return Optional.of(MessageValues.named(ItemType.values(),
        ItemType::value, MessageValues.text(field, "itemType")));
  }

  private static List<String> choicesOf(JsonNode listed) {
    List<String> choices = new ArrayList<>();
    for (JsonNode choice : listed) {
      choices.add(choice.asText());
    }
    return choices;
  }
}
