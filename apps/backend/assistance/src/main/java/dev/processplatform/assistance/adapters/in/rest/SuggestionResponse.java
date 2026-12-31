package dev.processplatform.assistance.adapters.in.rest;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionPart;
import dev.processplatform.assistance.core.domain.model.SuggestionStatus;

/**
 * A sugestão, as partes dela e, quando pronta, a proposta conferida.
 *
 * @param testAnswer
 *          a resposta vem do adaptador de teste, e não de um fornecedor
 * @param stage
 *          a etapa, só enquanto aguarda
 * @param stageTool
 *          a ferramenta consultada, só na etapa {@code consulting}
 * @param revision
 *          a mesma do registro de mudanças, que cresce a cada mudança visível
 * @param deadline
 *          até quando se espera a resposta, em ISO 8601
 * @param proposal
 *          só na pronta: quem a lê não refaz as revisões das partes
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record SuggestionResponse(String id, String status, boolean partial,
    String failure, String unknownData, boolean testAnswer,
    @Schema(enumeration = {
        "queued",
        "reading", "consulting", "assembling", "checking"}) String stage,
    String stageTool, long revision, String deadline,
    List<PartView> parts, ProposalView proposal) {

  static SuggestionResponse of(Suggestion suggestion,
      List<SuggestionPart> parts, boolean testAnswer) {
    return new SuggestionResponse(suggestion.id().value(),
        suggestion.status().value(),
        suggestion.proposal() != null && suggestion.proposal().partial(),
        suggestion.failure() == null ? null : suggestion.failure().value(),
        suggestion.unknownData() == null
            ? null
            : suggestion.unknownData().key(),
        testAnswer,
        suggestion.isPending() ? suggestion.activity().stage().value() : null,
        suggestion.isPending() ? suggestion.activity().tool() : null,
        suggestion.activity().revision(), suggestion.deadline().toString(),
        parts.stream().map(PartView::of).toList(), proposalOf(suggestion));
  }

  private static ProposalView proposalOf(Suggestion suggestion) {
    return suggestion.status() == SuggestionStatus.READY
        && suggestion.proposal() != null
            ? ProposalView.of(suggestion.proposal())
            : null;
  }
}
