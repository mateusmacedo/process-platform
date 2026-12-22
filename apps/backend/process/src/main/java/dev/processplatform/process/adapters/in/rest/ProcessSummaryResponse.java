package dev.processplatform.process.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import com.fasterxml.jackson.annotation.JsonInclude;

import dev.processplatform.process.core.domain.model.ProcessDefinition;
import dev.processplatform.process.core.domain.model.ProcessSummary;

/**
 * O processo como a lista e as rotas de definição o devolvem.
 *
 * <p>
 * NOTE: {@code revision} é a versão gravada da definição, o mesmo valor do
 * {@code ETag}: o painel manda o {@code If-Match} direto da lista.
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record ProcessSummaryResponse(String id, String name,
    @Schema(nullable = true) String description, boolean archived,
    RevisionRef draftRevision, @Schema(nullable = true) Integer lastVersion,
    String updatedAt, long revision) {

  /** A revisão corrente do rascunho: o id (o {@code ETag} dele) e o número. */
  public record RevisionRef(String id, long number) {
  }

  static ProcessSummaryResponse of(ProcessSummary summary) {
    ProcessDefinition definition = summary.definition();
    return new ProcessSummaryResponse(definition.id().value(),
        definition.name(), definition.description(), definition.archived(),
        new RevisionRef(summary.draftRevision().id().value(),
            summary.draftRevision().number()),
        definition.latestVersion() == 0 ? null : definition.latestVersion(),
        summary.updatedAt().toString(), definition.revision().value());
  }
}
