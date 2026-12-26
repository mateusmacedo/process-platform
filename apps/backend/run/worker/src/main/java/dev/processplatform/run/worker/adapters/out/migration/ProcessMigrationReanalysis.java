package dev.processplatform.run.worker.adapters.out.migration;

import java.util.Optional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.process.cel.CelExpressionEngine;
import dev.processplatform.process.graph.domain.model.Interpreter;
import dev.processplatform.process.graph.domain.model.StepAssignee;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.run.core.domain.model.MigrationPlan;
import dev.processplatform.run.core.domain.model.ProcessGraphDataCheck;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.RunMigrationAnalyzer;
import dev.processplatform.run.core.domain.model.RunMigrationVerdict;
import dev.processplatform.run.core.domain.model.TimelineEntry;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.MigrationReanalysis;
import dev.processplatform.run.core.domain.port.out.ProcessVersions;
import dev.processplatform.run.core.domain.port.out.RunTimeline;
import dev.processplatform.run.worker.adapters.in.engine.MigrationVersions;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * A análise da execução pausada contra o plano, com os níveis da versão dela e
 * da de destino, e o responsável e os candidatos da tarefa aberta lidos da
 * linha do tempo.
 *
 * <p>
 * NOTE: a tarefa de pessoa aberta é a do despacho mais recente da linha do
 * tempo; o desenho não tem dois ramos de pessoa em paralelo (o analisador
 * recusa), então um só responsável basta.
 */
@ApplicationScoped
public class ProcessMigrationReanalysis implements MigrationReanalysis {

  private static final String TASK_DISPATCHED = "task.dispatched.v1";
  private static final int TIMELINE_PAGE = 100;
  private static final int TIMELINE_PAGES = 20;
  private static final ObjectMapper JSON = new ObjectMapper();

  private final ProcessVersions versions;
  private final MigrationVersions levels;
  private final RunTimeline timeline;
  private final ExpressionEngine expressions = new CelExpressionEngine();
  private final RunMigrationAnalyzer analyzer = new RunMigrationAnalyzer(
      new Interpreter(expressions), new ProcessGraphDataCheck(expressions));

  public ProcessMigrationReanalysis(ProcessVersions versions,
      MigrationVersions levels, RunTimeline timeline) {
    this.versions = versions;
    this.levels = levels;
    this.timeline = timeline;
  }

  @Override
  public Uni<RunMigrationVerdict> reanalyze(WorkspaceId workspace,
      MigrationPlan plan, ProcessRun run, RunMigrationAnalyzer.Phase phase,
      String correlationId) {
    return levels.levelOf(workspace, run.process(), correlationId)
        .flatMap(from -> levels
            .levelOf(workspace, plan.to(), correlationId).flatMap(to -> versions
                .find(workspace, plan.to(), correlationId)
                .flatMap(published -> dispatchOf(workspace, run.id(), null, 0)
                    .map(dispatch -> analyzer.analyze(
                        new RunMigrationAnalyzer.Input(run, from, to,
                            published != null && published.active(), plan,
                            dispatch.flatMap(
                                ProcessMigrationReanalysis::assigneeIn),
                            dispatch.flatMap(DispatchedCandidates::in)),
                        phase)))));
  }

  /** O corpo do despacho mais recente, quando há um. */
  private Uni<Optional<String>> dispatchOf(WorkspaceId workspace, RunId run,
      String cursor, int page) {
    return timeline.list(workspace,
        new RunTimeline.Listing(run, cursor, TIMELINE_PAGE))
        .flatMap(results -> {
          Optional<TimelineEntry> dispatched = results.entries().stream()
              .filter(entry -> TASK_DISPATCHED.equals(entry.type()))
              .findFirst();
          if (dispatched.isPresent()) {
            return Uni.createFrom().item(dispatched.map(TimelineEntry::body));
          }
          if (results.nextCursor() == null || page + 1 >= TIMELINE_PAGES) {
            return Uni.createFrom().item(Optional.<String>empty());
          }
          return dispatchOf(workspace, run, results.nextCursor(), page + 1);
        });
  }

  static Optional<StepAssignee> assigneeIn(String body) {
    try {
      JsonNode assignee = JSON.readTree(body).path("assignee");
      if (assignee.isMissingNode() || assignee.isNull()) {
        return Optional.empty();
      }
      JsonNode id = assignee.path("id");
      String value = id.isNull() || id.isMissingNode() ? null : id.asText();
      return StepAssignee.Kind.fromValue(assignee.path("kind").asText())
          .map(kind -> new StepAssignee(kind, value));
    } catch (JsonProcessingException unreadable) {
      return Optional.empty();
    }
  }
}
