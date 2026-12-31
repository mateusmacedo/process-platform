import type { SuggestionRequest } from '@/shared/api/assistance-contract';
import type { ProcessDocument } from '../../model/document';

/** O elemento selecionado cuja regra a pessoa descreve. */
export type RuleTarget =
  | {
      readonly kind: 'branch';
      readonly nodeId: string;
      readonly branchId: string;
    }
  | {
      readonly kind: 'field';
      readonly nodeId: string;
      readonly fieldId: string;
    }
  | { readonly kind: 'deadline'; readonly nodeId: string };

export interface RuleLocation {
  readonly document: ProcessDocument;
  /** Os subprocessos até o nível do elemento; vazio é a raiz. */
  readonly levelPath: readonly string[];
  readonly target: RuleTarget;
}

export type RuleRequest = Pick<SuggestionRequest, 'intent' | 'selection'>;

/** A intenção (`editBranch`, `editField` ou `editDeadline`) e a seleção do pedido sobre o elemento. */
export function ruleRequest(target: RuleTarget): RuleRequest {
  const { nodeId } = target;
  if (target.kind === 'branch') {
    const { branchId } = target;
    return { intent: 'editBranch', selection: { nodeId, branchId } };
  }
  if (target.kind === 'field') {
    const { fieldId } = target;
    return { intent: 'editField', selection: { nodeId, fieldId } };
  }
  return { intent: 'editDeadline', selection: { nodeId } };
}
