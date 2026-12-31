package dev.processplatform.assistance.adapters.out.rest;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import jakarta.enterprise.context.ApplicationScoped;

import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.jboss.logging.Logger;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.assistance.core.domain.model.PathExplanationFact;
import dev.processplatform.assistance.core.domain.model.PathExplanationPage;
import dev.processplatform.assistance.core.domain.model.PathExplanationRun;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.ExplainedRuns;

import io.smallrye.mutiny.Uni;

/** Lê as execuções no {@code run}. */
@ApplicationScoped
public class ExplainedRunsAdapter implements ExplainedRuns {

  private static final Logger LOG = Logger
      .getLogger(ExplainedRunsAdapter.class);
  private static final String SERVICE = "run";
  private static final int CARD_RUN_PAGES = 10;

  private final RunClient client;
  private final ExplanationQueries queries;

  ExplainedRunsAdapter(@RestClient RunClient client,
      ExplanationQueries queries) {
    this.client = client;
    this.queries = queries;
  }

  @Override
  public Uni<Optional<String>> latestOf(WorkspaceId workspace, String cardId) {
    return latestFrom(workspace, cardId, null, Optional.empty(), 1);
  }

  // WHY: o run lista as execuções do cartão da mais antiga para a mais nova, e
  // a mais recente é a última da última página. Passar do teto é falha, para
  // não apresentar uma execução antiga como a mais recente. A última página
  // pode vir vazia, porque o cursor sai de toda página cheia: vale a última
  // execução já vista.
  private Uni<Optional<String>> latestFrom(WorkspaceId workspace,
      String cardId, String cursor, Optional<String> seen, int page) {
    return queries
        .askSource(SERVICE, caller -> client
            .ofCard(caller, workspace.value(), cardId, cursor)
            .map(ExplainedRunsAdapter::runIdsOf))
        .flatMap(runs -> {
          Optional<String> latest = lastOf(runs.items()).or(() -> seen);
          Optional<String> next = runs.next();
          if (next.isEmpty()) {
            return Uni.createFrom().item(latest);
          }
          if (page == CARD_RUN_PAGES) {
            LOG.warnf("Source query failed service=%s reason=too_many_runs",
                SERVICE);
            return Uni.createFrom().failure(new IllegalStateException(
                "Execuções demais no cartão"));
          }
          return latestFrom(workspace, cardId, next.get(), latest,
              page + 1);
        });
  }

  private static PathExplanationPage<String> runIdsOf(RunClient.Runs runs) {
    return new PathExplanationPage<>(
        runs.items().stream().map(RunClient.RunId::runId).toList(),
        Optional.ofNullable(runs.nextCursor()));
  }

  private static Optional<String> lastOf(List<String> runIds) {
    return runIds.isEmpty()
        ? Optional.empty()
        : Optional.of(runIds.get(runIds.size() - 1));
  }

  @Override
  public Uni<PathExplanationRun> view(WorkspaceId workspace, String runId) {
    return queries
        .askSource(SERVICE, caller -> client
            .run(caller, workspace.value(), runId)
            .map(ExplainedRunsAdapter::runOf));
  }

  @Override
  public Uni<PathExplanationPage<PathExplanationFact>> timeline(
      WorkspaceId workspace, String runId, Optional<String> cursor) {
    return queries
        .askSource(SERVICE, caller -> client
            .timeline(caller, workspace.value(), runId, cursor.orElse(null))
            .map(ExplainedRunsAdapter::factsOf));
  }

  private static PathExplanationPage<PathExplanationFact> factsOf(
      RunClient.Timeline timeline) {
    return new PathExplanationPage<>(
        timeline.items().stream().map(ExplainedRunsAdapter::factOf).toList(),
        Optional.ofNullable(timeline.nextCursor()));
  }

  private static PathExplanationRun runOf(RunClient.Run run) {
    return new PathExplanationRun(run.runId(), run.cardId(), run.processId(),
        run.processVersion(), dataOf(run.data()),
        run.stepStates() == null
            ? List.of()
            : listOf(run.stepStates().takenExits()),
        listOf(run.activations()).stream()
            .map(ExplainedRunsAdapter::activationOf).toList(),
        Optional.ofNullable(run.start())
            .map(start -> new PathExplanationRun.Start(start.step(),
                start.stepName())),
        Optional.ofNullable(run.closing()).map(ExplainedRunsAdapter::closingOf),
        Optional.ofNullable(run.parentRunId()),
        Optional.ofNullable(run.migratedFrom()));
  }

  private static Map<String, PathExplanationRun.StepData> dataOf(
      Map<String, RunClient.StepData> data) {
    if (data == null) {
      return Map.of();
    }
    return data.entrySet().stream().collect(Collectors.toMap(
        Map.Entry::getKey, entry -> stepDataOf(entry.getValue())));
  }

  private static PathExplanationRun.StepData stepDataOf(
      RunClient.StepData data) {
    return new PathExplanationRun.StepData(mapOf(data.values()),
        Optional.ofNullable(data.exit()), Optional.ofNullable(data.note()),
        mapOf(data.inputs()), listOf(data.uncheckedFields()));
  }

  private static PathExplanationRun.Activation activationOf(
      RunClient.Activation activation) {
    return new PathExplanationRun.Activation(activation.activationId(),
        Optional.ofNullable(activation.taskId()), activation.step(),
        activation.stepName(), activation.waiting(),
        Optional.ofNullable(activation.incidentId()),
        Optional.ofNullable(activation.childRunId()));
  }

  private static PathExplanationRun.Closing closingOf(
      RunClient.Closing closing) {
    return new PathExplanationRun.Closing(closing.cause(),
        Optional.ofNullable(closing.reason()),
        Instant.parse(closing.closedAt()));
  }

  private static PathExplanationFact factOf(RunClient.Entry entry) {
    JsonNode body = entry.body();
    List<String> exits = new ArrayList<>();
    body.path("exits").forEach(exit -> exits.add(exit.asText()));
    return new PathExplanationFact(entry.eventId(), entry.type(),
        entry.actor(), Instant.parse(entry.occurredAt()),
        textOf(body, "activationId"), textOf(body, "step"),
        textOf(body, "stepName"), exits, textOf(body, "childRunId"));
  }

  private static Optional<String> textOf(JsonNode body, String field) {
    return Optional.ofNullable(body.path(field).textValue());
  }

  private static <T> List<T> listOf(List<T> values) {
    return values == null ? List.of() : values;
  }

  private static Map<String, Object> mapOf(Map<String, Object> values) {
    return values == null ? Map.of() : values;
  }
}
