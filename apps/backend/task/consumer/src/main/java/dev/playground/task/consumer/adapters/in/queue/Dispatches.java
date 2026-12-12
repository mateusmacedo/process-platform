package dev.playground.task.consumer.adapters.in.queue;

import com.fasterxml.jackson.databind.JsonNode;
import dev.playground.task.core.domain.model.ActivationId;
import dev.playground.task.core.domain.model.BoardId;
import dev.playground.task.core.domain.model.CardId;
import dev.playground.task.core.domain.model.PersonId;
import dev.playground.task.core.domain.model.ProcessRef;
import dev.playground.task.core.domain.model.RoleId;
import dev.playground.task.core.domain.model.RunId;
import dev.playground.task.core.domain.model.TaskAssignee;
import dev.playground.task.core.domain.model.TaskDispatch;
import dev.playground.task.core.domain.model.TaskForm;
import dev.playground.task.core.domain.model.TaskForm.ExceptionOption;
import dev.playground.task.core.domain.model.TaskForm.FieldType;
import dev.playground.task.core.domain.model.TaskForm.FormField;
import dev.playground.task.core.domain.model.TaskForm.Option;
import dev.playground.task.core.domain.model.TaskForm.Resolution;
import dev.playground.task.core.domain.model.TaskForm.StepKind;
import dev.playground.task.core.domain.model.TaskId;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * O corpo do {@code task.dispatched.v1} no pedido de abertura da tarefa, com
 * o formulário que o esquema traz achatado no corpo.
 *
 * <p>
 * NOTE: a mensagem sem {@code initialValues} (anterior a eles) abre o
 * formulário vazio; sem {@code assignee}, a tarefa é de qualquer membro com a
 * permissão; sem {@code dueAt}, ela não vence. O responsável do cartão chega
 * já como a pessoa dele, resolvida pelo {@code run}.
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
        assigneeOf(body.path("assignee")), dueOf(body.path("dueAt")));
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
        fields(body.path("fields")), initials(body.path("initialValues")));
  }

  /** O valor inicial é texto ou marca, como o esquema aceita. */
  private static Map<String, Object> initials(JsonNode listed) {
    Map<String, Object> initials = new LinkedHashMap<>();
    for (Map.Entry<String, JsonNode> entry : listed.properties()) {
      JsonNode value = entry.getValue();
      initials.put(entry.getKey(),
          value.isBoolean() ? value.booleanValue() : value.asText());
    }
    return initials;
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

  private static List<FormField> fields(JsonNode listed) {
    List<FormField> fields = new ArrayList<>();
    for (JsonNode field : listed) {
      fields.add(new FormField(MessageValues.text(field, "id"),
          field.path("label").asText(""),
          MessageValues.named(FieldType.values(), FieldType::value,
              MessageValues.text(field, "type")),
          field.path("required").asBoolean(false),
          choicesOf(field.path("options"))));
    }
    return fields;
  }

  private static List<String> choicesOf(JsonNode listed) {
    List<String> choices = new ArrayList<>();
    for (JsonNode choice : listed) {
      choices.add(choice.asText());
    }
    return choices;
  }
}
