package dev.processplatform.process.document;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.process.graph.domain.model.Assignee;
import dev.processplatform.process.graph.domain.model.Branch;
import dev.processplatform.process.graph.domain.model.CalledProcess;
import dev.processplatform.process.graph.domain.model.Candidate;
import dev.processplatform.process.graph.domain.model.DataMapping;
import dev.processplatform.process.graph.domain.model.Duration;
import dev.processplatform.process.graph.domain.model.EventInput;
import dev.processplatform.process.graph.domain.model.EventOutput;
import dev.processplatform.process.graph.domain.model.FieldCheck;
import dev.processplatform.process.graph.domain.model.FileRules;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.Schedule;
import dev.processplatform.process.graph.domain.model.StepField;

/**
 * Lê o valor de um campo de configuração do nó, no formato do documento do
 * painel, para a classe que o {@link NodeField} pede.
 */
final class DocumentValues {

  private static final String LAST_DAY_OF_MONTH = "last";
  private static final String LABEL = "label";
  private static final String ITEM_TYPE = "itemType";
  private static final String VISIBLE_WHEN = "visibleWhen";
  private static final String FIELDS = "fields";
  private static final String CHECK_KEY = "check";
  private static final String FILE = "file";
  private static final String DEFINITION_ID = "definitionId";
  private static final String EXPRESSION = "expression";

  private DocumentValues() {
  }

  static Object read(NodeField field, JsonNode json, DocumentPath path) {
    return switch (field.type()) {
      case BOOLEAN -> path.bool(json);
      case NUMBER -> path.number(json);
      case DURATION -> duration(json, path);
      case SCHEDULE -> schedule(json, path);
      case BRANCHES -> branches(json, path);
      case STEP_FIELDS -> stepFields(json, path);
      case DATA_MAPPINGS -> mappings(json, path);
      case GRAPH -> DocumentReader.level(path.object(json), path);
      case CALLED_PROCESS -> called(json, path);
      case ASSIGNEE -> assignee(json, path);
      case EVENT_DEFINITIONS -> DeclarationReader.eventDefinitions(json, path);
      case EVENT_DEFINITION_REFERENCES -> DeclarationReader.texts(json, path);
      case EVENT_INPUTS -> eventInputs(json, path);
      case EVENT_OUTPUTS -> eventOutputs(json, path);
      case CANDIDATES -> candidates(json, path);
      case REPETITION -> RepetitionDocument.read(json, path);
      default -> path.text(json);
    };
  }

  private static Duration duration(JsonNode json, DocumentPath path) {
    JsonNode duration = path.object(json);
    return new Duration(path.member("amount").number(duration.get("amount")),
        path.member("unit").text(duration.get("unit")));
  }

  private static Schedule schedule(JsonNode json, DocumentPath path) {
    JsonNode schedule = path.object(json);
    JsonNode monthDay = schedule.get("monthDay");
    boolean lastDay = monthDay != null && monthDay.isTextual()
        && LAST_DAY_OF_MONTH.equals(monthDay.textValue());
    Double day = lastDay
        ? null
        : path.member("monthDay").optionalNumber(monthDay);
    return new Schedule(
        path.member("recurrence").optionalText(schedule.get("recurrence")),
        path.member("time").optionalText(schedule.get("time")),
        path.member("date").optionalText(schedule.get("date")),
        path.member("weekday").optionalNumber(schedule.get("weekday")), day,
        lastDay);
  }

  private static List<Branch> branches(JsonNode json, DocumentPath path) {
    JsonNode items = path.array(json);
    List<Branch> branches = new ArrayList<>();
    for (int index = 0; index < items.size(); index++) {
      DocumentPath at = path.item(index);
      JsonNode branch = at.object(items.get(index));
      branches.add(new Branch(at.member("id").text(branch.get("id")),
          at.member(LABEL).text(branch.get(LABEL)),
          at.member("condition").optionalText(branch.get("condition")),
          at.member("description").optionalText(branch.get("description"))));
    }
    return branches;
  }

  private static List<StepField> stepFields(JsonNode json, DocumentPath path) {
    JsonNode items = path.array(json);
    List<StepField> fields = new ArrayList<>();
    for (int index = 0; index < items.size(); index++) {
      fields.add(stepField(items.get(index), path.item(index)));
    }
    return fields;
  }

  private static StepField stepField(JsonNode json, DocumentPath path) {
    JsonNode field = path.object(json);
    JsonNode required = field.get("required");
    boolean isRequired = !DocumentPath.isAbsent(required)
        && path.member("required").bool(required);
    String type = path.member("type").text(field.get("type"));
    return new StepField(path.member("id").text(field.get("id")),
        path.member(LABEL).text(field.get(LABEL)), type, isRequired,
        options(field.get("options"), path.member("options")).orElse(null),
        path.member("key").optionalText(field.get("key")),
        path.member("initial").optionalText(field.get("initial")),
        path.member(ITEM_TYPE).optionalText(field.get(ITEM_TYPE)),
        path.member(VISIBLE_WHEN).optionalText(field.get(VISIBLE_WHEN)),
        subfields(type, field.get(FIELDS), path.member(FIELDS)).orElse(null),
        fileRules(type, field.get(FILE), path.member(FILE)).orElse(null),
        fieldCheck(field.get(CHECK_KEY), path.member(CHECK_KEY)).orElse(null));
  }

  /**
   * NOTE: a conferência é lida em qualquer tipo de campo, para a validação
   * recusar a que está fora do campo de texto.
   */
  private static Optional<FieldCheck> fieldCheck(JsonNode json,
      DocumentPath path) {
    if (DocumentPath.isAbsent(json)) {
      return Optional.empty();
    }
    JsonNode check = path.object(json);
    return Optional.of(new FieldCheck(
        path.member("connectionId").optionalText(check.get("connectionId")),
        path.member("path").optionalText(check.get("path")),
        path.member("message").optionalText(check.get("message")),
        path.member("whenUnavailable")
            .optionalText(check.get("whenUnavailable"))));
  }

  /** O que o campo de arquivo aceita; nos demais tipos não é lido. */
  private static Optional<FileRules> fileRules(String type, JsonNode json,
      DocumentPath path) {
    if (!StepField.FILE_TYPE.equals(type) || DocumentPath.isAbsent(json)) {
      return Optional.empty();
    }
    JsonNode file = path.object(json);
    DocumentPath types = path.member("types");
    double maxBytes = path.member("maxBytes").number(file.get("maxBytes"));
    return Optional.of(new FileRules(
        options(file.get("types"), types).orElse(null), (int) maxBytes));
  }

  /** Os subcampos, que só o grupo tem; nos demais tipos não são lidos. */
  private static Optional<List<StepField>> subfields(String type,
      JsonNode json, DocumentPath path) {
    if (!StepField.GROUP.equals(type) || DocumentPath.isAbsent(json)) {
      return Optional.empty();
    }
    return Optional.of(stepFields(json, path));
  }

  /**
   * NOTE: a ausência fica explícita no tipo até a montagem do
   * {@link StepField}, que representa o campo sem lista com {@code options}
   * nulo.
   */
  private static Optional<List<String>> options(JsonNode json,
      DocumentPath path) {
    if (DocumentPath.isAbsent(json)) {
      return Optional.empty();
    }
    JsonNode items = path.array(json);
    List<String> options = new ArrayList<>();
    for (int index = 0; index < items.size(); index++) {
      options.add(path.item(index).text(items.get(index)));
    }
    return Optional.of(options);
  }

  private static List<DataMapping> mappings(JsonNode json, DocumentPath path) {
    JsonNode items = path.array(json);
    List<DataMapping> mappings = new ArrayList<>();
    for (int index = 0; index < items.size(); index++) {
      DocumentPath at = path.item(index);
      JsonNode mapping = at.object(items.get(index));
      mappings.add(new DataMapping(at.member("id").text(mapping.get("id")),
          at.member("key").text(mapping.get("key")),
          at.member(EXPRESSION).text(mapping.get(EXPRESSION))));
    }
    return mappings;
  }

  private static List<EventInput> eventInputs(JsonNode json,
      DocumentPath path) {
    JsonNode items = path.array(json);
    List<EventInput> inputs = new ArrayList<>();
    for (int index = 0; index < items.size(); index++) {
      DocumentPath at = path.item(index);
      JsonNode input = at.object(items.get(index));
      inputs.add(new EventInput(
          at.member(DEFINITION_ID).text(input.get(DEFINITION_ID)),
          mappings(input.get("mappings"), at.member("mappings"))));
    }
    return inputs;
  }

  private static List<EventOutput> eventOutputs(JsonNode json,
      DocumentPath path) {
    JsonNode items = path.array(json);
    List<EventOutput> outputs = new ArrayList<>();
    for (int index = 0; index < items.size(); index++) {
      DocumentPath at = path.item(index);
      JsonNode output = at.object(items.get(index));
      outputs.add(new EventOutput(
          at.member(DEFINITION_ID).text(output.get(DEFINITION_ID)),
          at.member("key").text(output.get("key"))));
    }
    return outputs;
  }

  /**
   * NOTE: guarda a forma como veio, mesmo fora da regra (um {@code kind}
   * desconhecido, o {@code id} que falta ou sobra): quem aponta o que não
   * serve é a validação do grafo, e não a leitura.
   */
  private static Assignee assignee(JsonNode json, DocumentPath path) {
    JsonNode assignee = path.object(json);
    return new Assignee(path.member("kind").text(assignee.get("kind")),
        path.member("id").optionalText(assignee.get("id")));
  }

  /** NOTE: guarda a forma como veio, como o responsável. */
  private static List<Candidate> candidates(JsonNode json,
      DocumentPath path) {
    JsonNode items = path.array(json);
    List<Candidate> candidates = new ArrayList<>();
    for (int index = 0; index < items.size(); index++) {
      DocumentPath at = path.item(index);
      JsonNode candidate = at.object(items.get(index));
      candidates.add(
          new Candidate(at.member("kind").text(candidate.get("kind")),
              at.member("id").optionalText(candidate.get("id")),
              at.member(EXPRESSION)
                  .optionalText(candidate.get(EXPRESSION)),
              at.member("sameUnitAs")
                  .optionalText(candidate.get("sameUnitAs"))));
    }
    return candidates;
  }

  private static CalledProcess called(JsonNode json, DocumentPath path) {
    JsonNode called = path.object(json);
    return new CalledProcess(
        path.member(DEFINITION_ID).text(called.get(DEFINITION_ID)),
        path.member("name").text(called.get("name")),
        path.member("version").integer(called.get("version")));
  }
}
