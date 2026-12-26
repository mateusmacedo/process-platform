package dev.processplatform.run.worker.adapters.in.engine;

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
    String correlationId, List<Reference> references)
    implements
      CorrelatedInput {

  public DirectoryLookup {
    references = List.copyOf(references);
  }
}
