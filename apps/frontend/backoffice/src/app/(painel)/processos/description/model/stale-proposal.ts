/** O estado do editor no instante do pedido; seleção e zoom não entram. */
export interface ProposalBaseline {
  readonly revisionNumber: number;
  readonly editorChange: number;
  readonly levelPath: readonly string[];
}

export interface StaleProposalParams {
  readonly requested: ProposalBaseline;
  readonly current: ProposalBaseline;
}

/** Diferença em qualquer um dos três descarta a proposta. */
export function isStaleProposal({
  requested,
  current,
}: StaleProposalParams): boolean {
  return (
    requested.revisionNumber !== current.revisionNumber ||
    requested.editorChange !== current.editorChange ||
    JSON.stringify(requested.levelPath) !== JSON.stringify(current.levelPath)
  );
}
