package dev.processplatform.process.graph.domain.model;

import java.util.Objects;

/**
 * O que a tarefa humana e a aprovação levam à pessoa além do formulário: a
 * apresentação do desenho e os dados do processo no escopo da etapa.
 */
public record TaskBrief(TaskPresentation presentation, TaskData data) {

  public TaskBrief {
    Objects.requireNonNull(presentation, "presentation");
    Objects.requireNonNull(data, "data");
  }
}
