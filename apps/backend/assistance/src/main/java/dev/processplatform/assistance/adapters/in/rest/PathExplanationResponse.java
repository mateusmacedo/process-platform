package dev.processplatform.assistance.adapters.in.rest;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import dev.processplatform.assistance.core.domain.model.PathExplanation;

/**
 * A explicação do caminho de um cartão. Sem {@code executions:read} ou sem
 * execução, não há {@code runId}, processo nem versão.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record PathExplanationResponse(String cardId, String runId,
    String processId, Integer processVersion,
    @Schema(format = "date-time") String generatedAt,
    List<StatementView> statements, List<LimitationView> limitations,
    List<LinkedRunView> linkedRuns, List<UnreadableView> unreadable,
    List<ActionView> actions) {

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record StatementView(@Schema(enumeration = {
      "card", "start", "decision", "step_completed", "waiting",
      "closing"}) String kind, String step, String stepName, RuleView rule,
      List<DatumView> data, List<String> takenExits, String note,
      CardPlaceView card, WaitingView waiting, String closingCause,
      List<ReferenceView> references) {
  }

  public record RuleView(
      @Schema(enumeration = {
          "automatic", "manual"}) String mode,
      List<ExitView> exits) {
  }

  public record ExitView(String id, String name,
      @Schema(nullable = true) String condition,
      @JsonProperty("isDefault") boolean isDefault) {
  }

  public record DatumView(String step, String key, String label,
      @Schema(nullable = true) Object value, boolean lastRecord) {
  }

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record CardPlaceView(String columnId, String typeId) {
  }

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record WaitingView(String taskId, boolean eligible,
      List<CandidateView> candidates, String claimedBy) {
  }

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record CandidateView(String kind, String id) {
  }

  public record ReferenceView(@Schema(enumeration = {
      "card", "run", "version", "event", "activation",
      "task"}) String kind, String id) {
  }

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record LimitationView(String code, String text, String step,
      ReferenceView reference,
      @Schema(enumeration = {
          "execution", "definition",
          "tasks"}) String source) {
  }

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record LinkedRunView(@Schema(enumeration = {
      "parent", "migratedFrom", "child"}) String kind, String runId,
      String step) {
  }

  public record UnreadableView(@Schema(enumeration = {
      "execution", "definition", "tasks"}) String source, String permission) {
  }

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record ActionView(@Schema(enumeration = {
      "openTask", "proposeAdjustment", "explainRun"}) String kind,
      String taskId, String processId, String stepId, String runId) {
  }

  static PathExplanationResponse of(PathExplanation explanation) {
    return new PathExplanationResponse(explanation.cardId(),
        explanation.runId().orElse(null),
        explanation.processId().orElse(null),
        explanation.processVersion().isPresent()
            ? explanation.processVersion().getAsInt()
            : null,
        explanation.generatedAt().toString(),
        explanation.statements().stream()
            .map(PathExplanationResponse::statementOf).toList(),
        explanation.limitations().stream()
            .map(PathExplanationResponse::limitationOf).toList(),
        explanation.linkedRuns().stream()
            .map(linked -> new LinkedRunView(linked.kind().value(),
                linked.runId(), linked.step().orElse(null)))
            .toList(),
        explanation.unreadable().stream()
            .map(missing -> new UnreadableView(missing.source().value(),
                missing.permission().value()))
            .toList(),
        explanation.actions().stream()
            .map(PathExplanationResponse::actionOf).toList());
  }

  private static StatementView statementOf(
      PathExplanation.Statement statement) {
    return new StatementView(statement.kind().value(),
        statement.step().orElse(null), statement.stepName().orElse(null),
        statement.rule().map(PathExplanationResponse::ruleOf).orElse(null),
        statement.data().stream()
            .map(datum -> new DatumView(datum.step(), datum.key(),
                datum.label(), datum.value(), datum.lastRecord()))
            .toList(),
        statement.takenExits(), statement.note().orElse(null),
        statement.card()
            .map(card -> new CardPlaceView(card.columnId(),
                card.typeId().orElse(null)))
            .orElse(null),
        statement.waiting().map(PathExplanationResponse::waitingOf)
            .orElse(null),
        statement.closingCause().orElse(null),
        statement.references().stream()
            .map(PathExplanationResponse::referenceOf).toList());
  }

  private static RuleView ruleOf(PathExplanation.Rule rule) {
    return new RuleView(rule.mode().value(),
        rule.exits().stream()
            .map(exit -> new ExitView(exit.id(), exit.name(),
                exit.condition().orElse(null), exit.isDefault()))
            .toList());
  }

  private static WaitingView waitingOf(PathExplanation.Waiting waiting) {
    return new WaitingView(waiting.taskId().orElse(null), waiting.eligible(),
        waiting.candidates().stream()
            .map(candidate -> new CandidateView(candidate.kind(),
                candidate.id().orElse(null)))
            .toList(),
        waiting.claimedBy().orElse(null));
  }

  private static ReferenceView referenceOf(
      PathExplanation.Reference reference) {
    return new ReferenceView(reference.kind().value(), reference.id());
  }

  private static LimitationView limitationOf(
      PathExplanation.Limitation limitation) {
    return new LimitationView(limitation.code().value(),
        limitation.text(), limitation.step().orElse(null),
        limitation.reference().map(PathExplanationResponse::referenceOf)
            .orElse(null),
        limitation.source().map(PathExplanation.Source::value).orElse(null));
  }

  private static ActionView actionOf(PathExplanation.Action action) {
    return new ActionView(action.kind().value(), action.taskId().orElse(null),
        action.processId().orElse(null), action.stepId().orElse(null),
        action.runId().orElse(null));
  }
}
