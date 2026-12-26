import { type RenderResult, render } from '@testing-library/react';
import { type NodeTypes, ReactFlowProvider } from '@xyflow/react';
import type { ComponentProps } from 'react';

import { type CanvasActions, CanvasActionsProvider } from '../canvas-actions';
import { DeclarationsProvider } from '../declarations-context';
import { IssuesProvider } from '../issues-context';
import type { BlockData, BlockKind } from '../model/blocks';
import type { Declarations } from '../model/declarations';
import type { ProcessIssue } from '../model/issues';
import { nodeTypes } from './node-types';

/** O id do bloco desenhado por `renderNode`. */
export const NODE_ID = 'block';

const NO_ACTIONS: CanvasActions = {
  openSubprocess: () => undefined,
  requestInsertOnEdge: () => undefined,
  explainConnection: () => null,
};

export interface RenderNodeParams {
  readonly type: BlockKind;
  readonly data?: Partial<BlockData>;
  readonly issues?: readonly ProcessIssue[];
  /** As definições do processo em que o bloco está. */
  readonly declarations?: Declarations;
}

/** Desenha um bloco sozinho, com o componente que o canvas usa para o tipo dele. */
export function renderNode({
  type,
  data,
  issues = [],
  declarations,
}: RenderNodeParams): RenderResult {
  const Component = nodeTypes[type];
  const props = {
    id: NODE_ID,
    type,
    data: { label: '', ...data },
  } as unknown as ComponentProps<NodeTypes[string]>;
  return render(
    <ReactFlowProvider>
      <CanvasActionsProvider value={NO_ACTIONS}>
        <IssuesProvider value={new Map([[NODE_ID, issues]])}>
          <DeclarationsProvider value={declarations}>
            <Component {...props} />
          </DeclarationsProvider>
        </IssuesProvider>
      </CanvasActionsProvider>
    </ReactFlowProvider>,
  );
}

/** O elemento do bloco com a classe; falha dizendo qual falta. */
export function partOf(container: HTMLElement, selector: string): HTMLElement {
  const part = container.querySelector<HTMLElement>(selector);
  if (part === null) {
    throw new Error(`O bloco não tem ${selector}.`);
  }
  return part;
}
