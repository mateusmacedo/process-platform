package dev.processplatform.task.adapters.in.rest;

import dev.processplatform.task.core.domain.model.TaskFile;

/** O arquivo guardado: o id é o valor que a decisão manda no campo. */
public record TaskFileResponse(String fileId, String fieldId, String name,
    String mediaType, int size) {

  static TaskFileResponse of(TaskFile file) {
    return new TaskFileResponse(file.id(), file.fieldId(), file.name(),
        file.mediaType(), file.size());
  }
}
