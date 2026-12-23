package dev.processplatform.task.core.application.service;

import java.util.List;
import java.util.Objects;

import dev.processplatform.process.graph.domain.model.FileReference;
import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.domain.model.FileContent;
import dev.processplatform.task.core.domain.model.FileLocation;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.TaskPermission;
import dev.processplatform.task.core.domain.model.WorkspaceGrants;
import dev.processplatform.task.core.domain.port.out.Grants;
import dev.processplatform.task.core.domain.port.out.People;
import dev.processplatform.task.core.domain.port.out.TaskFileContents;
import dev.processplatform.task.core.domain.port.out.Tasks;
import io.smallrye.mutiny.Uni;

/**
 * Entrega o arquivo que está na decisão de uma tarefa, a quem vê a tarefa com
 * {@code tasks:read} ou a quem acompanha execuções com
 * {@code executions:read}. O arquivo que a decisão não usa responde
 * {@code not_found}.
 */
public final class DownloadTaskFile {

  public record Download(String name, FileContent content) {
  }

  private final Grants grants;
  private final Callers callers;
  private final Tasks tasks;
  private final TaskFileContents contents;

  public DownloadTaskFile(Grants grants, People people, Tasks tasks,
      TaskFileContents contents) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.callers = new Callers(people);
    this.tasks = Objects.requireNonNull(tasks, "tasks");
    this.contents = Objects.requireNonNull(contents, "contents");
  }

  public Uni<Download> execute(TaskTarget target, String fileId) {
    Objects.requireNonNull(target, "target");
    Objects.requireNonNull(fileId, "fileId");
    return grants.in(target.workspace()).flatMap(granted -> {
      boolean followsRuns = granted.permissions()
          .contains(TaskPermission.EXECUTIONS_READ);
      if (!followsRuns) {
        granted.require(TaskPermission.READ);
      }
      return TaskLookup.require(tasks, target.workspace(), target.task())
          .flatMap(task -> visible(granted, task, followsRuns))
          .flatMap(task -> read(task, fileId));
    });
  }

  private Uni<HumanTask> visible(WorkspaceGrants granted, HumanTask task,
      boolean followsRuns) {
    if (followsRuns) {
      return Uni.createFrom().item(task);
    }
    return callers.seeing(granted, List.of(task)).map(caller -> {
      if (!task.isVisibleTo(caller)) {
        throw TaskLookup.missing();
      }
      return task;
    });
  }

  private Uni<Download> read(HumanTask task, String fileId) {
    FileReference file = DecisionFiles.referenced(task).stream()
        .filter(reference -> reference.fileId().equals(fileId)).findFirst()
        .orElseThrow(() -> TaskError.notFound("Arquivo não encontrado"));
    return contents.read(FileLocation.of(task.workspace(), file))
        .map(bytes -> new Download(file.name(), new FileContent(bytes)));
  }
}
