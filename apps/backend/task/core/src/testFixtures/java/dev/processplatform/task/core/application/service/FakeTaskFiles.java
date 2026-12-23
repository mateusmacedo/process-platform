package dev.processplatform.task.core.application.service;

import java.util.ArrayList;
import java.util.List;

import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.domain.model.TaskFile;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import dev.processplatform.task.core.domain.port.out.TaskFiles;
import io.smallrye.mutiny.Uni;

/** Os registros dos arquivos em memória. */
public class FakeTaskFiles implements TaskFiles {

  private final List<TaskFile> files = new ArrayList<>();
  private Runnable beforeAdding = () -> {
  };

  public void clear() {
    files.clear();
  }

  public void put(TaskFile file) {
    files.add(file);
  }

  public List<TaskFile> all() {
    return List.copyOf(files);
  }

  /** Outro pedido grava antes do próximo registro. */
  public void interfere(Runnable change) {
    beforeAdding = change;
  }

  @Override
  public Uni<List<TaskFile>> of(WorkspaceId workspace, TaskId task) {
    return Uni.createFrom().item(() -> files.stream()
        .filter(file -> file.location().workspace().equals(workspace)
            && file.location().task().equals(task))
        .toList());
  }

  @Override
  public Uni<Boolean> add(TaskFile file) {
    return Uni.createFrom().item(() -> {
      Runnable other = beforeAdding;
      beforeAdding = () -> {
      };
      other.run();
      if (files.stream().anyMatch(known -> known.id().equals(file.id()))) {
        return false;
      }
      if (files.size() >= MAX_PER_TASK) {
        throw TaskError.tooManyFiles("limite");
      }
      files.add(file);
      return true;
    });
  }
}
