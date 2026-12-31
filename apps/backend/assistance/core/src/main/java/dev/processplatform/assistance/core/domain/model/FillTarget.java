package dev.processplatform.assistance.core.domain.model;

/** O campo de uma tarefa que a pessoa quer preencher. */
public record FillTarget(String taskId, String fieldId) {

  public FillTarget {
    taskId = Identifier.of(taskId, "a tarefa");
    fieldId = Identifier.of(fieldId, "o campo");
  }
}
