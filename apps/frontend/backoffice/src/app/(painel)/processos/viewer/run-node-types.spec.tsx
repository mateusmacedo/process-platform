import { render, screen } from '@testing-library/react';
import { ReactFlowProvider } from '@xyflow/react';
import type { ComponentProps } from 'react';

import { CanvasActionsProvider } from '../canvas-actions';
import { IssuesProvider } from '../issues-context';
import { BLOCK_SPECS } from '../model/block-specs';
import type { BlockKind } from '../model/blocks';
import { nodeTypes } from '../nodes/node-types';
import { mockReactFlow } from '../react-flow-test-setup';
import { type LevelMarks, RunMarksProvider } from './run-marks-context';
import { runNodeTypes } from './run-node-types';

mockReactFlow();

const NODE_ID = 'block';

type NodeComponent = (typeof runNodeTypes)[string];

interface RenderParams {
  readonly Component: NodeComponent;
  readonly type: BlockKind;
  readonly marks?: Partial<LevelMarks>;
}

/** O bloco dentro do diagrama da execução, com as marcas pedidas. */
function renderInRun({ Component, type, marks }: RenderParams) {
  const props = {
    id: NODE_ID,
    type,
    data: { label: 'Conferir' },
  } as unknown as ComponentProps<NodeComponent>;
  const value = { nodes: new Map(), takenEdges: new Set<string>(), ...marks };
  return render(
    <ReactFlowProvider>
      <CanvasActionsProvider
        value={{
          openSubprocess: vi.fn(),
          requestInsertOnEdge: vi.fn(),
          explainConnection: () => null,
        }}
      >
        <IssuesProvider value={new Map()}>
          <RunMarksProvider value={value}>
            <Component {...props} />
          </RunMarksProvider>
        </IssuesProvider>
      </CanvasActionsProvider>
    </ReactFlowProvider>,
  );
}

describe('runNodeTypes', () => {
  it.each(BLOCK_SPECS.map((spec) => spec.kind))(
    'desenha %s na mesma forma do editor',
    (type) => {
      const inEditor = renderInRun({ Component: nodeTypes[type], type });
      const drawn = inEditor.container.innerHTML;
      inEditor.unmount();

      const inRun = renderInRun({ Component: runNodeTypes[type], type });

      expect(inRun.container.innerHTML).toBe(drawn);
    },
  );

  it('põe o selo com ícone e nome fora da forma, com o tamanho dela para ficar ao lado', () => {
    renderInRun({
      Component: runNodeTypes.decision,
      type: 'decision',
      marks: { nodes: new Map([[NODE_ID, 'active']]) },
    });

    const badge = screen.getByText('Etapa atual');

    expect(badge.querySelector('svg')).toBeTruthy();
    expect(badge.closest('.process-element')).toBeNull();
    expect(badge.style.getPropertyValue('--process-shape-width')).toBe('56px');
  });

  it.each(['human-task', 'approval'] as const)(
    'conta as instâncias de %s que se repete',
    (type) => {
      renderInRun({
        Component: runNodeTypes[type],
        type,
        marks: { progress: new Map([[NODE_ID, { done: 1, total: 3 }]]) },
      });

      expect(screen.getByText('1 de 3 instâncias')).toBeTruthy();
      expect(screen.getByText('Andamento das instâncias:')).toBeTruthy();
    },
  );

  it('mostra o andamento do Laço, também com o tamanho da forma', () => {
    renderInRun({
      Component: runNodeTypes.loop,
      type: 'loop',
      marks: { progress: new Map([[NODE_ID, { done: 1, total: 3 }]]) },
    });

    const progress = screen.getByText('1 de 3 passagens');

    expect(progress.style.getPropertyValue('--process-shape-width')).toBe(
      '56px',
    );
  });
});
