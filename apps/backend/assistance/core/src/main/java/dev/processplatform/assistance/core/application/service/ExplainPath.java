package dev.processplatform.assistance.core.application.service;

import java.time.Clock;
import java.time.Duration;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.assistance.core.domain.model.AssistancePermission;
import dev.processplatform.assistance.core.domain.model.PathExplanation;
import dev.processplatform.assistance.core.domain.model.PathExplanationCard;
import dev.processplatform.assistance.core.domain.model.PathExplanationUnavailable;
import dev.processplatform.assistance.core.domain.model.WorkspaceGrants;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.ExplainedCards;
import dev.processplatform.assistance.core.domain.port.out.ExplainedRuns;
import dev.processplatform.assistance.core.domain.port.out.ExplainedTasks;
import dev.processplatform.assistance.core.domain.port.out.ExplainedVersions;
import dev.processplatform.assistance.core.domain.port.out.Grants;
import dev.processplatform.assistance.core.domain.port.out.SettingsStore;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import io.smallrye.mutiny.Uni;

/**
 * Explica o caminho de um cartão com o que está registrado, sem modelo, fila,
 * tabela nem gasto. Exige a chave do espaço ligada e {@code boards:read}; o
 * resto é opcional, e cada dono aplica a permissão dele.
 */
public final class ExplainPath {

  /** Sem {@code runId}, vale a execução mais recente do cartão. */
  public record Command(WorkspaceId workspace, String cardId,
      Optional<String> runId) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(cardId, "cardId");
      Objects.requireNonNull(runId, "runId");
    }
  }

  /** O prazo de todas as leituras e, dentro dele, o da linha do tempo. */
  public record Deadlines(Duration total, Duration timeline) {

    public static final Deadlines DEFAULT = new Deadlines(Duration.ofSeconds(8),
        Duration.ofSeconds(4));

    public Deadlines {
      Objects.requireNonNull(total, "total");
      Objects.requireNonNull(timeline, "timeline");
    }
  }

  /** De onde a explicação lê o que aconteceu com o cartão. */
  public record Sources(ExplainedCards cards, ExplainedRuns runs,
      ExplainedVersions versions, ExplainedTasks tasks) {

    public Sources {
      Objects.requireNonNull(cards, "cards");
      Objects.requireNonNull(runs, "runs");
      Objects.requireNonNull(versions, "versions");
      Objects.requireNonNull(tasks, "tasks");
    }
  }

  public static final int TIMELINE_PAGES = 10;
  public static final int TASK_PAGES = 5;
  public static final int WAITING_TASKS = 10;

  private final Grants grants;
  private final SettingsStore settings;
  private final ExplainedCards cards;
  private final ExplainedRuns runs;
  private final ExplainedVersions versions;
  private final ExplainedTasks tasks;
  private final ExpressionEngine expressions;
  private final Clock clock;
  private final Deadlines deadlines;

  public ExplainPath(Grants grants, SettingsStore settings,
      Sources sources, ExpressionEngine expressions, Clock clock,
      Deadlines deadlines) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.settings = Objects.requireNonNull(settings, "settings");
    this.cards = sources.cards();
    this.runs = sources.runs();
    this.versions = sources.versions();
    this.tasks = sources.tasks();
    this.expressions = Objects.requireNonNull(expressions, "expressions");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.deadlines = Objects.requireNonNull(deadlines, "deadlines");
  }

  public Uni<PathExplanation> execute(Command command) {
    return Uni.createFrom().deferred(() -> {
      ReadingBudget budget = ReadingBudget.startingNow(deadlines);
      return grants.in(command.workspace())
          .flatMap(granted -> allowed(command, granted))
          .flatMap(granted -> card(command, budget)
              .flatMap(card -> explain(command, granted, budget, card)));
    });
  }

  private Uni<WorkspaceGrants> allowed(Command command,
      WorkspaceGrants granted) {
    return settings.of(command.workspace()).map(current -> {
      current.requireEnabled();
      granted.require(AssistancePermission.READ_BOARDS);
      return granted;
    });
  }

  private Uni<PathExplanationCard> card(Command command,
      ReadingBudget budget) {
    return Uni.createFrom()
        .deferred(() -> cards.read(command.workspace(), command.cardId()))
        .ifNoItem().after(budget.left()).fail()
        .onFailure(failure -> !(failure instanceof AssistanceError))
        .transform(PathExplanationUnavailable::new);
  }

  private Uni<PathExplanation> explain(Command command,
      WorkspaceGrants granted, ReadingBudget budget,
      PathExplanationCard card) {
    PathExplanationReading reading = new PathExplanationReading(command,
        granted, budget,
        new PathExplanationReading.Ports(runs, versions, tasks));
    return reading.sourcesOf(card)
        .map(sources -> PathExplanation.of(sources, expressions,
            clock.instant()))
        .map(explanation -> granted
            .holds(AssistancePermission.UPDATE_PROCESSES)
                ? explanation
                : explanation.without(
                    PathExplanation.ActionKind.PROPOSE_ADJUSTMENT));
  }
}
