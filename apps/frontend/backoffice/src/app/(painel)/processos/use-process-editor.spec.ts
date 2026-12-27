import { act, renderHook } from '@testing-library/react';
import {
  EdgeChangeset,
  type FinalConnectionState,
  NodeChangeset,
} from '@xyflow/react';
import { StrictMode } from 'react';

import type { StepField } from '@/shared/process/fields';

import type { Graph } from './model/blocks';
import { LANE_WIDTH, type Lane } from './model/document';
import { sampleProcess } from './model/sample-process';
import { block } from './model/test-graph';
import type { ProcessEdge, ProcessNode } from './process-graph';
import { useProcessEditor } from './use-process-editor';

function sequentialIds() {
  let next = 0;
  return () => {
    next += 1;
    return `new-${next}`;
  };
}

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

/** Estado final de uma ligação solta sobre um ponto; só os campos que o editor lê. */
interface DroppedOnParams {
  readonly from: string;
  readonly fromHandle: string;
  readonly to: string;
  readonly toHandle: string;
}

function droppedOn(params: DroppedOnParams): FinalConnectionState {
  const state = {
    ...NO_CONNECTION,
    isValid: false,
    fromNode: { id: params.from },
    fromHandle: { id: params.fromHandle, type: 'source' },
    toNode: { id: params.to },
    toHandle: { id: params.toHandle, type: 'target' },
  };
  return state as unknown as FinalConnectionState;
}

function setup(initial: Graph = sampleProcess) {
  const createId = sequentialIds();
  return renderHook(() => useProcessEditor({ initial, createId }));
}

type Editor = ReturnType<typeof setup>['result'];

function nodeIds(result: Editor): string[] {
  return result.current.graph.nodes.map((node) => node.id);
}

interface SelectNodeParams {
  readonly result: Editor;
  readonly id: string;
}

function selectNode({ result, id }: Readonly<SelectNodeParams>) {
  act(() =>
    result.current.onNodesChange(
      new NodeChangeset<ProcessNode>([{ id, type: 'select', selected: true }]),
    ),
  );
}

interface MoveNodeParams {
  readonly result: Editor;
  readonly id: string;
  readonly position: { x: number; y: number };
  readonly dragging?: boolean;
}

function moveNode({
  result,
  id,
  position,
  dragging,
}: Readonly<MoveNodeParams>) {
  act(() =>
    result.current.onNodesChange(
      new NodeChangeset<ProcessNode>([
        { id, type: 'position', position, dragging },
      ]),
    ),
  );
}

describe('useProcessEditor', () => {
  it('começa com o processo inicial, sem problemas e sem histórico', () => {
    const { result } = setup();

    expect(nodeIds(result)).toEqual(['start', 'task-1', 'end']);
    expect(result.current.issues).toEqual([]);
    expect(result.current.canUndo).toBe(false);
    expect(result.current.canRedo).toBe(false);
  });

  it('insere bloco selecionado, desfaz e refaz', () => {
    const { result } = setup();
    selectNode({ result, id: 'start' });

    act(() =>
      result.current.addBlock({ kind: 'decision', position: { x: 10, y: 20 } }),
    );

    const added = result.current.graph.nodes.at(-1);
    expect(added).toMatchObject({
      id: 'new-3',
      type: 'decision',
      selected: true,
    });
    expect(result.current.graph.nodes[0]?.selected).toBe(false);
    expect(result.current.canUndo).toBe(true);

    act(() => result.current.undo());
    expect(nodeIds(result)).toEqual(['start', 'task-1', 'end']);
    expect(result.current.canRedo).toBe(true);

    act(() => result.current.redo());
    expect(nodeIds(result)).toContain('new-3');
  });

  it('cria só a conexão que as regras aceitam', () => {
    const { result } = setup();
    act(() =>
      result.current.addBlock({ kind: 'task', position: { x: 0, y: 0 } }),
    );

    act(() =>
      result.current.onConnect({
        source: 'task-1',
        target: 'new-1',
        sourceHandle: 'out',
        targetHandle: 'in',
      }),
    );
    expect(result.current.graph.edges).toHaveLength(2);

    act(() =>
      result.current.onConnect({
        source: 'new-1',
        target: 'end',
        sourceHandle: 'out',
        targetHandle: 'in',
      }),
    );
    expect(result.current.graph.edges.at(-1)).toMatchObject({
      id: 'new-2',
      source: 'new-1',
      target: 'end',
    });
  });

  it('valida a conexão em andamento, ignorando a que está sendo reconectada', () => {
    const { result } = setup();
    act(() =>
      result.current.addBlock({ kind: 'task', position: { x: 0, y: 0 } }),
    );
    const busy = {
      source: 'task-1',
      target: 'new-1',
      sourceHandle: 'out',
      targetHandle: 'in',
    };
    const edge = result.current.graph.edges[1] as ProcessEdge;

    expect(result.current.isValidConnection(busy)).toBe(false);

    act(() => result.current.onReconnectStart(null, edge));
    expect(result.current.isValidConnection(busy)).toBe(true);

    act(() => result.current.onReconnect(edge, busy));
    expect(result.current.graph.edges[1]).toMatchObject({
      source: 'task-1',
      target: 'new-1',
    });

    act(() =>
      result.current.onReconnectEnd(null, edge, 'target', NO_CONNECTION),
    );
    expect(result.current.isValidConnection(busy)).toBe(false);
  });

  it('prende a ponta de uma conexão: um passo por lado escolhido e um só para a digitação da posição', () => {
    const { result } = setup();
    const end = { edgeId: 'task-1-end', end: 'source' } as const;
    const anchorOf = () => result.current.graph.edges[1]?.data?.anchors?.source;

    act(() =>
      result.current.updateEdgeAnchor({
        ...end,
        anchor: { side: 'right', at: 0.5 },
        discrete: true,
      }),
    );
    for (const at of [0.02, 0.25]) {
      act(() =>
        result.current.updateEdgeAnchor({
          ...end,
          anchor: { side: 'right', at },
        }),
      );
    }
    expect(anchorOf()).toEqual({ side: 'right', at: 0.25 });

    act(() => result.current.undo());
    expect(anchorOf()).toEqual({ side: 'right', at: 0.5 });

    act(() => result.current.undo());
    expect(anchorOf()).toBeUndefined();
  });

  it('não grava seleção nem medida como passo', () => {
    const { result } = setup();
    selectNode({ result, id: 'task-1' });
    act(() =>
      result.current.onEdgesChange(
        new EdgeChangeset<ProcessEdge>([
          { id: 'task-1-end', type: 'select', selected: true },
        ]),
      ),
    );

    expect(result.current.graph.nodes[1]?.selected).toBe(true);
    expect(result.current.graph.edges[1]?.selected).toBe(true);
    expect(result.current.canUndo).toBe(false);
  });

  it('junta os movimentos seguidos pelo teclado num passo', () => {
    const { result } = setup();
    moveNode({ result, id: 'task-1', position: { x: 1, y: 0 } });
    moveNode({ result, id: 'task-1', position: { x: 2, y: 0 } });

    act(() => result.current.undo());
    expect(result.current.graph.nodes[1]?.position).toEqual({ x: 0, y: 120 });
  });

  it('grava o arraste inteiro como um passo, e o arraste sem movimento como nenhum', () => {
    const { result } = setup();
    act(() => result.current.onDragStart());
    moveNode({
      result,
      id: 'task-1',
      position: { x: 50, y: 120 },
      dragging: true,
    });
    moveNode({
      result,
      id: 'task-1',
      position: { x: 80, y: 120 },
      dragging: false,
    });
    act(() => result.current.onDragStop());

    expect(result.current.canUndo).toBe(true);
    act(() => result.current.undo());
    expect(result.current.graph.nodes[1]?.position).toEqual({ x: 0, y: 120 });
    expect(result.current.canUndo).toBe(false);

    act(() => result.current.onDragStart());
    act(() => result.current.onDragStop());
    act(() => result.current.onDragStop());
    expect(result.current.canUndo).toBe(false);
  });

  it('a raia cresce quando o bloco é solto além da borda dela, no mesmo passo do arraste', () => {
    const createId = sequentialIds();
    const { result } = renderHook(() =>
      useProcessEditor({
        initial: sampleProcess,
        lanes: [{ id: 'lane-a', name: 'Vendas', width: 256 }],
        createId,
      }),
    );

    act(() => result.current.onDragStart());
    moveNode({
      result,
      id: 'task-1',
      position: { x: 120, y: 120 },
      dragging: false,
    });
    act(() => result.current.onDragStop());

    expect(result.current.lanes[0]?.width).toBe(320);
    expect(result.current.graph.nodes[1]?.data.laneId).toBe('lane-a');

    act(() => result.current.undo());
    expect(result.current.lanes[0]?.width).toBe(256);
    expect(result.current.graph.nodes[1]?.position).toEqual({ x: 0, y: 120 });
    expect(result.current.canUndo).toBe(false);
  });

  it('a largura pedida pela borda da raia vira um passo só do desfazer', () => {
    const createId = sequentialIds();
    const { result } = renderHook(() =>
      useProcessEditor({
        initial: sampleProcess,
        lanes: [{ id: 'lane-a', name: 'Vendas', width: 256 }],
        createId,
      }),
    );

    act(() => result.current.resizeLane({ laneId: 'lane-a', width: 300 }));
    act(() => result.current.resizeLane({ laneId: 'lane-a', width: 352 }));

    expect(result.current.lanes[0]?.width).toBe(352);
    act(() => result.current.undo());
    expect(result.current.lanes[0]?.width).toBe(256);
  });

  it('grava remoções vindas do React Flow', () => {
    const { result } = setup();
    act(() =>
      result.current.onEdgesChange(
        new EdgeChangeset<ProcessEdge>([{ id: 'task-1-end', type: 'remove' }]),
      ),
    );
    act(() =>
      result.current.onNodesChange(
        new NodeChangeset<ProcessNode>([{ id: 'end', type: 'remove' }]),
      ),
    );

    expect(result.current.graph.edges).toHaveLength(1);
    expect(nodeIds(result)).toEqual(['start', 'task-1']);
    act(() => result.current.undo());
    act(() => result.current.undo());
    expect(result.current.graph.edges).toHaveLength(2);
  });

  it('exclui, duplica e limpa a seleção', () => {
    const { result } = setup();
    selectNode({ result, id: 'task-1' });

    act(() => result.current.duplicateSelected());
    expect(nodeIds(result)).toEqual(['start', 'task-1', 'end', 'new-1']);

    act(() => result.current.deleteSelected());
    expect(nodeIds(result)).toEqual(['start', 'task-1', 'end']);

    act(() => result.current.clear());
    expect(result.current.graph).toEqual({ nodes: [], edges: [] });

    const before = result.current.graph;
    act(() => result.current.clear());
    expect(result.current.graph).toBe(before);
  });

  it('junta a digitação seguida no mesmo campo num passo', () => {
    const { result } = setup();
    act(() =>
      result.current.updateBlock({ nodeId: 'task-1', patch: { label: 'R' } }),
    );
    act(() =>
      result.current.updateBlock({
        nodeId: 'task-1',
        patch: { label: 'Revisar' },
      }),
    );
    act(() =>
      result.current.updateBlock({
        nodeId: 'task-1',
        patch: { description: 'Ok' },
      }),
    );

    act(() => result.current.undo());
    expect(result.current.graph.nodes[1]?.data.label).toBe('Revisar');
    act(() => result.current.undo());
    expect(result.current.graph.nodes[1]?.data.label).toBe('Primeira etapa');
  });

  it('não junta no desfazer a escolha que não é digitação', () => {
    const { result } = setup();
    for (const label of ['A', 'B']) {
      act(() =>
        result.current.updateBlock({
          nodeId: 'task-1',
          patch: { label },
          typing: null,
        }),
      );
    }

    act(() => result.current.undo());

    expect(result.current.graph.nodes[1]?.data.label).toBe('A');
  });

  it('edita os ramos da Decisão e o rótulo da conexão', () => {
    const { result } = setup();
    act(() =>
      result.current.addBlock({ kind: 'decision', position: { x: 0, y: 0 } }),
    );
    const decisionId = 'new-3';

    act(() => result.current.addBranch(decisionId));
    act(() =>
      result.current.renameBranch({
        nodeId: decisionId,
        branchId: 'new-4',
        label: 'Talvez',
      }),
    );
    act(() =>
      result.current.removeBranch({ nodeId: decisionId, branchId: 'new-1' }),
    );
    act(() =>
      result.current.updateEdgeLabel({ edgeId: 'task-1-end', label: 'pronto' }),
    );

    const decision = result.current.graph.nodes.at(-1);
    expect(decision?.data.branches).toEqual([
      { id: 'new-2', label: 'Não' },
      { id: 'new-4', label: 'Talvez' },
    ]);
    expect(result.current.graph.edges[1]?.data).toEqual({ label: 'pronto' });
  });
});

describe('useProcessEditor nas operações compostas', () => {
  function undoOnce(result: Editor) {
    act(() => result.current.undo());
  }

  it('insere um bloco numa conexão e desfaz em um passo', () => {
    const { result } = setup();

    act(() =>
      result.current.insertOnEdge({ edgeId: 'task-1-end', kind: 'timer' }),
    );

    expect(result.current.graph.nodes).toHaveLength(4);
    expect(result.current.graph.edges).toHaveLength(3);
    undoOnce(result);
    expect(result.current.graph.nodes).toHaveLength(3);
    expect(result.current.graph.edges.map((edge) => edge.target)).toEqual([
      'task-1',
      'end',
    ]);
  });

  it('cria um bloco já ligado à saída e desfaz em um passo', () => {
    const initial: Graph = {
      nodes: sampleProcess.nodes,
      edges: sampleProcess.edges.filter((edge) => edge.id !== 'task-1-end'),
    };
    const { result } = setup(initial);

    act(() =>
      result.current.addConnectedBlock({
        source: 'task-1',
        sourceHandle: 'out',
        kind: 'end',
        position: { x: 0, y: 400 },
      }),
    );

    expect(result.current.graph.edges.at(-1)).toMatchObject({
      source: 'task-1',
    });
    undoOnce(result);
    expect(result.current.graph.edges).toHaveLength(1);
    expect(result.current.graph.nodes).toHaveLength(3);
  });

  it('liga e desliga uma etapa do objeto de dados, um passo cada', () => {
    const { result } = setup({
      nodes: [
        ...sampleProcess.nodes,
        {
          id: 'order',
          type: 'data-object',
          position: { x: 400, y: 0 },
          data: { label: 'Pedido' },
        },
      ],
      edges: sampleProcess.edges,
    });
    const total = sampleProcess.edges.length;

    act(() =>
      result.current.linkData({
        objectId: 'order',
        stepId: 'task-1',
        use: 'read',
      }),
    );
    const link = result.current.graph.edges.at(-1);
    expect(link).toMatchObject({ source: 'order', target: 'task-1' });

    act(() => result.current.unlinkData(link?.id ?? ''));
    expect(result.current.graph.edges).toHaveLength(total);
    undoOnce(result);
    expect(result.current.graph.edges).toHaveLength(total + 1);
    undoOnce(result);
    expect(result.current.graph.edges).toHaveLength(total);
  });

  it('grava pela primeira saída a ligação de dados arrastada de outra', () => {
    const { result } = setup({
      nodes: [
        {
          id: 'approve',
          type: 'approval',
          position: { x: 0, y: 0 },
          data: { label: 'Aprovar' },
        },
        {
          id: 'order',
          type: 'data-object',
          position: { x: 400, y: 0 },
          data: { label: 'Pedido' },
        },
      ],
      edges: [],
    });

    act(() =>
      result.current.onConnect({
        source: 'approve',
        sourceHandle: 'rejected',
        target: 'order',
        targetHandle: 'in',
      }),
    );

    expect(result.current.graph.edges[0]?.sourceHandle).toBe('approved');
  });

  it('converte a Etapa e desfaz em um passo', () => {
    const { result } = setup();

    act(() => result.current.convert({ nodeId: 'task-1', to: 'human-task' }));
    expect(result.current.graph.nodes[1]?.type).toBe('human-task');
    undoOnce(result);
    expect(result.current.graph.nodes[1]?.type).toBe('task');
  });

  it('cria raia, move a tarefa para ela e desfaz cada passo', () => {
    const { result } = setup();

    act(() => result.current.addLane());
    const laneId = result.current.lanes[0]?.id ?? '';
    act(() => result.current.moveToLane({ nodeId: 'task-1', laneId }));

    expect(result.current.graph.nodes[1]?.data.laneId).toBe(laneId);
    undoOnce(result);
    expect(result.current.graph.nodes[1]?.data.laneId).toBeUndefined();
    expect(result.current.lanes).toHaveLength(1);
  });

  it('desfaz a duplicação em um passo, com os blocos e a conexão copiados', () => {
    const { result } = setup();
    selectNode({ result, id: 'start' });
    selectNode({ result, id: 'task-1' });

    act(() => result.current.duplicateSelected());

    const copies = result.current.graph.nodes.slice(3);
    expect(copies.map((node) => node.type)).toEqual(['start', 'task']);
    expect(copies.every((node) => node.selected === true)).toBe(true);
    expect(copies[1]?.position).toEqual({ x: 40, y: 160 });
    expect(result.current.graph.edges).toHaveLength(3);

    undoOnce(result);

    expect(nodeIds(result)).toEqual(['start', 'task-1', 'end']);
    expect(result.current.graph.edges).toHaveLength(2);
    expect(result.current.canUndo).toBe(false);

    act(() => result.current.redo());
    expect(result.current.graph.nodes).toHaveLength(5);
    expect(result.current.graph.edges).toHaveLength(3);
  });

  it('arrasta a Tarefa humana para outra raia e desfaz posição, raia e responsável em um passo', () => {
    const lanes: Lane[] = [
      { id: 'sales', name: 'Vendas', width: LANE_WIDTH },
      { id: 'finance', name: 'Financeiro', width: LANE_WIDTH },
    ];
    const initial: Graph = {
      nodes: [
        {
          id: 'review',
          type: 'human-task',
          position: { x: 64, y: 100 },
          data: { label: 'Analisar', laneId: 'sales', role: 'Vendas' },
        },
      ],
      edges: [],
    };
    const createId = sequentialIds();
    const { result } = renderHook(() =>
      useProcessEditor({ initial, lanes, createId }),
    );

    act(() => result.current.onDragStart());
    moveNode({
      result,
      id: 'review',
      position: { x: 200, y: 100 },
      dragging: true,
    });
    moveNode({
      result,
      id: 'review',
      position: { x: 320, y: 140 },
      dragging: false,
    });
    act(() => result.current.onDragStop());

    expect(result.current.graph.nodes[0]).toMatchObject({
      position: { x: 320, y: 140 },
      data: { laneId: 'finance', role: 'Financeiro' },
    });

    undoOnce(result);

    expect(result.current.graph.nodes[0]).toMatchObject({
      position: { x: 64, y: 100 },
      data: { laneId: 'sales', role: 'Vendas' },
    });
    expect(result.current.canUndo).toBe(false);

    act(() => result.current.redo());
    expect(result.current.graph.nodes[0]?.data).toMatchObject({
      laneId: 'finance',
      role: 'Financeiro',
    });
  });

  it('copia e cola a seleção com ids novos e desfaz a colagem', () => {
    const { result } = setup();
    selectNode({ result, id: 'task-1' });

    act(() => result.current.copySelected());
    act(() => result.current.paste());

    expect(nodeIds(result)).toEqual(['start', 'task-1', 'end', 'new-1']);
    undoOnce(result);
    expect(nodeIds(result)).toEqual(['start', 'task-1', 'end']);
  });

  it('organiza automaticamente e desfaz em um passo', () => {
    const { result } = setup();
    const before = result.current.graph.nodes.map((node) => node.position);

    act(() => result.current.autoLayout());
    expect(result.current.graph.nodes.map((node) => node.position)).not.toEqual(
      before,
    );
    undoOnce(result);
    expect(result.current.graph.nodes.map((node) => node.position)).toEqual(
      before,
    );
  });

  it('limpa o canvas e recupera tudo com desfazer', () => {
    const { result } = setup();

    act(() => result.current.clear());
    expect(result.current.graph.nodes).toEqual([]);
    undoOnce(result);
    expect(nodeIds(result)).toEqual(['start', 'task-1', 'end']);
  });
});

describe('useProcessEditor nos subprocessos', () => {
  it('abre o subprocesso, edita o canvas interno e volta pela trilha', () => {
    const { result } = setup();
    act(() =>
      result.current.addBlock({ kind: 'subprocess', position: { x: 0, y: 0 } }),
    );
    const subprocessId = result.current.graph.nodes.at(-1)?.id ?? '';

    act(() => result.current.openSubprocess(subprocessId));
    expect(result.current.crumbs).toEqual([
      { nodeId: subprocessId, name: 'Subprocesso' },
    ]);
    expect(result.current.graph.nodes.map((node) => node.type)).toEqual([
      'start',
      'end',
    ]);

    act(() =>
      result.current.addBlock({ kind: 'task', position: { x: 0, y: 80 } }),
    );
    expect(result.current.graph.nodes).toHaveLength(3);

    act(() => result.current.openLevel(0));
    expect(result.current.path).toEqual([]);
    const subprocess = result.current.graph.nodes.find(
      (node) => node.id === subprocessId,
    );
    expect(subprocess?.data.process?.nodes).toHaveLength(3);
  });

  it('volta ao processo principal quando o subprocesso aberto é desfeito', () => {
    const { result } = setup();
    act(() =>
      result.current.addBlock({ kind: 'subprocess', position: { x: 0, y: 0 } }),
    );
    const subprocessId = result.current.graph.nodes.at(-1)?.id ?? '';
    act(() => result.current.openSubprocess(subprocessId));

    act(() => result.current.undo());

    expect(result.current.path).toEqual([]);
    expect(nodeIds(result)).toEqual(['start', 'task-1', 'end']);
  });
});

describe('useProcessEditor com evento de borda', () => {
  it('prende o evento onde a pessoa o soltou e o move pela borda da atividade', () => {
    const { result } = setup();
    act(() =>
      result.current.addBlock({
        kind: 'human-task',
        position: { x: 320, y: 0 },
      }),
    );
    const activity = result.current.graph.nodes.at(-1) as ProcessNode;
    act(() =>
      result.current.dropException({
        taskId: activity.id,
        point: { x: activity.position.x + 60, y: activity.position.y + 2 },
      }),
    );
    const boundary = () =>
      result.current.graph.nodes.find(
        (node) => node.parentId === activity.id,
      ) as ProcessNode;

    expect(boundary().position).toEqual({ x: 40, y: -24 });
    moveNode({ result, id: boundary().id, position: { x: 260, y: 12 } });

    expect(boundary().position).toEqual({ x: 164, y: 12 });
    act(() => result.current.undo());
    expect(boundary().position).toEqual({ x: 40, y: -24 });
  });
});

describe('useProcessEditor nos comandos de estrutura', () => {
  it('prende exceção, alinha, distribui e mexe nas raias, cada um num passo', () => {
    const { result } = setup();
    act(() =>
      result.current.addBlock({
        kind: 'automated-task',
        position: { x: 300, y: 0 },
      }),
    );
    const taskId = result.current.graph.nodes.at(-1)?.id ?? '';

    act(() => result.current.addException(taskId));
    expect(result.current.graph.nodes.at(-1)?.parentId).toBe(taskId);

    for (const id of ['start', 'task-1', 'end']) {
      selectNode({ result, id });
    }
    act(() =>
      result.current.selectOnly({ nodeIds: ['start', 'task-1', 'end'] }),
    );
    act(() => result.current.align('left'));
    const lefts = result.current.graph.nodes
      .filter((node) => ['start', 'task-1', 'end'].includes(node.id))
      .map((node) => node.position.x);
    expect(new Set(lefts).size).toBe(1);
    act(() => result.current.distribute('vertical'));

    act(() => result.current.addLane());
    act(() => result.current.addLane());
    const [first] = result.current.lanes;
    act(() =>
      result.current.renameLane({ laneId: first?.id ?? '', name: 'Vendas' }),
    );
    act(() =>
      result.current.moveLane({ laneId: first?.id ?? '', direction: 'after' }),
    );
    expect(result.current.lanes.map((lane) => lane.name)).toEqual([
      'Raia 2',
      'Vendas',
    ]);
  });
});

describe('useProcessEditor nas recusas de conexão', () => {
  it('explica a recusa da ligação em andamento e guarda o motivo ao soltar', () => {
    const { result } = setup();

    expect(
      result.current.explainConnection({
        fromNodeId: 'start',
        fromHandleId: 'out',
        fromHandleRole: 'source',
        toNodeId: 'task-1',
        toHandleId: 'in',
      }),
    ).toBe('Conexão recusada: já existe a mesma conexão.');

    act(() =>
      result.current.reportRefusal(
        droppedOn({
          from: 'end',
          fromHandle: 'out',
          to: 'start',
          toHandle: 'in',
        }),
      ),
    );
    expect(result.current.refusal).toBe(
      'Conexão recusada: o bloco de origem não tem saída.',
    );

    act(() => result.current.dismissRefusal());
    expect(result.current.refusal).toBeNull();
  });

  it('lê no sentido certo a ligação arrastada a partir de uma entrada', () => {
    const { result } = setup();

    expect(
      result.current.explainConnection({
        fromNodeId: 'task-1',
        fromHandleId: 'in',
        fromHandleRole: 'target',
        toNodeId: 'start',
        toHandleId: 'out',
      }),
    ).toBe('Conexão recusada: já existe a mesma conexão.');
  });

  it('limpa a recusa quando uma ligação é feita', () => {
    const { result } = setup();
    act(() =>
      result.current.reportRefusal(
        droppedOn({
          from: 'end',
          fromHandle: 'out',
          to: 'start',
          toHandle: 'in',
        }),
      ),
    );

    act(() =>
      result.current.onConnect({
        source: 'start',
        sourceHandle: 'out',
        target: 'end',
        targetHandle: 'in',
      }),
    );

    expect(result.current.refusal).toBeNull();
  });
});

describe('useProcessEditor nos campos a preencher', () => {
  const amount: StepField = {
    id: 'f-valor',
    label: 'Valor',
    type: 'number',
    required: true,
  };
  const origin: StepField = {
    id: 'f-origem',
    label: 'Origem',
    type: 'text',
    required: false,
  };
  const withFields: Graph = {
    ...sampleProcess,
    nodes: sampleProcess.nodes.map((node) =>
      node.id === 'task-1'
        ? { ...node, data: { ...node.data, fields: [amount, origin] } }
        : node,
    ),
  };

  function fieldsOfTask(result: Editor) {
    return result.current.graph.nodes[1]?.data.fields;
  }

  function fieldIds(result: Editor) {
    return fieldsOfTask(result)?.map((field) => field.id);
  }

  interface AddFieldParams {
    readonly result: Editor;
    readonly index: number;
  }

  function addTextField({ result, index }: Readonly<AddFieldParams>) {
    act(() => {
      result.current.insertStepField({ nodeId: 'task-1', type: 'text', index });
    });
  }

  it('cria, edita e remove campo da etapa, cada ação num passo', () => {
    const { result } = setup();

    addTextField({ result, index: 0 });
    act(() =>
      result.current.updateStepField({
        nodeId: 'task-1',
        fieldId: 'new-1',
        patch: { type: 'choice' },
      }),
    );
    addTextField({ result, index: 1 });

    expect(fieldsOfTask(result)).toEqual([
      {
        id: 'new-1',
        label: 'Campo 1',
        type: 'choice',
        required: false,
        options: [],
      },
      { id: 'new-2', label: 'Campo 2', type: 'text', required: false },
    ]);

    act(() =>
      result.current.removeStepField({ nodeId: 'task-1', fieldId: 'new-1' }),
    );
    expect(fieldIds(result)).toEqual(['new-2']);

    act(() => result.current.undo());
    expect(fieldsOfTask(result)).toHaveLength(2);
    act(() => result.current.undo());
    act(() => result.current.undo());
    act(() => result.current.undo());
    expect(fieldsOfTask(result)).toBeUndefined();
    expect(result.current.canUndo).toBe(false);
  });

  it('devolve o id do campo que ficou no documento, mesmo com o React repetindo a atualização', () => {
    const createId = sequentialIds();
    const { result } = renderHook(
      () => useProcessEditor({ initial: withFields, createId }),
      { wrapper: StrictMode },
    );
    let fieldId = '';

    act(() => {
      fieldId = result.current.insertStepField({
        nodeId: 'task-1',
        type: 'date',
        index: 1,
      });
    });

    expect(fieldIds(result)).toEqual(['f-valor', fieldId, 'f-origem']);
    expect(fieldsOfTask(result)?.[1]?.type).toBe('date');
  });

  it('move o campo como um passo do desfazer', () => {
    const { result } = setup(withFields);

    act(() =>
      result.current.moveStepField({
        nodeId: 'task-1',
        fieldId: 'f-origem',
        toIndex: 0,
      }),
    );
    expect(fieldIds(result)).toEqual(['f-origem', 'f-valor']);
    act(() => result.current.undo());

    expect(fieldIds(result)).toEqual(['f-valor', 'f-origem']);
    expect(result.current.canUndo).toBe(false);
  });

  it('junta a digitação seguida no nome do mesmo campo num passo', () => {
    const { result } = setup();
    addTextField({ result, index: 0 });
    const rename = (label: string) =>
      act(() =>
        result.current.updateStepField({
          nodeId: 'task-1',
          fieldId: 'new-1',
          patch: { label },
        }),
      );

    rename('V');
    rename('Valor');
    act(() =>
      result.current.updateStepField({
        nodeId: 'task-1',
        fieldId: 'new-1',
        patch: { required: true },
      }),
    );

    expect(fieldsOfTask(result)?.[0]).toMatchObject({
      label: 'Valor',
      required: true,
    });
    act(() => result.current.undo());
    expect(fieldsOfTask(result)?.[0]).toMatchObject({
      label: 'Valor',
      required: false,
    });
    act(() => result.current.undo());
    expect(fieldsOfTask(result)?.[0]?.label).toBe('Campo 1');
  });
});

describe('useProcessEditor e a conexão do contrato', () => {
  it('desfaz num passo só o ponto de acesso e os blocos', () => {
    const graph: Graph = {
      nodes: [
        block({
          id: 'n',
          type: 'automated-task',
          data: { label: 'Chamar', connectionId: 'con-1' },
        }),
      ],
      edges: [],
    };
    const { result } = renderHook(() =>
      useProcessEditor({ initial: graph, createId: sequentialIds() }),
    );

    act(() =>
      result.current.changeDeclarations({
        update: (current) => ({
          ...current,
          endPoints: [{ id: 'e', connectionId: 'con-2' }],
        }),
        updateGraph: (current) => ({
          ...current,
          nodes: current.nodes.map((node) => ({
            ...node,
            data: { ...node.data, connectionId: 'con-2' },
          })),
        }),
      }),
    );
    act(() => result.current.undo());

    expect(result.current.declarations.endPoints).toEqual([]);
    expect(result.current.graph.nodes[0]?.data.connectionId).toBe('con-1');
  });
});
