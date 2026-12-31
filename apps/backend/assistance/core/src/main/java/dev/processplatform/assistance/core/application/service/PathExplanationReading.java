package dev.processplatform.assistance.core.application.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.assistance.core.domain.model.AssistancePermission;
import dev.processplatform.assistance.core.domain.model.PathExplanation;
import dev.processplatform.assistance.core.domain.model.PathExplanationCard;
import dev.processplatform.assistance.core.domain.model.PathExplanationFact;
import dev.processplatform.assistance.core.domain.model.PathExplanationPage;
import dev.processplatform.assistance.core.domain.model.PathExplanationRun;
import dev.processplatform.assistance.core.domain.model.PathExplanationSources;
import dev.processplatform.assistance.core.domain.model.PathExplanationTask;
import dev.processplatform.assistance.core.domain.model.WorkspaceGrants;
import dev.processplatform.assistance.core.domain.port.out.ExplainedRuns;
import dev.processplatform.assistance.core.domain.port.out.ExplainedTasks;
import dev.processplatform.assistance.core.domain.port.out.ExplainedVersions;
import dev.processplatform.process.graph.domain.model.Graph;
import io.smallrye.mutiny.Uni;

/**
 * As leituras opcionais de um pedido: cada fonte que falta vira "sem permissão"
 * ou "sem resposta", e nunca derruba a explicação. Vale para um pedido só.
 */
final class PathExplanationReading {

  record Ports(ExplainedRuns runs, ExplainedVersions versions,
      ExplainedTasks tasks) {
  }

  private record Timeline(List<PathExplanationFact> facts, boolean truncated) {
  }

  private record Tasks(List<PathExplanationTask> found, boolean truncated) {

    private static final Tasks NONE = new Tasks(List.of(), false);
  }

  private final ExplainPath.Command command;
  private final WorkspaceGrants granted;
  private final ReadingBudget budget;
  private final Ports ports;
  private final List<PathExplanation.Unreadable> unreadable = Collections
      .synchronizedList(new ArrayList<>());
  private final List<PathExplanation.Source> unavailable = Collections
      .synchronizedList(new ArrayList<>());

  PathExplanationReading(ExplainPath.Command command, WorkspaceGrants granted,
      ReadingBudget budget, Ports ports) {
    this.command = command;
    this.granted = granted;
    this.budget = budget;
    this.ports = ports;
  }

  Uni<PathExplanationSources> sourcesOf(PathExplanationCard card) {
    if (!allows(AssistancePermission.READ_EXECUTIONS,
        PathExplanation.Source.EXECUTION)) {
      return withoutRun(card);
    }
    return run().flatMap(found -> {
      if (found.isPresent()) {
        return withRun(card, ofThisCard(found.get()));
      }
      return couldNotReadTheRun()
          ? withoutRun(card)
          : Uni.createFrom().item(sources(card, Optional.empty(),
              new Timeline(List.of(), false), Optional.empty(), Tasks.NONE));
    });
  }

  private boolean couldNotReadTheRun() {
    return !unavailable.isEmpty() || !unreadable.isEmpty();
  }

  private PathExplanationRun ofThisCard(PathExplanationRun run) {
    if (!run.cardId().equals(command.cardId())) {
      throw AssistanceError.notFound();
    }
    return run;
  }

  private Uni<Optional<PathExplanationRun>> run() {
    if (command.runId().isPresent()) {
      return view(command.runId().get(), true);
    }
    return optional(PathExplanation.Source.EXECUTION,
        AssistancePermission.READ_EXECUTIONS,
        () -> ports.runs().latestOf(command.workspace(), command.cardId()))
        .flatMap(latest -> latest.flatMap(id -> id)
            .map(id -> view(id, false))
            .orElseGet(() -> Uni.createFrom().item(Optional.empty())));
  }

  private Uni<Optional<PathExplanationRun>> view(String runId,
      boolean askedFor) {
    return Uni.createFrom()
        .deferred(() -> ports.runs().view(command.workspace(), runId))
        .ifNoItem().after(budget.left()).fail()
        .map(Optional::of)
        .onFailure(failure -> !(askedFor && isNotFound(failure)))
        .recoverWithItem(failure -> {
          miss(PathExplanation.Source.EXECUTION,
              AssistancePermission.READ_EXECUTIONS, failure);
          return Optional.empty();
        });
  }

  private Uni<PathExplanationSources> withRun(PathExplanationCard card,
      PathExplanationRun run) {
    return Uni.combine().all()
        .unis(timeline(run.runId()), version(run), waitingTasks(run))
        .asTuple()
        .map(read -> sources(card, Optional.of(run), read.getItem1(),
            read.getItem2(), read.getItem3()));
  }

  private Uni<PathExplanationSources> withoutRun(PathExplanationCard card) {
    return openTasks(card)
        .map(tasks -> sources(card, Optional.empty(),
            new Timeline(List.of(), false), Optional.empty(), tasks));
  }

  private PathExplanationSources sources(PathExplanationCard card,
      Optional<PathExplanationRun> run, Timeline timeline,
      Optional<Graph> version, Tasks tasks) {
    return new PathExplanationSources(card, run, timeline.facts(),
        timeline.truncated(), version, tasks.found(), tasks.truncated(),
        List.copyOf(unreadable), unavailable.stream().distinct().toList());
  }

  private Uni<Timeline> timeline(String runId) {
    List<PathExplanationFact> facts = Collections
        .synchronizedList(new ArrayList<>());
    AtomicBoolean whole = new AtomicBoolean();
    return Uni.createFrom()
        .deferred(() -> pages(runId, Optional.empty(), 1, facts, whole))
        .ifNoItem().after(budget.leftForTimeline())
        .recoverWithItem(() -> {
          if (facts.isEmpty()) {
            unavailable.add(PathExplanation.Source.EXECUTION);
          }
          return null;
        })
        .onFailure().recoverWithItem(failure -> {
          miss(PathExplanation.Source.EXECUTION,
              AssistancePermission.READ_EXECUTIONS, failure);
          return null;
        })
        .map(done -> new Timeline(List.copyOf(facts), !whole.get()));
  }

  private Uni<Void> pages(String runId, Optional<String> cursor, int number,
      List<PathExplanationFact> facts, AtomicBoolean whole) {
    return ports.runs().timeline(command.workspace(), runId, cursor)
        .flatMap(page -> {
          facts.addAll(page.items());
          whole.set(page.next().isEmpty());
          if (page.next().isEmpty() || number == ExplainPath.TIMELINE_PAGES) {
            return Uni.createFrom().voidItem();
          }
          return pages(runId, page.next(), number + 1, facts, whole);
        });
  }

  private Uni<Optional<Graph>> version(PathExplanationRun run) {
    if (!allows(AssistancePermission.READ_PROCESSES,
        PathExplanation.Source.DEFINITION)) {
      return Uni.createFrom().item(Optional.empty());
    }
    return optional(PathExplanation.Source.DEFINITION,
        AssistancePermission.READ_PROCESSES,
        () -> ports.versions().read(command.workspace(), run.processId(),
            run.processVersion()));
  }

  private Uni<Tasks> waitingTasks(PathExplanationRun run) {
    if (!allows(AssistancePermission.READ_TASKS,
        PathExplanation.Source.TASKS)) {
      return Uni.createFrom().item(Tasks.NONE);
    }
    List<String> waiting = run.activations().stream()
        .flatMap(activation -> activation.taskId().stream()).distinct()
        .toList();
    if (waiting.isEmpty()) {
      return Uni.createFrom().item(Tasks.NONE);
    }
    List<Uni<Optional<PathExplanationTask>>> reads = waiting.stream()
        .limit(ExplainPath.WAITING_TASKS).map(this::task).toList();
    return Uni.join().all(reads).andFailFast()
        .map(found -> new Tasks(
            found.stream().flatMap(Optional::stream).toList(),
            waiting.size() > ExplainPath.WAITING_TASKS));
  }

  private Uni<Optional<PathExplanationTask>> task(String taskId) {
    return Uni.createFrom()
        .deferred(() -> ports.tasks().read(command.workspace(), taskId))
        .ifNoItem().after(budget.left()).fail()
        .map(Optional::of)
        .onFailure().recoverWithItem(failure -> {
          if (!isNotFound(failure)) {
            miss(PathExplanation.Source.TASKS, AssistancePermission.READ_TASKS,
                failure);
          }
          return Optional.empty();
        });
  }

  private Uni<Tasks> openTasks(PathExplanationCard card) {
    if (!allows(AssistancePermission.READ_TASKS,
        PathExplanation.Source.TASKS)) {
      return Uni.createFrom().item(Tasks.NONE);
    }
    List<PathExplanationTask> found = Collections
        .synchronizedList(new ArrayList<>());
    AtomicBoolean whole = new AtomicBoolean();
    return Uni.createFrom()
        .deferred(() -> openPages(card, Optional.empty(), 1, found, whole))
        .ifNoItem().after(budget.left()).fail()
        .onFailure().recoverWithItem(failure -> {
          miss(PathExplanation.Source.TASKS, AssistancePermission.READ_TASKS,
              failure);
          whole.set(true);
          return null;
        })
        .map(done -> new Tasks(List.copyOf(found), !whole.get()));
  }

  private Uni<Void> openPages(PathExplanationCard card,
      Optional<String> cursor, int number, List<PathExplanationTask> found,
      AtomicBoolean whole) {
    return ports.tasks().openOf(command.workspace(), card.boardId(), cursor)
        .flatMap(page -> {
          keepThoseOfTheCard(page, found);
          whole.set(page.next().isEmpty());
          if (page.next().isEmpty() || number == ExplainPath.TASK_PAGES) {
            return Uni.createFrom().voidItem();
          }
          return openPages(card, page.next(), number + 1, found, whole);
        });
  }

  private void keepThoseOfTheCard(
      PathExplanationPage<PathExplanationTask> page,
      List<PathExplanationTask> found) {
    page.items().stream()
        .filter(task -> task.cardId().equals(command.cardId()))
        .forEach(found::add);
  }

  private <T> Uni<Optional<T>> optional(PathExplanation.Source source,
      AssistancePermission permission, Supplier<Uni<T>> read) {
    return Uni.createFrom().deferred(read::get)
        .ifNoItem().after(budget.left()).fail()
        .map(item -> Optional.of(Objects.requireNonNull(item)))
        .onFailure().recoverWithItem(failure -> {
          miss(source, permission, failure);
          return Optional.empty();
        });
  }

  private boolean allows(AssistancePermission permission,
      PathExplanation.Source source) {
    if (granted.holds(permission)) {
      return true;
    }
    unreadable.add(new PathExplanation.Unreadable(source, permission));
    return false;
  }

  private void miss(PathExplanation.Source source,
      AssistancePermission permission, Throwable failure) {
    if (failure instanceof AssistanceError error
        && error.code() == AssistanceError.Code.FORBIDDEN) {
      unreadable.add(new PathExplanation.Unreadable(source, permission));
      return;
    }
    unavailable.add(source);
  }

  private static boolean isNotFound(Throwable failure) {
    return failure instanceof AssistanceError error
        && error.code() == AssistanceError.Code.NOT_FOUND;
  }
}
