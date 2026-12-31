import type {
  SuggestionOperation,
  SuggestionPart,
} from '@/shared/api/assistance-contract';
import { toPartContent } from '@/shared/api/assistance-contract-readers';

export interface ProposalStep {
  /** O `seq` da parte que criou o passo; a revisão troca a operação e o trecho e mantém o `seq`. */
  readonly seq: number;
  readonly operation: SuggestionOperation;
  readonly sourceExcerpt: string;
}

/** As operações em vigor, na ordem de chegada, já com as revisões aplicadas; parte sem operação fica fora. */
export function proposalSteps(
  parts: readonly SuggestionPart[],
): readonly ProposalStep[] {
  const steps: ProposalStep[] = [];
  const indexBySeq = new Map<number, number>();
  for (const part of parts) {
    const [operation] = toPartContent(part.content).operations;
    if (operation === undefined) {
      continue;
    }
    const { sourceExcerpt } = part;
    const replaced = indexBySeq.get(part.replaces);
    if (replaced === undefined) {
      indexBySeq.set(part.seq, steps.length);
      steps.push({ seq: part.seq, operation, sourceExcerpt });
    } else {
      indexBySeq.set(part.seq, replaced);
      const { seq } = steps[replaced] as ProposalStep;
      steps[replaced] = { seq, operation, sourceExcerpt };
    }
  }
  return steps;
}
