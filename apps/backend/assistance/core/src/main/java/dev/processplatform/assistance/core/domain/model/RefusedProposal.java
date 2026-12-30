package dev.processplatform.assistance.core.domain.model;

/**
 * Interrompe a conferência na primeira regra que a proposta quebra. Não sai do
 * pacote: quem confere recebe um {@link ProposalVerdict}.
 */
final class RefusedProposal extends RuntimeException {

  private static final long serialVersionUID = 1L;

  private final SuggestionFailure reason;

  RefusedProposal(SuggestionFailure reason) {
    super(reason.value());
    this.reason = reason;
  }

  SuggestionFailure reason() {
    return reason;
  }
}
