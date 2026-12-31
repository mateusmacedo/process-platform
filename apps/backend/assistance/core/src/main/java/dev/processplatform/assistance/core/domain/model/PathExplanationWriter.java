package dev.processplatform.assistance.core.domain.model;

import static dev.processplatform.assistance.core.domain.model.PathExplanation.ActionKind.EXPLAIN_RUN;
import static dev.processplatform.assistance.core.domain.model.PathExplanation.ActionKind.OPEN_TASK;
import static dev.processplatform.assistance.core.domain.model.PathExplanation.ActionKind.PROPOSE_ADJUSTMENT;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

import dev.processplatform.assistance.core.domain.model.PathExplanation.LimitationCode;
import dev.processplatform.assistance.core.domain.model.PathExplanation.Reference;
import dev.processplatform.assistance.core.domain.model.PathExplanation.ReferenceKind;
import dev.processplatform.assistance.core.domain.model.PathExplanation.RuleMode;
import dev.processplatform.assistance.core.domain.model.PathExplanation.StatementKind;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunRefs;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/** Escreve uma explicação a partir do que foi lido. Vale para uma só. */
final class PathExplanationWriter {

  private static final String DECIDED = "run.step-decided.v1";
  private static final String SYSTEM = "system";
  private static final String PERSON = "person";
  private static final String INCIDENT = "incident";
  private static final String OPEN = "open";

  private record Passage(PathExplanationFact fact, String step,
      boolean latest, boolean repeated) {
  }

  private final PathExplanationSources sources;
  private final ExpressionEngine expressions;
  private final PathExplanationDefinition definition;
  private final Map<String, Integer> passages = new LinkedHashMap<>();
  private final List<PathExplanation.Statement> statements = new ArrayList<>();
  private final Set<PathExplanation.Limitation> limitations = new LinkedHashSet<>();
  private final Set<PathExplanation.LinkedRun> linkedRuns = new LinkedHashSet<>();
  private final Set<PathExplanation.Action> actions = new LinkedHashSet<>();

  PathExplanationWriter(PathExplanationSources sources,
      ExpressionEngine expressions) {
    this.sources = sources;
    this.expressions = expressions;
    this.definition = new PathExplanationDefinition(sources.version());
  }

  PathExplanation write(Instant generatedAt) {
    writeCard();
    sources.run().ifPresentOrElse(this::writeRun, this::writeOpenTasks);
    writeGaps();
    Optional<PathExplanationRun> run = sources.run();
    return new PathExplanation(sources.card().cardId(),
        run.map(PathExplanationRun::runId),
        run.map(PathExplanationRun::processId),
        run.map(found -> OptionalInt.of(found.processVersion()))
            .orElseGet(OptionalInt::empty),
        generatedAt, statements, List.copyOf(limitations),
        List.copyOf(linkedRuns), sources.unreadable(), List.copyOf(actions));
  }

  private void writeCard() {
    PathExplanationCard card = sources.card();
    statements.add(new PathExplanation.Statement(StatementKind.CARD,
        Optional.empty(), Optional.empty(), Optional.empty(), List.of(),
        List.of(), Optional.empty(),
        Optional.of(new PathExplanation.CardPlace(card.columnId(),
            card.typeId())),
        Optional.empty(), Optional.empty(),
        List.of(new Reference(ReferenceKind.CARD, card.cardId()))));
  }

  private void writeRun(PathExplanationRun run) {
    run.start().ifPresent(start -> writeStart(run, start));
    List<PathExplanationFact> decided = decidedFromTheOldest();
    decided.forEach(fact -> passages.merge(fact.step().orElseThrow(), 1,
        Integer::sum));
    writePassages(run, decided);
    run.activations()
        .forEach(activation -> writeActivation(run, activation));
    run.closing().ifPresent(closing -> writeClosing(run, closing));
    writeLinks(run);
  }

  private List<PathExplanationFact> decidedFromTheOldest() {
    List<PathExplanationFact> decided = new ArrayList<>(sources.facts()
        .stream()
        .filter(fact -> DECIDED.equals(fact.type())
            && fact.step().isPresent())
        .toList());
    Collections.reverse(decided);
    return decided;
  }

  private void writeStart(PathExplanationRun run,
      PathExplanationRun.Start start) {
    statements.add(new PathExplanation.Statement(StatementKind.START,
        Optional.of(start.step()), Optional.of(start.stepName()),
        Optional.empty(), List.of(), List.of(), Optional.empty(),
        Optional.empty(), Optional.empty(), Optional.empty(),
        List.of(runReference(run.runId()), versionReference(run))));
  }

  private void writePassages(PathExplanationRun run,
      List<PathExplanationFact> decided) {
    Map<String, Integer> seen = new LinkedHashMap<>();
    for (PathExplanationFact fact : decided) {
      String step = fact.step().orElseThrow();
      int number = seen.merge(step, 1, Integer::sum);
      Passage passage = new Passage(fact, step, number == passages.get(step),
          passages.get(step) > 1);
      if (passage.repeated()) {
        limit(LimitationCode.REPEATED_STEP, step);
      }
      writePassage(run, passage);
    }
  }

  private void writePassage(PathExplanationRun run, Passage passage) {
    Optional<PathExplanationDefinition.Located> located = definition
        .locate(passage.step());
    boolean decision = located
        .map(found -> found.node().kind() == NodeKind.DECISION)
        .orElseGet(() -> passage.fact().activationId().isEmpty()
            && !passage.fact().exits().isEmpty());
    if (decision) {
      writeDecision(run, passage, located);
    } else {
      writeCompletion(run, passage, located);
    }
  }

  private void writeDecision(PathExplanationRun run, Passage passage,
      Optional<PathExplanationDefinition.Located> located) {
    Optional<PathExplanation.Rule> rule = located
        .map(PathExplanationDefinition::ruleOf);
    List<PathExplanation.Datum> data = List.of();
    if (rule.isPresent()) {
      proposeAdjustment(run, passage.step());
      if (rule.get().mode() == RuleMode.MANUAL) {
        limit(LimitationCode.MANUAL_CHOICE, passage.step());
      } else {
        limitAutomaticDecision(passage);
        if (passage.latest()) {
          data = ruleData(run, passage, located.orElseThrow(), rule.get());
        }
      }
    }
    addPassage(run, passage, StatementKind.DECISION, rule, data);
  }

  private void limitAutomaticDecision(Passage passage) {
    limit(LimitationCode.CONDITION_NOT_RECORDED, passage.step());
    if (!SYSTEM.equals(passage.fact().actor())) {
      limit(LimitationCode.DECISION_REASON_NOT_RECORDED, passage.step());
    }
  }

  private List<PathExplanation.Datum> ruleData(PathExplanationRun run,
      Passage passage, PathExplanationDefinition.Located located,
      PathExplanation.Rule rule) {
    Set<List<String>> read = new LinkedHashSet<>();
    for (PathExplanation.Exit exit : rule.exits()) {
      exit.condition().ifPresent(condition -> {
        if (expressions.check(
            condition) instanceof ExpressionEngine.Checked checked) {
          checked.references().stream()
              .filter(path -> path.size() > 2
                  && ExpressionEngine.STEPS_ROOT.equals(path.get(0)))
              .forEach(path -> read.add(path.subList(1, 3)));
        } else {
          limit(LimitationCode.REFERENCES_UNKNOWN, passage.step());
        }
      });
    }
    List<PathExplanation.Datum> data = new ArrayList<>();
    for (List<String> path : read) {
      datum(run, passage, located, path.get(0), path.get(1))
          .ifPresent(data::add);
    }
    return data;
  }

  private Optional<PathExplanation.Datum> datum(PathExplanationRun run,
      Passage passage, PathExplanationDefinition.Located decision,
      String dataKey, String key) {
    Optional<PathExplanationDefinition.Located> source = decision
        .sibling(dataKey);
    if (source.isEmpty()) {
      limit(LimitationCode.REFERENCES_UNKNOWN, passage.step());
      return Optional.empty();
    }
    String address = source.get().address();
    PathExplanationRun.StepData recorded = run.data().get(address);
    if (recorded == null || !recorded.values().containsKey(key)) {
      limit(LimitationCode.DATA_MISSING, dataKey);
      return Optional.empty();
    }
    limitValue(source.get(), recorded, address, dataKey, key);
    return Optional.of(new PathExplanation.Datum(dataKey, key,
        source.get().labelOf(key), recorded.values().get(key),
        passage.repeated() || passages.getOrDefault(address, 0) > 1));
  }

  private void limitValue(PathExplanationDefinition.Located source,
      PathExplanationRun.StepData recorded, String address, String dataKey,
      String key) {
    if (source.isUnchecked(recorded.uncheckedFields(), key)) {
      limit(LimitationCode.UNCHECKED_FIELD, dataKey);
    }
    if (sources.timelineTruncated()
        || passages.getOrDefault(address, 0) > 1) {
      limit(LimitationCode.VALUE_MAY_HAVE_CHANGED, dataKey);
    }
  }

  private void writeCompletion(PathExplanationRun run, Passage passage,
      Optional<PathExplanationDefinition.Located> located) {
    PathExplanationRun.StepData recorded = run.data().get(passage.step());
    List<PathExplanation.Datum> data = new ArrayList<>();
    if (recorded != null && passage.latest()) {
      String dataKey = located.map(PathExplanationDefinition.Located::dataKey)
          .orElse(passage.step());
      recorded.values().forEach((key, value) -> {
        located.ifPresent(found -> limitValue(found, recorded, passage.step(),
            dataKey, key));
        data.add(new PathExplanation.Datum(dataKey, key,
            located.map(found -> found.labelOf(key)).orElse(key), value,
            passage.repeated()));
      });
    }
    addPassage(run, passage, StatementKind.STEP_COMPLETED, Optional.empty(),
        data);
  }

  private void addPassage(PathExplanationRun run, Passage passage,
      StatementKind kind, Optional<PathExplanation.Rule> rule,
      List<PathExplanation.Datum> data) {
    PathExplanationFact fact = passage.fact();
    List<Reference> references = new ArrayList<>(List.of(
        runReference(run.runId()), versionReference(run),
        new Reference(ReferenceKind.EVENT, fact.eventId())));
    fact.activationId().ifPresent(id -> references
        .add(new Reference(ReferenceKind.ACTIVATION, id)));
    Optional<String> note = passage.latest()
        ? Optional.ofNullable(run.data().get(passage.step()))
            .flatMap(PathExplanationRun.StepData::note)
        : Optional.empty();
    statements.add(new PathExplanation.Statement(kind,
        Optional.of(passage.step()), fact.stepName(), rule, data,
        fact.exits(), note, Optional.empty(), Optional.empty(),
        Optional.empty(), references));
  }

  private void writeActivation(PathExplanationRun run,
      PathExplanationRun.Activation activation) {
    Optional<PathExplanationTask> task = activation.taskId()
        .flatMap(id -> sources.tasks().stream()
            .filter(found -> found.taskId().equals(id)).findFirst());
    List<Reference> references = new ArrayList<>(List.of(
        runReference(run.runId()),
        new Reference(ReferenceKind.ACTIVATION, activation.activationId())));
    activation.taskId().ifPresent(
        id -> references.add(new Reference(ReferenceKind.TASK, id)));
    addWaiting(activation.step(), activation.stepName(), task, references);
    limitActivation(run, activation);
  }

  private void limitActivation(PathExplanationRun run,
      PathExplanationRun.Activation activation) {
    if (INCIDENT.equals(activation.waiting())
        || activation.incidentId().isPresent()) {
      limit(LimitationCode.INCIDENT_OPEN, activation.step());
    }
    activation.childRunId()
        .ifPresent(child -> linkChild(child, activation.step()));
    definition.locate(activation.step())
        .filter(found -> found.node().kind() == NodeKind.DECISION)
        .map(PathExplanationDefinition::ruleOf)
        .ifPresent(rule -> {
          proposeAdjustment(run, activation.step());
          if (rule.mode() == RuleMode.AUTOMATIC
              && PERSON.equals(activation.waiting())) {
            limit(LimitationCode.DECISION_REASON_NOT_RECORDED,
                activation.step());
          }
        });
  }

  private void writeOpenTasks() {
    sources.tasks().stream().filter(task -> OPEN.equals(task.state()))
        .forEach(task -> addWaiting(task.step(), task.stepName(),
            Optional.of(task),
            List.of(new Reference(ReferenceKind.TASK, task.taskId()))));
  }

  private void addWaiting(String step, String stepName,
      Optional<PathExplanationTask> task, List<Reference> references) {
    task.ifPresent(found -> {
      actions.add(new PathExplanation.Action(OPEN_TASK,
          Optional.of(found.taskId()), Optional.empty(), Optional.empty(),
          Optional.empty()));
      if (!found.candidates().isEmpty() || found.claimedBy().isPresent()) {
        limit(LimitationCode.CANDIDATE_REASON_NOT_RECORDED, step);
      }
    });
    statements.add(new PathExplanation.Statement(StatementKind.WAITING,
        Optional.of(step), Optional.of(stepName), Optional.empty(), List.of(),
        List.of(), Optional.empty(), Optional.empty(),
        task.map(found -> new PathExplanation.Waiting(
            Optional.of(found.taskId()), found.eligible(), found.candidates(),
            found.claimedBy())),
        Optional.empty(), references));
  }

  private void writeClosing(PathExplanationRun run,
      PathExplanationRun.Closing closing) {
    statements.add(new PathExplanation.Statement(StatementKind.CLOSING,
        Optional.empty(), Optional.empty(), Optional.empty(), List.of(),
        List.of(), Optional.empty(), Optional.empty(), Optional.empty(),
        Optional.of(closing.cause()), List.of(runReference(run.runId()))));
  }

  private void writeLinks(PathExplanationRun run) {
    run.parentRunId().ifPresent(parent -> linkedRuns
        .add(new PathExplanation.LinkedRun(PathExplanation.LinkKind.PARENT,
            parent, Optional.empty())));
    run.migratedFrom().ifPresent(before -> {
      linkedRuns.add(new PathExplanation.LinkedRun(
          PathExplanation.LinkKind.MIGRATED_FROM, before, Optional.empty()));
      limitations.add(new PathExplanation.Limitation(
          LimitationCode.MIGRATED_RUN, Optional.empty(),
          Optional.of(runReference(before))));
    });
    sources.facts().forEach(fact -> fact.childRunId().ifPresent(
        child -> linkChild(child, fact.step().orElse(null))));
  }

  private void linkChild(String child, String step) {
    boolean known = linkedRuns.stream()
        .anyMatch(linked -> linked.runId().equals(child));
    if (known) {
      return;
    }
    linkedRuns.add(new PathExplanation.LinkedRun(
        PathExplanation.LinkKind.CHILD, child, Optional.ofNullable(step)));
    limitations.add(new PathExplanation.Limitation(
        LimitationCode.CHILD_RUN_NOT_EXPLAINED, Optional.ofNullable(step),
        Optional.of(runReference(child))));
    actions.add(new PathExplanation.Action(EXPLAIN_RUN, Optional.empty(),
        Optional.empty(), Optional.empty(), Optional.of(child)));
  }

  private void proposeAdjustment(PathExplanationRun run, String step) {
    actions.add(new PathExplanation.Action(PROPOSE_ADJUSTMENT,
        Optional.empty(), Optional.of(run.processId()),
        Optional.of(RunRefs.idOf(step)), Optional.empty()));
  }

  private void writeGaps() {
    if (sources.run().isPresent() && sources.version().isEmpty()) {
      limit(LimitationCode.DEFINITION_UNAVAILABLE, null);
    }
    if (sources.timelineTruncated()) {
      limit(LimitationCode.TIMELINE_TRUNCATED, null);
    }
    if (sources.tasksTruncated()) {
      limit(LimitationCode.TASKS_TRUNCATED, null);
    }
    sources.unavailable().stream().sorted()
        .map(PathExplanation.Limitation::silent)
        .forEach(limitations::add);
  }

  private void limit(LimitationCode code, String step) {
    limitations.add(new PathExplanation.Limitation(code,
        Optional.ofNullable(step), Optional.empty()));
  }

  private static Reference runReference(String runId) {
    return new Reference(ReferenceKind.RUN, runId);
  }

  private static Reference versionReference(PathExplanationRun run) {
    return new Reference(ReferenceKind.VERSION,
        String.valueOf(run.processVersion()));
  }
}
