package dev.processplatform.board.persistence;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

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
 * A definição da automação (gatilho, condição e ações) como texto JSON no item.
 *
 * <p>
 * WHY: a ordem das ações é a da tela e as referências ({@code fixed},
 * {@code done}, {@code parent_assignee}) são rótulos estáveis, para que um
 * tipo novo do núcleo não mude o que já foi gravado sem migração explícita.
 */
final class AutomationJson {

  private static final ObjectMapper JSON = JsonMapper.builder().build();
  private static final String CONDITION_KEY = "condition";
  private static final String SUBJECT_KEY = "subject";
  private static final String FIXED_KIND = "fixed";

  private AutomationJson() {
  }

  static String write(Definition definition) {
    ObjectNode root = JSON.createObjectNode();
    root.set("trigger", trigger(definition.trigger()));
    definition.condition().ifPresentOrElse(
        condition -> root.put(CONDITION_KEY, condition),
        () -> root.putNull(CONDITION_KEY));
    ArrayNode actions = root.putArray("actions");
    definition.actions().forEach(action -> actions.add(action(action)));
    try {
      return JSON.writeValueAsString(root);
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("definição de automação não serializa",
          e);
    }
  }

  static Definition read(String name, boolean enabled, String json) {
    JsonNode root = parse(json);
    List<AutomationAction> actions = new ArrayList<>();
    root.get("actions").forEach(node -> actions.add(action(node)));
    JsonNode condition = root.get(CONDITION_KEY);
    return new Definition(name, enabled, trigger(root.get("trigger")),
        condition == null || condition.isNull()
            ? Optional.empty()
            : Optional.of(condition.asText()),
        actions);
  }

  private static ObjectNode trigger(AutomationTrigger trigger) {
    ObjectNode node = JSON.createObjectNode();
    if (trigger instanceof AutomationTrigger.Event(var type, var version)) {
      node.put("kind", "event");
      node.put("type", type);
      node.put("version", version);
    } else if (trigger instanceof AutomationTrigger.Schedule schedule) {
      node.put("kind", "schedule");
      node.put("intervalSeconds", schedule.interval().getSeconds());
      node.put("sourceColumnId", schedule.sourceColumn().value());
    }
    return node;
  }

  private static AutomationTrigger trigger(JsonNode node) {
    return switch (node.get("kind").asText()) {
      case "event" -> new AutomationTrigger.Event(node.get("type").asText(),
          node.get("version").asInt());
      case "schedule" -> new AutomationTrigger.Schedule(
          Duration.ofSeconds(node.get("intervalSeconds").asLong()),
          new ColumnId(node.get("sourceColumnId").asText()));
      default -> throw corrupt("gatilho");
    };
  }

  private static ObjectNode action(AutomationAction action) {
    ObjectNode node = JSON.createObjectNode();
    switch (action) {
      case AutomationAction.MoveCard(var subject, var target) -> {
        node.put("type", "move_card");
        node.put(SUBJECT_KEY, subject.name());
        node.set("column", column(target));
      }
      case AutomationAction.AssignCard(var subject, var assignee) -> {
        node.put("type", "assign_card");
        node.put(SUBJECT_KEY, subject.name());
        node.set("person", person(assignee));
      }
      case AutomationAction.SetField(var subject, var field, var value) -> {
        node.put("type", "set_field");
        node.put(SUBJECT_KEY, subject.name());
        node.put("field", field);
        node.put("value", value);
      }
      case AutomationAction.AddLabel(var subject, var labelSource) -> {
        node.put("type", "add_label");
        node.put(SUBJECT_KEY, subject.name());
        node.set("label", label(labelSource));
      }
      case AutomationAction.StartProcess(var binding) -> {
        node.put("type", "start_process");
        node.put("binding", binding.value());
      }
    }
    return node;
  }

  private static AutomationAction action(JsonNode node) {
    return switch (node.get("type").asText()) {
      case "move_card" -> new AutomationAction.MoveCard(subject(node),
          column(node.get("column")));
      case "assign_card" -> new AutomationAction.AssignCard(subject(node),
          person(node.get("person")));
      case "set_field" -> new AutomationAction.SetField(subject(node),
          node.get("field").asText(), node.get("value").asText());
      case "add_label" -> new AutomationAction.AddLabel(subject(node),
          label(node.get("label")));
      case "start_process" -> new AutomationAction.StartProcess(
          new BindingKey(node.get("binding").asText()));
      default -> throw corrupt("ação");
    };
  }

  private static ObjectNode column(ColumnTarget target) {
    ObjectNode node = JSON.createObjectNode();
    switch (target) {
      case ColumnTarget.Fixed(var column) -> {
        node.put("kind", FIXED_KIND);
        node.put("id", column.value());
      }
      case ColumnTarget.Done done -> node.put("kind", "done");
      case ColumnTarget.EventCardColumn eventColumn ->
        node.put("kind", "event_card_column");
    }
    return node;
  }

  private static ColumnTarget column(JsonNode node) {
    return switch (node.get("kind").asText()) {
      case FIXED_KIND -> new ColumnTarget.Fixed(new ColumnId(node.get("id")
          .asText()));
      case "done" -> new ColumnTarget.Done();
      case "event_card_column" -> new ColumnTarget.EventCardColumn();
      default -> throw corrupt("coluna");
    };
  }

  private static ObjectNode person(PersonSource source) {
    ObjectNode node = JSON.createObjectNode();
    switch (source) {
      case PersonSource.Fixed(var person) -> {
        node.put("kind", FIXED_KIND);
        node.put("id", person.value());
      }
      case PersonSource.ParentAssignee parent ->
        node.put("kind", "parent_assignee");
    }
    return node;
  }

  private static PersonSource person(JsonNode node) {
    return switch (node.get("kind").asText()) {
      case FIXED_KIND -> new PersonSource.Fixed(new PersonId(node.get("id")
          .asText()));
      case "parent_assignee" -> new PersonSource.ParentAssignee();
      default -> throw corrupt("responsável");
    };
  }

  private static ObjectNode label(LabelSource source) {
    ObjectNode node = JSON.createObjectNode();
    switch (source) {
      case LabelSource.Fixed(var label) -> {
        node.put("kind", FIXED_KIND);
        node.put("id", label.value());
      }
      case LabelSource.ParentLabels parent -> node.put("kind", "parent_labels");
    }
    return node;
  }

  private static LabelSource label(JsonNode node) {
    return switch (node.get("kind").asText()) {
      case FIXED_KIND -> new LabelSource.Fixed(new LabelId(node.get("id")
          .asText()));
      case "parent_labels" -> new LabelSource.ParentLabels();
      default -> throw corrupt("etiqueta");
    };
  }

  private static CardSubject subject(JsonNode node) {
    return CardSubject.valueOf(node.get(SUBJECT_KEY).asText());
  }

  private static JsonNode parse(String json) {
    try {
      return JSON.readTree(json);
    } catch (JsonProcessingException e) {
      throw corrupt("definição");
    }
  }

  private static IllegalStateException corrupt(String what) {
    return new IllegalStateException("automação gravada com " + what
        + " desconhecido");
  }
}
