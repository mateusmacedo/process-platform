package dev.processplatform.assistance.core.application.service;

import java.util.ArrayList;
import java.util.List;

import dev.processplatform.assistance.core.domain.model.FillSamples;
import dev.processplatform.assistance.core.domain.model.FillTask;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.FillTasks;
import io.smallrye.mutiny.Uni;

/** A tarefa como o {@code task} a devolveria a quem pede. */
public final class FakeFillTasks implements FillTasks {

  private final List<String> calls = new ArrayList<>();
  private FillTask task = FillSamples.task();
  private RuntimeException failure;

  public List<String> calls() {
    return List.copyOf(calls);
  }

  public void answer(FillTask next) {
    task = next;
  }

  public void failWith(RuntimeException error) {
    failure = error;
  }

  @Override
  public Uni<FillTask> read(WorkspaceId workspace, String taskId) {
    calls.add("read " + taskId);
    return failure == null
        ? Uni.createFrom().item(task)
        : Uni.createFrom().failure(failure);
  }
}
