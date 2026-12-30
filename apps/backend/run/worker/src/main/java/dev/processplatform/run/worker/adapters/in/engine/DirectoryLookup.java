package dev.processplatform.run.worker.adapters.in.engine;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

import dev.processplatform.run.worker.adapters.out.rest.DirectoryReferences.Reference;

/**
 * Os candidatos de uma tarefa que a atividade procura no diretório do
 * {@code access}, com a execução e a correlação de quem pede.
 *
 * <p>
 * NOTE: um valor pode ser o e-mail de uma pessoa, e por isso nenhum deles vai
 * para o log.
 */
public record DirectoryLookup(String workspaceId, String runId,
    String correlationId, List<Reference> references,
    @JsonInclude(JsonInclude.Include.NON_DEFAULT) boolean waiting)
    implements
      CorrelatedInput {

  public DirectoryLookup {
    references = List.copyOf(references);
  }

  public DirectoryLookup(String workspaceId, String runId,
      String correlationId, List<Reference> references) {
    this(workspaceId, runId, correlationId, references, false);
  }

  /** A mesma consulta, feita por quem já espera o {@code access}. */
  DirectoryLookup whileWaiting() {
    return new DirectoryLookup(workspaceId, runId, correlationId, references,
        true);
  }
}
