import { act, renderHook } from '@testing-library/react';
import {
  type ConnectionState,
  type FinalConnectionState,
  type HandleType,
  type InternalNode,
  ReactFlowProvider,
  useReactFlowStoreApi,
} from '@xyflow/react';

import { drawnBlock } from './edges/drawn-block-test-kit';
import type { Graph, GraphNode, LinkData, Point } from './model/blocks';
import type { LabeledEdge } from './model/editing';
import { block, link, sequentialIds } from './model/test-graph';
import type { ProcessEdge, ProcessNode } from './process-graph';
import { useAnchoredConnections } from './use-anchored-connections';
import { useProcessEditor } from './use-process-editor';

const NO_CONNECTION: FinalConnectionState = {
  isValid: null,
  from: null,
  fromHandle: null,
  fromPosition: null,
  fromNode: null,
  to: null,
  toHandle: null,
  toPosition: null,
  toNode: null,
  pointer: null,
};

const LINK = {
  source: 'a',
  target: 'b',
  sourceHandle: 'out',
  targetHandle: 'in',
};

const RIGHT_MIDDLE = { side: 'right', at: 0.5 } as const;
const LEFT_QUARTER = { side: 'left', at: 0.25 } as const;

/** O ponto de ligação e um lugar do lado esquerdo do bloco desenhado em (400, 300), de 200 por 80. */
const HANDLE: Point = { x: 500, y: 300 };
const ON_LEFT_QUARTER: Point = { x: 398, y: 320 };

/** Duas etapas; com `data`, já ligadas por uma conexão com esses dados. */
function twoSteps(data?: LinkData): Graph<GraphNode, LabeledEdge> {
  return {
    nodes: [block({ id: 'a', type: 'task' }), block({ id: 'b', type: 'task' })],
    edges:
      data === undefined
        ? []
        : [{ ...link({ source: 'a', target: 'b' }), data }],
  };
}

function setup(initial: Graph<GraphNode, LabeledEdge>) {
  const createId = sequentialIds('new');
  const { result } = renderHook(
    () => {
      const editor = useProcessEditor({ initial, createId });
      const connections = useAnchoredConnections(editor);
      const store = useReactFlowStoreApi<ProcessNode, ProcessEdge>();
      return { editor, connections, store };
    },
    { wrapper: ReactFlowProvider },
  );
  return result;
}

type Result = ReturnType<typeof setup>;

interface DragParams {
  readonly result: Result;
  /** O papel do ponto de onde o arraste parte: a ponta que fica parada. */
  readonly fixed: HandleType;
  readonly pointer: Point;
}

/** O React Flow no fim de um arraste, com a ponta sobre o bloco desenhado em (400, 300). */
function dragOver({ result, fixed, pointer }: DragParams) {
  const connection = {
    inProgress: true,
    isValid: true,
    fromHandle: { type: fixed },
    toNode: drawnBlock({ id: 'b', x: 400, y: 300, width: 200, height: 80 }),
    toHandle: HANDLE,
    pointer,
  };
  act(() =>
    result.current.store.connectionStore.setState({
      connection: connection as unknown as ConnectionState<
        InternalNode<ProcessNode>
      >,
    }),
  );
}

function lastEdge(result: Result): ProcessEdge {
  const edge = result.current.editor.graph.edges.at(-1);
  if (edge === undefined) {
    throw new Error('nenhuma conexão no desenho');
  }
  return edge;
}

describe('useAnchoredConnections: ligar', () => {
  it('prende a chegada onde a ponta foi solta, num passo só do desfazer', () => {
    const result = setup(twoSteps());
    dragOver({ result, fixed: 'source', pointer: ON_LEFT_QUARTER });

    act(() => result.current.connections.onConnect(LINK));

    expect(lastEdge(result)).toMatchObject({
      ...LINK,
      data: { anchors: { target: LEFT_QUARTER } },
    });

    act(() => result.current.editor.undo());
    expect(result.current.editor.graph.edges).toHaveLength(0);

    act(() => result.current.editor.redo());
    expect(lastEdge(result).data?.anchors).toEqual({ target: LEFT_QUARTER });
  });

  it('prende a saída quando o arraste parte da entrada', () => {
    const result = setup(twoSteps());
    dragOver({ result, fixed: 'target', pointer: ON_LEFT_QUARTER });

    act(() => result.current.connections.onConnect(LINK));

    expect(lastEdge(result).data?.anchors).toEqual({ source: LEFT_QUARTER });
  });

  it('liga sem lugar escolhido quando a ponta cai no ponto de ligação', () => {
    const result = setup(twoSteps());
    dragOver({ result, fixed: 'source', pointer: HANDLE });

    act(() => result.current.connections.onConnect(LINK));

    expect(lastEdge(result)).not.toHaveProperty('data');
  });

  it('liga sem lugar escolhido na conexão feita por dois cliques', () => {
    const result = setup(twoSteps());

    act(() => result.current.connections.onConnect(LINK));

    expect(lastEdge(result)).not.toHaveProperty('data');
  });
});

describe('useAnchoredConnections: religar', () => {
  const NAMED = { label: 'Segue', anchors: { source: RIGHT_MIDDLE } };

  it('prende a ponta movida e mantém o nome e a outra ponta', () => {
    const result = setup(twoSteps(NAMED));
    dragOver({ result, fixed: 'source', pointer: ON_LEFT_QUARTER });

    act(() => result.current.connections.onReconnect(lastEdge(result), LINK));

    expect(lastEdge(result).data).toEqual({
      label: 'Segue',
      anchors: { source: RIGHT_MIDDLE, target: LEFT_QUARTER },
    });

    act(() => result.current.editor.undo());
    expect(lastEdge(result).data).toEqual(NAMED);
  });

  it('move a saída pela borda do mesmo bloco', () => {
    const result = setup(twoSteps(NAMED));
    dragOver({ result, fixed: 'target', pointer: ON_LEFT_QUARTER });

    act(() => result.current.connections.onReconnect(lastEdge(result), LINK));

    expect(lastEdge(result).data?.anchors).toEqual({ source: LEFT_QUARTER });
  });

  it('solta a ponta levada de volta ao ponto de ligação', () => {
    const result = setup(twoSteps({ anchors: { target: LEFT_QUARTER } }));
    dragOver({ result, fixed: 'source', pointer: HANDLE });

    act(() => result.current.connections.onReconnect(lastEdge(result), LINK));

    expect(lastEdge(result).data).toBeUndefined();
  });

  it('não mexe nos dados quando não há ponta sendo arrastada', () => {
    const result = setup(twoSteps(NAMED));

    act(() => result.current.connections.onReconnect(lastEdge(result), LINK));

    expect(lastEdge(result).data).toEqual(NAMED);
  });

  it('diz qual conexão está mudando de ponta só durante o arraste', () => {
    const result = setup(twoSteps(NAMED));
    const edge = lastEdge(result);

    expect(result.current.connections.reconnecting).toBeNull();

    act(() => result.current.connections.onReconnectStart(null, edge));
    expect(result.current.connections.reconnecting).toBe(edge);

    act(() =>
      result.current.connections.onReconnectEnd(
        null,
        edge,
        'target',
        NO_CONNECTION,
      ),
    );
    expect(result.current.connections.reconnecting).toBeNull();
  });
});
