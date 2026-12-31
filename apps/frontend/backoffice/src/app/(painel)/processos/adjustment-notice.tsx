import { useState } from 'react';

import type { GraphNode } from './model/blocks';
import { parseDocument } from './model/draft';
import type { AdjustmentRequest } from './process-address';
import type { DraftStore } from './use-draft';

const TITLE = 'Ajuste pedido a partir de uma explicação';

interface StepSearch {
  readonly nodes: readonly GraphNode[];
  readonly stepId: string;
}

// WHY: o endereço da etapa dentro de um subprocesso leva o caminho até ela (`sub/etapa`).
function stepName({ nodes, stepId }: StepSearch): string | undefined {
  const [head, ...rest] = stepId.split('/');
  const node = nodes.find((candidate) => candidate.id === head);
  if (node === undefined) {
    return undefined;
  }
  if (rest.length === 0) {
    return node.data.label;
  }
  const inner = node.data.process;
  return inner
    ? stepName({ nodes: inner.nodes, stepId: rest.join('/') })
    : undefined;
}

export interface AdjustmentNoticeProps {
  readonly request: AdjustmentRequest;
  readonly store: DraftStore;
}

/** Diz de onde veio o pedido de ajuste; nada vai ao modelo sem a pessoa escrever e enviar. */
export function AdjustmentNotice({
  request,
  store,
}: Readonly<AdjustmentNoticeProps>) {
  const [name] = useState(() => {
    const reading = parseDocument(store.load() ?? '');
    return reading === null
      ? undefined
      : stepName({
          nodes: reading.document.graph.nodes,
          stepId: request.stepId,
        });
  });
  const origin = request.version ? ` da versão ${request.version}` : '';
  const since = request.version ? ` desde a versão ${request.version}` : '';
  return (
    <div role="note" aria-label={TITLE} className="alert alert-info small">
      <strong className="d-block">{TITLE}</strong>
      {name === undefined
        ? `A etapa mudou${since}: ela não está mais neste rascunho.`
        : `Etapa ${name}, explicada${origin}. Descreva o ajuste na regra do bloco.`}
    </div>
  );
}
