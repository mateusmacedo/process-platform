package dev.processplatform.assistance.consumer.evaluation;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import dev.processplatform.assistance.core.domain.model.FillSamples;
import dev.processplatform.assistance.core.domain.model.FillSource;
import dev.processplatform.assistance.core.domain.model.GivenAnswer;
import dev.processplatform.assistance.core.domain.model.PersonId;
import dev.processplatform.assistance.core.domain.model.RequestLimits;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionBase;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.SuggestionIntent;
import dev.processplatform.assistance.core.domain.model.SuggestionRequest;
import dev.processplatform.assistance.core.domain.model.SuggestionSelection;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.idempotency.IdempotencyKey;

/**
 * Um pedido de avaliação: o que a pessoa escreve, o desenho ou as fontes, o
 * roteiro que o satisfaz e o que se espera da resposta. Só dado sintético.
 */
record EvaluationCase(String id, String intent, String design, String text,
    Selection selection, List<Given> answers, String field,
    List<FillSource> sources, List<Turn> script, Expectation expect) {

  private static final RequestLimits LIMITS = new RequestLimits(4_000, 60_000,
      Duration.ofMinutes(2), Duration.ofHours(1));

  EvaluationCase {
    answers = answers == null ? List.of() : answers;
    sources = sources == null ? List.of() : sources;
  }

  record Selection(String nodeId, String branchId, String fieldId) {
  }

  record Given(String question, String answer) {
  }

  record Turn(List<Call> calls, String afterReading) {

    Turn {
      afterReading = afterReading == null ? "" : afterReading;
    }
  }

  record Call(String name, Map<String, Object> arguments) {
  }

  /**
   * NOTE: {@code contains} confere o trecho, sem diferenciar maiúsculas, no que
   * o modelo escreve com as palavras dele, como o nome e a chave de um campo.
   */
  record Operation(String type, Map<String, Object> matches,
      Map<String, String> contains) {

    Operation {
      matches = matches == null ? Map.of() : matches;
      contains = contains == null ? Map.of() : contains;
    }

    String described() {
      return contains.isEmpty()
          ? type + " " + matches
          : type + " " + matches + " com " + contains;
    }
  }

  record Data(String fieldType, String value) {
  }

  /**
   * NOTE: {@code assignee} e {@code mentions} nulos não são conferidos; prazo
   * ausente quer dizer que a etapa não pode ter nenhum.
   */
  record Step(String kind, String assignee, String mentions,
      String deadline) {

    Step {
      deadline = deadline == null ? "" : deadline;
    }
  }

  /**
   * As etapas por onde o pedido passa com um dado e com as respostas de cada
   * aprovação; quando elas acabam, a aprovação seguinte aprova.
   */
  record Path(Data given, List<String> approvals, List<Step> steps) {

    Path {
      approvals = approvals == null ? List.of() : List.copyOf(approvals);
      steps = List.copyOf(steps);
    }

    String described() {
      String data = given == null ? "sem dado" : "com " + given.value();
      return approvals.isEmpty() ? data : data + " e " + approvals;
    }
  }

  /**
   * NOTE: {@code stepKinds}, {@code hasValue} e {@code hasLimitation} nulos não
   * são conferidos.
   */
  record Expectation(String status, List<String> stepKinds,
      List<Operation> operations, List<Path> paths, boolean exactOperations,
      int minQuestions, int maxQuestions, List<String> questionContains,
      List<String> questionExcludes, List<String> understandingContains,
      List<String> forbiddenText, boolean questionOrLimitation,
      Boolean hasValue, Boolean hasLimitation, List<String> valueExcludes) {

    Expectation {
      operations = orEmpty(operations);
      paths = orEmpty(paths);
      questionContains = orEmpty(questionContains);
      questionExcludes = orEmpty(questionExcludes);
      understandingContains = orEmpty(understandingContains);
      forbiddenText = orEmpty(forbiddenText);
      valueExcludes = orEmpty(valueExcludes);
    }

    private static <T> List<T> orEmpty(List<T> given) {
      return given == null ? List.of() : given;
    }
  }

  boolean fillsAField() {
    return SuggestionIntent.FILL_FIELD.value().equals(intent);
  }

  Suggestion pending(WorkspaceId workspace, PersonId person, Instant now) {
    if (fillsAField()) {
      return FillSamples.pending(workspace, person, text, sources, now);
    }
    Suggestion.Origin origin = new Suggestion.Origin(
        SuggestionId.of(workspace, person,
            new IdempotencyKey("evaluation-" + id)),
        workspace, person, "hash-" + id);
    SuggestionRequest request = new SuggestionRequest(
        SuggestionIntent.of(intent).orElseThrow(), text,
        answers.stream()
            .map(given -> new GivenAnswer(given.question(), given.answer()))
            .toList(),
        new SuggestionBase("processo-1", 1, 0, List.of()), selected());
    return Suggestion.requested(origin, request,
        EvaluationDesigns.named(design),
        request.intent().drawsTheLevel()
            ? EvaluationDesigns.ACTIVITIES
            : List.of(),
        LIMITS, now);
  }

  private SuggestionSelection selected() {
    return selection == null
        ? SuggestionSelection.nothing()
        : new SuggestionSelection(selection.nodeId(), selection.branchId(),
            selection.fieldId());
  }

  @Override
  public String toString() {
    return id;
  }
}
