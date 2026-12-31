package dev.processplatform.assistance.core.application.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import dev.processplatform.assistance.core.domain.model.PathExplanationFact;
import dev.processplatform.assistance.core.domain.model.PathExplanationPage;
import dev.processplatform.assistance.core.domain.model.PathExplanationRun;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.ExplainedRuns;
import io.smallrye.mutiny.Uni;

/**
 * As execuções no {@code run}: uma só, com a linha do tempo de uma página, que
 * o teste pode tornar sem fim ou parada depois da primeira.
 */
public final class FakeExplainedRuns implements ExplainedRuns {

  private final List<String> calls = new ArrayList<>();
  private PathExplanationRun run = PathSamples.run();
  private List<PathExplanationFact> facts = List.of(PathSamples
      .decided(PathSamples.EVENT, PathSamples.DECISION, "demais"));
  private RuntimeException failure;
  private RuntimeException timelineFailure;
  private boolean endlessTimeline;
  private boolean stalledAfterFirstPage;

  public List<String> calls() {
    return List.copyOf(calls);
  }

  public long timelineCalls() {
    return calls.stream().filter(call -> call.startsWith("timeline")).count();
  }

  public void holds(PathExplanationRun next) {
    run = next;
  }

  public void failWith(RuntimeException error) {
    failure = error;
  }

  public void failTheTimelineWith(RuntimeException error) {
    timelineFailure = error;
  }

  public void neverEndTheTimeline() {
    endlessTimeline = true;
  }

  public void stallAfterTheFirstPage() {
    stalledAfterFirstPage = true;
  }

  @Override
  public Uni<Optional<String>> latestOf(WorkspaceId workspace, String cardId) {
    calls.add("latestOf " + cardId);
    return answer(Optional.of(run.runId()));
  }

  @Override
  public Uni<PathExplanationRun> view(WorkspaceId workspace, String runId) {
    calls.add("view " + runId);
    return answer(run);
  }

  @Override
  public Uni<PathExplanationPage<PathExplanationFact>> timeline(
      WorkspaceId workspace, String runId, Optional<String> cursor) {
    calls.add("timeline " + cursor.orElse(""));
    if (timelineFailure != null) {
      return Uni.createFrom().failure(timelineFailure);
    }
    if (stalledAfterFirstPage && cursor.isPresent()) {
      return Uni.createFrom().nothing();
    }
    Optional<String> next = endlessTimeline || stalledAfterFirstPage
        ? Optional.of("page-" + calls.size())
        : Optional.empty();
    return answer(new PathExplanationPage<>(
        cursor.isPresent() ? List.of() : facts, next));
  }

  private <T> Uni<T> answer(T item) {
    return failure == null
        ? Uni.createFrom().item(item)
        : Uni.createFrom().failure(failure);
  }
}
