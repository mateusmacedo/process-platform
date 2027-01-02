package dev.processplatform.assistance.persistence;

import static dev.processplatform.assistance.persistence.AssistanceTable.instant;
import static dev.processplatform.assistance.persistence.AssistanceTable.number;
import static dev.processplatform.assistance.persistence.AssistanceTable.text;
import static dev.processplatform.assistance.persistence.AssistanceTable.toInstant;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.fasterxml.jackson.core.type.TypeReference;

import dev.processplatform.assistance.core.domain.model.CatalogActivity;
import dev.processplatform.assistance.core.domain.model.FillSource;
import dev.processplatform.assistance.core.domain.model.FillTarget;
import dev.processplatform.assistance.core.domain.model.GivenAnswer;
import dev.processplatform.assistance.core.domain.model.PersonId;
import dev.processplatform.assistance.core.domain.model.Proposal;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionActivity;
import dev.processplatform.assistance.core.domain.model.SuggestionBase;
import dev.processplatform.assistance.core.domain.model.SuggestionFailure;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.SuggestionIntent;
import dev.processplatform.assistance.core.domain.model.SuggestionMaterial;
import dev.processplatform.assistance.core.domain.model.SuggestionSelection;
import dev.processplatform.assistance.core.domain.model.SuggestionStage;
import dev.processplatform.assistance.core.domain.model.SuggestionStatus;
import dev.processplatform.assistance.core.domain.model.UnknownData;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.process.document.GraphDocument;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * O item da sugestão e o registro do núcleo. O texto da pessoa, as respostas e
 * o recorte do desenho só estão no item enquanto ela aguarda.
 */
final class SuggestionItems {

  static final String STATUS = "status";
  static final String ATTEMPTS = "attempts";
  static final String LEASED_UNTIL = "leasedUntil";
  static final String PERSON_ID = "personId";
  static final String INTENT = "intent";
  static final String REVISION = "revision";
  static final String READS = "reads";
  static final String STOP_REQUESTED_AT = "stopRequestedAt";
  static final String STAGE = "stage";
  static final String STAGE_TOOL = "stageTool";
  static final String SUGGESTION_TYPE = "suggestion";

  private static final String TEXT = "text";
  private static final String ANSWERS = "answers";
  private static final String DESIGN = "design";
  private static final String SOURCES = "sources";
  private static final String TARGET_TASK_ID = "targetTaskId";
  private static final String TARGET_FIELD_ID = "targetFieldId";
  private static final String OMITTED = "omitted";
  private static final String ACTIVITIES = "activities";
  /** O que sai do item no desfecho. */
  static final List<String> MATERIAL = List.of(TEXT, ANSWERS, DESIGN,
      SOURCES, TARGET_TASK_ID, TARGET_FIELD_ID, OMITTED, ACTIVITIES);

  private static final String FAILURE = "failure";
  private static final String UNKNOWN_DATA = "unknownData";
  private static final String PROPOSAL = "proposal";

  private static final String REQUEST_HASH = "requestHash";
  private static final String PROCESS_ID = "processId";
  private static final String DRAFT_REVISION = "draftRevision";
  private static final String EDITOR_CHANGE = "editorChange";
  private static final String LEVEL_PATH = "levelPath";
  private static final String NODE_ID = "nodeId";
  private static final String BRANCH_ID = "branchId";
  private static final String FIELD_ID = "fieldId";
  private static final String REQUESTED_AT = "requestedAt";
  private static final String DEADLINE = "deadline";
  private static final String VALID_UNTIL = "validUntil";
  private static final String QUESTION = "question";
  private static final String ANSWER = "answer";
  private static final String SOURCE_ID = "sourceId";
  private static final String SOURCE_KIND = "kind";
  private static final String SOURCE_LABEL = "label";
  private static final String SOURCE_TEXT = "text";

  private static final TypeReference<Map<String, Object>> VALUES = new TypeReference<>() {
  };
  private static final TypeReference<List<String>> TEXTS = new TypeReference<>() {
  };
  private static final TypeReference<List<Map<String, Object>>> ACTIVITY_VALUES = new TypeReference<>() {
  };
  private static final TypeReference<List<Map<String, String>>> PAIRS = new TypeReference<>() {
  };

  private SuggestionItems() {
  }

  /** O item da sugestão recém-pedida, que ainda aguarda. */
  static Map<String, AttributeValue> of(Suggestion suggestion) {
    SuggestionBase base = suggestion.base();
    SuggestionSelection selection = suggestion.selection();
    SuggestionMaterial material = suggestion.material();
    Map<String, AttributeValue> item = new HashMap<>(AssistanceTable
        .suggestionKey(suggestion.workspace(), suggestion.id()));
    item.put(AssistanceTable.TYPE, text(SUGGESTION_TYPE));
    SuggestionActivity activity = suggestion.activity();
    item.put(REVISION, number(activity.revision()));
    if (activity.stage() != SuggestionStage.QUEUED) {
      item.put(STAGE, text(activity.stage().value()));
    }
    if (activity.tool() != null) {
      item.put(STAGE_TOOL, text(activity.tool()));
    }
    if (activity.reads() > 0) {
      item.put(READS, number(activity.reads()));
    }
    item.put(PERSON_ID, text(suggestion.person().value()));
    item.put(REQUEST_HASH, text(suggestion.requestHash()));
    item.put(INTENT, text(suggestion.intent().value()));
    if (base.processId() != null) {
      item.put(PROCESS_ID, text(base.processId()));
    }
    item.put(DRAFT_REVISION, number(base.draftRevision()));
    item.put(EDITOR_CHANGE, number(base.editorChange()));
    item.put(LEVEL_PATH, text(JsonText.write(base.levelPath())));
    item.put(NODE_ID, text(selection.nodeId()));
    item.put(BRANCH_ID, text(selection.branchId()));
    item.put(FIELD_ID, text(selection.fieldId()));
    item.put(TEXT, text(material.text()));
    item.put(ANSWERS, text(JsonText.write(pairs(material.answers()))));
    item.put(DESIGN,
        text(GraphDocument.newDocument(material.design()).toString()));
    putFill(item, material);
    if (!material.activities().isEmpty()) {
      item.put(ACTIVITIES, text(JsonText.write(material.activities().stream()
          .map(CatalogActivity::toValues).toList())));
    }
    item.put(STATUS, text(suggestion.status().value()));
    item.put(ATTEMPTS, number(suggestion.attempts()));
    item.put(REQUESTED_AT, instant(suggestion.requestedAt()));
    item.put(DEADLINE, instant(suggestion.deadline()));
    item.put(VALID_UNTIL, instant(suggestion.expiresAt()));
    item.put(AssistanceTable.TTL, number(suggestion.expiresAt()
        .plus(AssistanceTable.SUGGESTION_RETENTION).getEpochSecond()));
    return item;
  }

  static Suggestion toSuggestion(WorkspaceId workspace, SuggestionId id,
      Map<String, AttributeValue> item) {
    SuggestionFailure failure = item.containsKey(FAILURE)
        ? SuggestionFailure.of(item.get(FAILURE).s()).orElseThrow()
        : null;
    UnknownData unknownData = item.containsKey(UNKNOWN_DATA)
        ? new UnknownData(item.get(UNKNOWN_DATA).s())
        : null;
    return new Suggestion(id, workspace, new PersonId(item.get(PERSON_ID).s()),
        item.get(REQUEST_HASH).s(),
        SuggestionIntent.of(item.get(INTENT).s()).orElseThrow(), base(item),
        new SuggestionSelection(item.get(NODE_ID).s(),
            item.get(BRANCH_ID).s(), item.get(FIELD_ID).s()),
        material(item), SuggestionStatus.of(item.get(STATUS).s()).orElseThrow(),
        failure, unknownData, proposal(item),
        Integer.parseInt(item.get(ATTEMPTS).n()),
        toInstant(item.get(LEASED_UNTIL)), toInstant(item.get(REQUESTED_AT)),
        toInstant(item.get(DEADLINE)), toInstant(item.get(VALID_UNTIL)),
        activity(item));
  }

  /** O item sem etapa é o da sugestão que ainda aguarda a primeira posse. */
  private static SuggestionActivity activity(
      Map<String, AttributeValue> item) {
    SuggestionStage stage = item.containsKey(STAGE)
        ? SuggestionStage.of(item.get(STAGE).s()).orElseThrow()
        : SuggestionStage.QUEUED;
    String tool = item.containsKey(STAGE_TOOL)
        ? item.get(STAGE_TOOL).s()
        : null;
    int reads = item.containsKey(READS)
        ? Integer.parseInt(item.get(READS).n())
        : 0;
    return new SuggestionActivity(stage, tool,
        Long.parseLong(item.get(REVISION).n()), reads);
  }

  /** O estado final e, conforme o caso, o motivo da falha ou a proposta. */
  static Map<String, AttributeValue> outcome(Suggestion concluded) {
    Map<String, AttributeValue> outcome = new HashMap<>();
    outcome.put(STATUS, text(concluded.status().value()));
    if (concluded.failure() != null) {
      outcome.put(FAILURE, text(concluded.failure().value()));
    }
    if (concluded.unknownData() != null) {
      outcome.put(UNKNOWN_DATA, text(concluded.unknownData().key()));
    }
    if (concluded.proposal() != null) {
      outcome.put(PROPOSAL,
          text(JsonText.write(concluded.proposal().toValues())));
    }
    return outcome;
  }

  private static Proposal proposal(Map<String, AttributeValue> item) {
    return item.containsKey(PROPOSAL)
        ? Proposal.ofValues(JsonText.read(item.get(PROPOSAL).s(), VALUES))
        : null;
  }

  private static SuggestionBase base(Map<String, AttributeValue> item) {
    String processId = item.containsKey(PROCESS_ID)
        ? item.get(PROCESS_ID).s()
        : null;
    return new SuggestionBase(processId,
        Long.parseLong(item.get(DRAFT_REVISION).n()),
        Long.parseLong(item.get(EDITOR_CHANGE).n()),
        JsonText.read(item.get(LEVEL_PATH).s(), TEXTS));
  }

  private static SuggestionMaterial material(
      Map<String, AttributeValue> item) {
    if (!item.containsKey(DESIGN)) {
      return null;
    }
    List<GivenAnswer> answers = new ArrayList<>();
    for (Map<String, String> pair : JsonText.read(item.get(ANSWERS).s(),
        PAIRS)) {
      answers.add(new GivenAnswer(pair.get(QUESTION), pair.get(ANSWER)));
    }
    return new SuggestionMaterial(item.get(TEXT).s(), answers,
        GraphDocument.read(JsonText.tree(item.get(DESIGN).s())).graph(),
        sources(item), target(item), omitted(item), activities(item));
  }

  private static List<CatalogActivity> activities(
      Map<String, AttributeValue> item) {
    return item.containsKey(ACTIVITIES)
        ? JsonText.read(item.get(ACTIVITIES).s(), ACTIVITY_VALUES).stream()
            .map(CatalogActivity::ofValues).toList()
        : List.of();
  }

  private static void putFill(Map<String, AttributeValue> item,
      SuggestionMaterial material) {
    material.target().ifPresent(target -> {
      item.put(TARGET_TASK_ID, text(target.taskId()));
      item.put(TARGET_FIELD_ID, text(target.fieldId()));
      item.put(SOURCES, text(JsonText.write(sourcePairs(material.sources()))));
      item.put(OMITTED, number(material.omitted()));
    });
  }

  private static List<Map<String, String>> sourcePairs(
      List<FillSource> sources) {
    List<Map<String, String>> pairs = new ArrayList<>();
    for (FillSource source : sources) {
      pairs.add(Map.of(SOURCE_ID, source.sourceId(), SOURCE_KIND,
          source.kind().name(), SOURCE_LABEL, source.label(), SOURCE_TEXT,
          source.text()));
    }
    return pairs;
  }

  private static List<FillSource> sources(Map<String, AttributeValue> item) {
    if (!item.containsKey(SOURCES)) {
      return List.of();
    }
    List<FillSource> sources = new ArrayList<>();
    for (Map<String, String> pair : JsonText.read(item.get(SOURCES).s(),
        PAIRS)) {
      sources.add(new FillSource(pair.get(SOURCE_ID),
          FillSource.Kind.valueOf(pair.get(SOURCE_KIND)),
          pair.get(SOURCE_LABEL), pair.get(SOURCE_TEXT)));
    }
    return sources;
  }

  private static Optional<FillTarget> target(
      Map<String, AttributeValue> item) {
    return item.containsKey(TARGET_TASK_ID)
        ? Optional.of(new FillTarget(item.get(TARGET_TASK_ID).s(),
            item.get(TARGET_FIELD_ID).s()))
        : Optional.empty();
  }

  private static int omitted(Map<String, AttributeValue> item) {
    return item.containsKey(OMITTED)
        ? Integer.parseInt(item.get(OMITTED).n())
        : 0;
  }

  private static List<Map<String, String>> pairs(List<GivenAnswer> answers) {
    List<Map<String, String>> pairs = new ArrayList<>();
    for (GivenAnswer answer : answers) {
      pairs.add(
          Map.of(QUESTION, answer.question(), ANSWER, answer.answer()));
    }
    return pairs;
  }
}
