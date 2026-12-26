import { act, render, screen } from '@testing-library/react';
import {
  type ConnectionState,
  type FinalConnectionState,
  type InternalNode,
  type ReactFlowProps,
  ReactFlowProvider,
  type ReactFlowStoreApi,
  useReactFlowStoreApi,
} from '@xyflow/react';

import { drawnBlock } from './edges/drawn-block-test-kit';
import { useReconnectingEdge } from './edges/reconnecting-edge-context';
import type { Graph, GraphNode, Point } from './model/blocks';
import type { LabeledEdge } from './model/editing';
import { block, link, sequentialIds } from './model/test-graph';
import { ProcessCanvas } from './process-canvas';
import type { ProcessEdge, ProcessNode } from './process-graph';
import {
  type ProcessEditorState,
  useProcessEditor,
} from './use-process-editor';

type CanvasProps = ReactFlowProps<ProcessNode, ProcessEdge>;
type CanvasStore = ReactFlowStoreApi<ProcessNode, ProcessEdge>;

/** O que o canvas entregou ao React Flow, o estado dele e o do editor, na última vez em que foram desenhados. */
interface Drawn {
  props: CanvasProps;
  store: CanvasStore;
  editor: ProcessEditorState;
}

const drawn = {} as Drawn;

/** O lugar do React Flow: guarda as props e mostra a conexão que os blocos e a linha recebem. */
function FlowProbe(props: Readonly<CanvasProps>) {
  drawn.props = props;
  drawn.store = useReactFlowStoreApi<ProcessNode, ProcessEdge>();
  const reconnecting = useReconnectingEdge();
  return <output>{reconnecting?.id ?? 'nenhuma'}</output>;
}

vi.mock('@xyflow/react', async (importOriginal) => ({
  ...(await importOriginal<object>()),
  ReactFlow: (props: Readonly<CanvasProps>) => <FlowProbe {...props} />,
}));

const LEFT_QUARTER = { side: 'left', at: 0.25 } as const;
const HANDLE: Point = { x: 500, y: 300 };

const twoSteps: Graph<GraphNode, LabeledEdge> = {
  nodes: [
    block({ id: 'a', type: 'task' }),
    block({ id: 'b', type: 'task' }),
    block({ id: 'c', type: 'task' }),
  ],
  edges: [link({ source: 'a', target: 'b' })],
};

const createId = sequentialIds('new');
const onRequestPick = vi.fn();

type DrawnGraph = Graph<GraphNode, LabeledEdge>;

interface CanvasParams {
  readonly initial: DrawnGraph;
}

function Canvas({ initial }: CanvasParams) {
  const editor = useProcessEditor({ initial, createId });
  drawn.editor = editor;
  return <ProcessCanvas editor={editor} onRequestPick={onRequestPick} />;
}

function renderCanvas(initial: DrawnGraph = twoSteps) {
  render(
    <ReactFlowProvider>
      <Canvas initial={initial} />
    </ReactFlowProvider>,
  );
}

/** Uma ponta que sai de uma saída, sobre o lado esquerdo do bloco `id`, desenhado em (400, 300), de 200 por 80. */
function dragOverLeftSide(id: string) {
  const connection = {
    inProgress: true,
    isValid: true,
    fromHandle: { type: 'source' },
    toNode: drawnBlock({ id, x: 400, y: 300, width: 200, height: 80 }),
    toHandle: HANDLE,
    pointer: { x: 398, y: 320 },
  };
  act(() =>
    drawn.store.connectionStore.setState({
      connection: connection as unknown as ConnectionState<
        InternalNode<ProcessNode>
      >,
    }),
  );
}

function firstEdge(): ProcessEdge {
  const [edge] = drawn.props.edges ?? [];
  if (edge === undefined) {
    throw new Error('o canvas não recebeu conexão');
  }
  return edge;
}

/** Solta numa área vazia a ligação puxada da saída do bloco `id`. */
function dropOnPane(id: string) {
  const end = drawn.props.onConnectEnd as unknown as (
    event: MouseEvent,
    state: unknown,
  ) => void;
  const fromNode = drawn.props.nodes?.find((node) => node.id === id);
  act(() =>
    end(new MouseEvent('mouseup', { clientX: 10, clientY: 10 }), {
      isValid: null,
      toNode: null,
      fromNode,
      fromHandle: { id: 'out', type: 'source' },
    }),
  );
}

describe('ProcessCanvas: ligação solta numa área vazia', () => {
  it('oferece o bloco seguinte da etapa, e nada para o objeto de dados', () => {
    onRequestPick.mockClear();
    renderCanvas({
      nodes: [...twoSteps.nodes, block({ id: 'd', type: 'data-object' })],
      edges: [],
    });

    dropOnPane('d');
    expect(onRequestPick).not.toHaveBeenCalled();

    dropOnPane('a');
    expect(onRequestPick).toHaveBeenCalledWith(
      expect.objectContaining({ purpose: 'output', source: 'a' }),
    );
  });
});

describe('ProcessCanvas: pontas presas na borda', () => {
  it('grava onde a ponta da conexão nova foi solta e a entrega ao canvas', () => {
    renderCanvas();
    dragOverLeftSide('c');

    act(() =>
      drawn.props.onConnect?.({
        source: 'b',
        target: 'c',
        sourceHandle: 'out',
        targetHandle: 'in',
      }),
    );

    expect(drawn.props.edges?.at(-1)).toMatchObject({
      source: 'b',
      target: 'c',
      data: { anchors: { target: LEFT_QUARTER } },
    });
  });

  it('diz aos blocos qual conexão muda de ponta e grava o lugar novo', () => {
    renderCanvas();
    const edge = firstEdge();
    const start = drawn.props.onReconnectStart as unknown as (
      event: null,
      edge: ProcessEdge,
    ) => void;
    const end = drawn.props.onReconnectEnd as unknown as (
      event: null,
      edge: ProcessEdge,
      handleType: 'source',
      state: Partial<FinalConnectionState>,
    ) => void;

    act(() => start(null, edge));
    expect(screen.getByRole('status').textContent).toBe(edge.id);

    dragOverLeftSide('b');
    act(() =>
      drawn.props.onReconnect?.(edge, {
        source: 'a',
        target: 'b',
        sourceHandle: 'out',
        targetHandle: 'in',
      }),
    );
    act(() => end(null, edge, 'source', { isValid: true }));

    expect(screen.getByRole('status').textContent).toBe('nenhuma');
    expect(firstEdge().data).toEqual({ anchors: { target: LEFT_QUARTER } });
    expect(drawn.editor.refusal).toBeNull();
  });
});
