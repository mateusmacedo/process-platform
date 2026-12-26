package dev.processplatform.process.document;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.process.graph.domain.model.Assignee;
import dev.processplatform.process.graph.domain.model.Branch;
import dev.processplatform.process.graph.domain.model.CalledProcess;
import dev.processplatform.process.graph.domain.model.Candidate;
import dev.processplatform.process.graph.domain.model.DataMapping;
import dev.processplatform.process.graph.domain.model.Duration;
import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.EventInput;
import dev.processplatform.process.graph.domain.model.EventOutput;
import dev.processplatform.process.graph.domain.model.FieldCheck;
import dev.processplatform.process.graph.domain.model.FileRules;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Repetition;
import dev.processplatform.process.graph.domain.model.Schedule;
import dev.processplatform.process.graph.domain.model.StepField;

/**
 * Escreve o valor de um campo de configuração do nó no formato do documento
 * do painel, por cima do valor de origem: as chaves que o modelo não conhece
 * ficam como estavam.
 */
final class DocumentValueWriter {

  private static final String LAST_DAY_OF_MONTH = "last";
  private static final String SUBFIELDS = "fields";
  private static final String CHECK_KEY = "check";
  private static final String DEFINITION_ID = "definitionId";
  private static final String EXPRESSION = "expression";

  private DocumentValueWriter() {
  }

  /** {@code source} é o valor gravado antes, ou {@code null}. */
  static JsonNode write(Object value, JsonNode source) {
    return switch (value) {
      case String text -> DocumentWriter.JSON.textNode(text);
      case Boolean flag -> DocumentWriter.JSON.booleanNode(flag);
      case Double amount -> number(amount);
      case Duration duration -> duration(duration, source);
      case Schedule schedule -> schedule(schedule, source);
      case CalledProcess called -> called(called, source);
      case Assignee assignee -> assignee(assignee, source);
      case Graph inner -> level(inner, source);
      case Repetition repetition ->
        RepetitionDocument.write(repetition, source);
      case List<?> items -> list(items, source);
      default -> throw new IllegalArgumentException(
          "valor sem formato no documento: " + value.getClass().getName());
    };
  }

  private static ObjectNode duration(Duration duration, JsonNode source) {
    ObjectNode written = DocumentWriter.copyOf(source);
    written.set("amount", number(duration.amount()));
    written.put("unit", duration.unit());
    return written;
  }

  private static ObjectNode schedule(Schedule schedule, JsonNode source) {
    ObjectNode written = DocumentWriter.copyOf(source);
    DocumentWriter.putOrRemove(written, "recurrence", schedule.recurrence());
    DocumentWriter.putOrRemove(written, "time", schedule.time());
    DocumentWriter.putOrRemove(written, "date", schedule.date());
    putNumberOrRemove(written, "weekday", schedule.weekday());
    if (schedule.lastDayOfMonth()) {
      written.put("monthDay", LAST_DAY_OF_MONTH);
    } else {
      putNumberOrRemove(written, "monthDay", schedule.monthDay());
    }
    return written;
  }

  private static ObjectNode called(CalledProcess called, JsonNode source) {
    ObjectNode written = DocumentWriter.copyOf(source);
    written.put(DEFINITION_ID, called.definitionId());
    written.put("name", called.name());
    written.put("version", called.version());
    return written;
  }

  private static ObjectNode assignee(Assignee assignee, JsonNode source) {
    ObjectNode written = DocumentWriter.copyOf(source);
    written.put("kind", assignee.kind());
    DocumentWriter.putOrRemove(written, "id", assignee.id());
    return written;
  }

  private static ObjectNode level(Graph inner, JsonNode source) {
    ObjectNode written = DocumentWriter.copyOf(source);
    DocumentWriter.writeLevel(inner, written);
    return written;
  }

  private static ArrayNode list(List<?> items, JsonNode source) {
    Map<String, JsonNode> old = DocumentWriter.byId(source);
    ArrayNode written = DocumentWriter.JSON.arrayNode();
    for (Object item : items) {
      written.add(item(item, old, source));
    }
    return written;
  }

  private static JsonNode item(Object item, Map<String, JsonNode> old,
      JsonNode source) {
    return switch (item) {
      case Branch branch -> branch(branch, old.get(branch.id()));
      case StepField field -> stepField(field, old.get(field.id()));
      case DataMapping mapping -> mapping(mapping, old.get(mapping.id()));
      case EventDefinition definition -> DeclarationWriter
          .eventDefinition(definition, old.get(definition.id()));
      case EventInput input -> eventInput(input,
          ofDefinition(source, input.definitionId()));
      case EventOutput output -> eventOutput(output,
          ofDefinition(source, output.definitionId()));
      case Candidate candidate -> candidate(candidate,
          ofCandidate(source, candidate));
      default -> DocumentWriter.JSON.textNode((String) item);
    };
  }

  /** O item gravado antes para a mesma definição, ou {@code null}. */
  private static JsonNode ofDefinition(JsonNode items, String definitionId) {
    if (items == null || !items.isArray()) {
      return null;
    }
    for (JsonNode item : items) {
      if (definitionId.equals(item.path(DEFINITION_ID).asText(null))) {
        return item;
      }
    }
    return null;
  }

  /** O item gravado antes para o mesmo candidato, ou {@code null}. */
  private static JsonNode ofCandidate(JsonNode items, Candidate candidate) {
    if (items == null || !items.isArray()) {
      return null;
    }
    for (JsonNode item : items) {
      if (candidate.equals(new Candidate(item.path("kind").asText(""),
          item.path("id").asText(null), item.path(EXPRESSION).asText(null),
          item.path("sameUnitAs").asText(null)))) {
        return item;
      }
    }
    return null;
  }

  private static ObjectNode candidate(Candidate candidate, JsonNode source) {
    ObjectNode written = DocumentWriter.copyOf(source);
    written.put("kind", candidate.kind());
    DocumentWriter.putOrRemove(written, "id", candidate.id());
    DocumentWriter.putOrRemove(written, EXPRESSION, candidate.expression());
    DocumentWriter.putOrRemove(written, "sameUnitAs", candidate.sameUnitAs());
    return written;
  }

  private static ObjectNode eventInput(EventInput input, JsonNode source) {
    ObjectNode written = DocumentWriter.copyOf(source);
    written.put(DEFINITION_ID, input.definitionId());
    written.set("mappings", list(input.mappings(), written.get("mappings")));
    return written;
  }

  private static ObjectNode eventOutput(EventOutput output, JsonNode source) {
    ObjectNode written = DocumentWriter.copyOf(source);
    written.put(DEFINITION_ID, output.definitionId());
    written.put("key", output.key());
    return written;
  }

  private static ObjectNode branch(Branch branch, JsonNode source) {
    ObjectNode written = DocumentWriter.copyOf(source);
    written.put("id", branch.id());
    written.put("label", branch.label());
    DocumentWriter.putOrRemove(written, "condition", branch.condition());
    DocumentWriter.putOrRemove(written, "description", branch.description());
    return written;
  }

  private static ObjectNode stepField(StepField field, JsonNode source) {
    ObjectNode written = DocumentWriter.copyOf(source);
    written.put("id", field.id());
    written.put("label", field.label());
    written.put("type", field.type());
    written.put("required", field.required());
    if (field.options() == null) {
      written.remove("options");
    } else {
      written.set("options", list(field.options(), null));
    }
    DocumentWriter.putOrRemove(written, "key", field.key());
    DocumentWriter.putOrRemove(written, "initial", field.initial());
    DocumentWriter.putOrRemove(written, "itemType", field.itemType());
    DocumentWriter.putOrRemove(written, "visibleWhen", field.visibleWhen());
    if (field.fields() == null) {
      written.remove(SUBFIELDS);
    } else {
      written.set(SUBFIELDS, list(field.fields(), written.get(SUBFIELDS)));
    }
    if (field.file() == null) {
      written.remove("file");
    } else {
      written.set("file", fileRules(field.file(), written.get("file")));
    }
    if (field.check() == null) {
      written.remove(CHECK_KEY);
    } else {
      written.set(CHECK_KEY, fieldCheck(field.check(), written.get(CHECK_KEY)));
    }
    return written;
  }

  private static ObjectNode fileRules(FileRules file, JsonNode source) {
    ObjectNode written = DocumentWriter.copyOf(source);
    written.set("types", list(file.types(), null));
    written.put("maxBytes", file.maxBytes());
    return written;
  }

  private static ObjectNode fieldCheck(FieldCheck check, JsonNode source) {
    ObjectNode written = DocumentWriter.copyOf(source);
    DocumentWriter.putOrRemove(written, "connectionId", check.connectionId());
    DocumentWriter.putOrRemove(written, "path", check.path());
    DocumentWriter.putOrRemove(written, "message", check.message());
    written.put("whenUnavailable", check.whenUnavailable());
    return written;
  }

  private static ObjectNode mapping(DataMapping mapping, JsonNode source) {
    ObjectNode written = DocumentWriter.copyOf(source);
    written.put("id", mapping.id());
    written.put("key", mapping.key());
    written.put(EXPRESSION, mapping.expression());
    return written;
  }

  static void putNumberOrRemove(ObjectNode target, String name,
      Double value) {
    if (value == null) {
      target.remove(name);
    } else {
      target.set(name, number(value));
    }
  }

  /**
   * Inteiro sai sem ponto decimal, como o editor grava, e no menor tipo que o
   * comporta, como o Jackson o lê.
   */
  private static JsonNode number(double value) {
    boolean integral = value == Math.rint(value) && Math.abs(value) < 1e15;
    if (!integral) {
      return DocumentWriter.JSON.numberNode(value);
    }
    long whole = (long) value;
    boolean fitsInt = whole >= Integer.MIN_VALUE && whole <= Integer.MAX_VALUE;
    return fitsInt
        ? DocumentWriter.JSON.numberNode((int) whole)
        : DocumentWriter.JSON.numberNode(whole);
  }
}
