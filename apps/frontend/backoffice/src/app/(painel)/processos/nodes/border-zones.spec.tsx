import { render } from '@testing-library/react';
import {
  type ConnectionState,
  type HandleType,
  type InternalNode,
  ReactFlowProvider,
  useReactFlowStoreApi,
} from '@xyflow/react';
import { useLayoutEffect } from 'react';

import { drawnBlock } from '../edges/drawn-block-test-kit';
import { ReconnectingEdgeProvider } from '../edges/reconnecting-edge-context';
import type { PortNode } from '../model/ports';
import { decisionBranches } from '../model/test-graph';
import type { ProcessEdge } from '../process-graph';
import { mockReactFlow } from '../react-flow-test-setup';
import { BorderZones } from './border-zones';

mockReactFlow();

const BLOCK_ID = 'block';
const OTHER_ID = 'other';

const TASK: PortNode = { type: 'task', data: { label: 'Conferir' } };
const DECISION: PortNode = {
  type: 'decision',
  data: { label: 'Aprovado?', branches: decisionBranches },
};

interface Drag {
  /** O bloco de onde o arraste parte. */
  readonly from: string;
  readonly handle: HandleType;
}

/** O estado do React Flow no meio de um arraste; só os campos que as faixas leem. */
function draggingFrom({ from, handle }: Drag): ConnectionState<InternalNode> {
  const connection = {
    inProgress: true,
    isValid: null,
    fromNode: drawnBlock({ id: from, x: 0, y: 0 }),
    fromHandle: { id: 'out', nodeId: from, type: handle },
    toNode: null,
    toHandle: null,
  };
  return connection as unknown as ConnectionState<InternalNode>;
}

interface DragInProgressProps {
  readonly drag: Drag;
}

function DragInProgress({ drag }: Readonly<DragInProgressProps>) {
  const { connectionStore } = useReactFlowStoreApi();
  useLayoutEffect(() => {
    connectionStore.setState({ connection: draggingFrom(drag) });
  }, [connectionStore, drag]);
  return null;
}

interface RenderZonesParams {
  readonly node: PortNode;
  readonly drag?: Drag;
  readonly reconnecting?: ProcessEdge;
}

/** As faixas do bloco `block`, na ordem em que a borda é percorrida. */
function renderZones({ node, drag, reconnecting }: RenderZonesParams) {
  const { container } = render(
    <ReactFlowProvider>
      <ReconnectingEdgeProvider value={reconnecting ?? null}>
        {drag ? <DragInProgress drag={drag} /> : null}
        <BorderZones id={BLOCK_ID} node={node} />
      </ReconnectingEdgeProvider>
    </ReactFlowProvider>,
  );
  return [...container.querySelectorAll<HTMLElement>('[data-border-side]')];
}

function handleIds(zones: readonly HTMLElement[]) {
  return new Set(zones.map((zone) => zone.dataset.handleid));
}

const ARRIVING: Drag = { from: OTHER_ID, handle: 'source' };
const LEAVING: Drag = { from: OTHER_ID, handle: 'target' };

describe('BorderZones', () => {
  it('não põe nada sobre a borda enquanto ninguém arrasta uma conexão', () => {
    expect(renderZones({ node: TASK })).toHaveLength(0);
  });

  it('aceita a chegada pelos quatro lados, no ponto de entrada do bloco', () => {
    const zones = renderZones({ node: TASK, drag: ARRIVING });

    expect(zones.map((zone) => zone.dataset.borderSide)).toEqual([
      'top',
      'right',
      'bottom',
      'left',
    ]);
    expect(handleIds(zones)).toEqual(new Set(['in']));
    for (const zone of zones) {
      expect(zone.classList.contains('target')).toBe(true);
      expect(zone.classList.contains('connectionindicator')).toBe(true);
      expect(zone.getAttribute('aria-hidden')).toBe('true');
    }
  });

  it('acompanha a figura de cada bloco: faixa no retângulo, metade no círculo e a forma inteira no losango', () => {
    const timer: PortNode = { type: 'timer', data: { label: 'Esperar' } };
    const bottomOfTopZone = (node: PortNode) =>
      renderZones({ node, drag: ARRIVING })[0]?.style.bottom;

    expect(bottomOfTopZone(TASK)).toBe('auto');
    expect(bottomOfTopZone(timer)).toBe('50%');
    expect(bottomOfTopZone(DECISION)).toBe('-12px');
  });

  it('não aceita a chegada no bloco de onde o arraste parte', () => {
    const drag: Drag = { from: BLOCK_ID, handle: 'source' };

    expect(renderZones({ node: TASK, drag })).toHaveLength(0);
  });

  it('não aceita a chegada no bloco que não tem entrada', () => {
    const start: PortNode = { type: 'start', data: { label: 'Início' } };

    expect(renderZones({ node: start, drag: ARRIVING })).toHaveLength(0);
  });

  it('aceita a origem no bloco de saída única', () => {
    const zones = renderZones({ node: TASK, drag: LEAVING });

    expect(zones).toHaveLength(4);
    expect(handleIds(zones)).toEqual(new Set(['out']));
    expect(zones.every((zone) => zone.classList.contains('source'))).toBe(true);
  });

  it('não aceita a origem no bloco sem saída', () => {
    const end: PortNode = { type: 'end', data: { label: 'Fim' } };

    expect(renderZones({ node: end, drag: LEAVING })).toHaveLength(0);
  });

  it('aceita as duas pontas em toda a volta do objeto de dados', () => {
    const order: PortNode = { type: 'data-object', data: { label: 'Pedido' } };

    const arriving = renderZones({ node: order, drag: ARRIVING });
    const leaving = renderZones({ node: order, drag: LEAVING });

    expect(arriving).toHaveLength(4);
    expect(handleIds(arriving)).toEqual(new Set(['in']));
    expect(leaving).toHaveLength(4);
    expect(handleIds(leaving)).toEqual(new Set(['out']));
  });

  it('não escolhe por qual ramo a conexão sai: isso é dos pontos com nome', () => {
    expect(renderZones({ node: DECISION, drag: LEAVING })).toHaveLength(0);
  });

  it('mantém o ramo da conexão que muda de lugar no próprio desvio', () => {
    const reconnecting: ProcessEdge = {
      id: 'yes-edge',
      source: BLOCK_ID,
      sourceHandle: 'yes',
      target: OTHER_ID,
    };

    const zones = renderZones({ node: DECISION, drag: LEAVING, reconnecting });

    expect(zones).toHaveLength(4);
    expect(handleIds(zones)).toEqual(new Set(['yes']));
  });
});
