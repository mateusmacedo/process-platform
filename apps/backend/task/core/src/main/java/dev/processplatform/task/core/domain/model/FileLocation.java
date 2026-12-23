package dev.processplatform.task.core.domain.model;

import java.util.Objects;

import dev.processplatform.process.graph.domain.model.FileReference;

/** Onde o conteúdo de um arquivo enviado numa tarefa está guardado. */
public record FileLocation(WorkspaceId workspace, TaskId task, String fileId) {

  public FileLocation {
    Objects.requireNonNull(workspace, "workspace");
    Objects.requireNonNull(task, "task");
    Texts.require(fileId, "o id do arquivo");
  }

  public static FileLocation of(WorkspaceId workspace, FileReference file) {
    return new FileLocation(workspace, new TaskId(file.taskId()),
        file.fileId());
  }
}
