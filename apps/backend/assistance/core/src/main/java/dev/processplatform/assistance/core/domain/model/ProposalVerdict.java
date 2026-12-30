package dev.processplatform.assistance.core.domain.model;

/** A proposta aceita, ou o motivo da recusa dela; nunca os dois. */
public record ProposalVerdict(Proposal proposal, SuggestionFailure refusal) {

  static ProposalVerdict accepted(Proposal proposal) {
    return new ProposalVerdict(proposal, null);
  }

  static ProposalVerdict refused(SuggestionFailure reason) {
    return new ProposalVerdict(null, reason);
  }

  public boolean isAccepted() {
    return refusal == null;
  }
}
