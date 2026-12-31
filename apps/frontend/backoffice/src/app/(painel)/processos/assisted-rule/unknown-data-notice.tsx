import { CAlert } from '@coreui/react';

import { offeredSteps, upstreamIds } from '../model/data-catalog';
import { graphAt } from '../model/subprocess';
import type { AssistedRuleScope } from './assisted-rule-scope';
import { ruleFailureMessage } from './model/rule-texts';

interface AvailableParams {
  readonly scope: AssistedRuleScope;
  readonly nodeId: string;
}

function availableData({ scope, nodeId }: AvailableParams): string[] {
  const { editor, activityResult } = scope;
  const graph = graphAt({ root: editor.document.graph, path: editor.path });
  if (graph === undefined) {
    return [];
  }
  const upstream = upstreamIds({ graph, nodeId });
  const { declarations } = editor;
  return offeredSteps({ graph, activityResult, declarations })
    .filter((step) => step.nodeId === nodeId || upstream.has(step.nodeId))
    .flatMap((step) => step.data.map((item) => `${step.name}: ${item.label}`));
}

export interface UnknownDataNoticeProps extends AvailableParams {
  /** O que a pessoa pediu. */
  readonly text: string;
  /** O dado que a proposta citou, quando o serviço o informa. */
  readonly unknownData?: string;
}

/** O pedido citou um dado que não existe: mostra o que foi pedido e o que há. */
export function UnknownDataNotice({
  scope,
  nodeId,
  text,
  unknownData,
}: Readonly<UnknownDataNoticeProps>) {
  const available = availableData({ scope, nodeId });
  return (
    <CAlert color="danger" className="py-2 small">
      <p className="mb-1">{ruleFailureMessage('unknown_data')}</p>
      {unknownData === undefined ? null : (
        <p className="mb-1">{`O dado "${unknownData}" não existe.`}</p>
      )}
      <p className="mb-1">{`Seu pedido: "${text}"`}</p>
      {available.length === 0 ? null : (
        <p className="mb-0">{`Dados disponíveis: ${available.join(', ')}.`}</p>
      )}
    </CAlert>
  );
}
