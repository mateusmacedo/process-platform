import { MarkerType } from '@xyflow/react';
import { createEditorDocument } from './editor-document';
import type { GraphEdge } from './model/blocks';
import { DOCUMENTED_PURCHASE } from './model/data-object-test-kit';
import { EMPTY_DECLARATIONS } from './model/declarations';
import { DOCUMENT_VERSION } from './model/document';
import { parseDocument, serializeDocument } from './model/draft';
import { BLOCK_SIZE } from './model/geometry';
import { block, decisionBranches, link } from './model/test-graph';
import {
  blockOrigin,
  DATA_EDGE_CLASS,
  displayEdges,
  displayNodes,
  edgeDisplays,
  edgeLabel,
  issuesByElement,
  LINKED_CLASS,
  type ProcessEdge,
  type ProcessGraph,
  type ProcessNode,
  taskAtPoint,
  toProcessGraph,
} from './process-graph';

const graph: ProcessGraph = toProcessGraph({
  nodes: [
    block({
      id: 'decision',
      type: 'decision',
      data: { branches: decisionBranches },
    }),
    block({ id: 'task', type: 'outro' }),
    block({ id: 'end', type: 'end' }),
  ],
  edges: [
    link({ source: 'decision', target: 'task', sourceHandle: 'yes' }),
    {
      ...link({ source: 'task', target: 'end' }),
      sourceHandle: undefined,
      targetHandle: undefined,
    },
  ],
});

describe('toProcessGraph', () => {
  it('normaliza o tipo do bloco e as pontas das conexões', () => {
    expect(graph.nodes.map((node) => node.type)).toEqual([
      'decision',
      'task',
      'end',
    ]);
    expect(graph.edges[1]).toEqual({
      id: 'task-out-end',
      source: 'task',
      target: 'end',
      sourceHandle: null,
      targetHandle: null,
    });
  });

  it('mantém o nome dado à ligação', () => {
    const named = toProcessGraph({
      nodes: [
        block({ id: 'task', type: 'task' }),
        block({ id: 'end', type: 'end' }),
      ],
      edges: [
        {
          ...link({ source: 'task', target: 'end' }),
          data: { label: 'Pedido conferido' },
        },
      ],
    });

    expect(named.edges[0]?.data).toEqual({ label: 'Pedido conferido' });
  });

  it('não inventa dados na ligação sem nome, como a dos documentos antigos', () => {
    expect(graph.edges[0]).not.toHaveProperty('data');
  });
});

describe('ida e volta da ligação no documento do editor', () => {
  const simple = {
    ...link({ source: 'start', target: 'high' }),
    data: { label: 'Pedido recebido' },
  };
  const conditional = {
    ...link({ source: 'high', target: 'quote', sourceHandle: 'yes' }),
    data: { label: 'Acima do limite' },
  };
  const byDefault = {
    ...link({ source: 'high', target: 'pay', sourceHandle: 'no' }),
    data: { label: 'Dentro do limite' },
  };
  const unnamed = link({ source: 'quote', target: 'pay' });
  const savedText = JSON.stringify({
    version: DOCUMENT_VERSION,
    lanes: [],
    graph: {
      nodes: [
        block({ id: 'start', type: 'start' }),
        block({
          id: 'high',
          type: 'decision',
          data: {
            automatic: true,
            defaultBranchId: 'no',
            branches: [
              { id: 'yes', label: 'Sim', condition: 'entrada.valor > 1000.0' },
              { id: 'no', label: 'Não' },
            ],
          },
        }),
        block({ id: 'quote', type: 'task' }),
        block({ id: 'pay', type: 'task' }),
      ],
      edges: [simple, conditional, byDefault, unnamed],
    },
  });

  function openInEditor(text: string) {
    const reading = parseDocument(text);
    if (reading === null) {
      throw new Error('O rascunho do teste não foi lido.');
    }
    return createEditorDocument(reading.document);
  }

  it.each<[string, GraphEdge]>([
    ['simples', simple],
    ['do ramo com condição', conditional],
    ['do ramo padrão', byDefault],
    ['sem nome, dos rascunhos antigos', unnamed],
  ])('devolve igual a ligação %s', (_kind, edge) => {
    const savedAgain = serializeDocument(openInEditor(savedText));
    const { edges } = openInEditor(savedAgain).graph;

    expect(edges.find((candidate) => candidate.id === edge.id)).toEqual(edge);
  });
});

describe('issuesByElement', () => {
  it('agrupa por bloco ou conexão e deixa de fora o problema do processo', () => {
    const grouped = issuesByElement([
      { key: 'a', severity: 'error', message: 'A', nodeId: 'task' },
      { key: 'b', severity: 'error', message: 'B', nodeId: 'task' },
      { key: 'c', severity: 'error', message: 'C', edgeId: 'edge' },
      { key: 'd', severity: 'error', message: 'D' },
    ]);

    expect(grouped.get('task')?.map((issue) => issue.key)).toEqual(['a', 'b']);
    expect(grouped.get('edge')).toHaveLength(1);
    expect(grouped.size).toBe(2);
  });
});

describe('edgeLabel', () => {
  it('usa o nome do ramo e, fora dele, o rótulo da conexão', () => {
    const [branchEdge, plainEdge] = graph.edges;

    expect(edgeLabel({ graph, edge: branchEdge })).toBe('Sim');
    expect(edgeLabel({ graph, edge: plainEdge })).toBe('');
    expect(
      edgeLabel({ graph, edge: { ...plainEdge, data: { label: 'aprovado' } } }),
    ).toBe('aprovado');
  });
});

describe('displayEdges', () => {
  it('desenha a conexão do processo com seta e o destaque da que tem problema', () => {
    const [branchEdge, plainEdge] = displayEdges({
      graph,
      issuesById: issuesByElement([
        { key: 'x', severity: 'error', message: 'X', edgeId: 'task-out-end' },
      ]),
    });

    expect(branchEdge).toMatchObject({
      type: 'process',
      markerEnd: { type: MarkerType.ArrowClosed },
      className: undefined,
    });
    expect(plainEdge?.className).toBe('process-edge--invalid');
  });

  it('põe na etiqueta da conexão os problemas dela, com o mesmo texto do nome', () => {
    const [branchEdge, plainEdge] = displayEdges({
      graph,
      issuesById: issuesByElement([
        {
          key: 'x',
          severity: 'error',
          message: 'A saída de task já tem uma conexão.',
          edgeId: 'task-out-end',
        },
      ]),
    });

    expect(plainEdge?.label).toBe(
      'Problema: A saída de task já tem uma conexão.',
    );
    expect(plainEdge?.ariaLabel).toContain(plainEdge?.label);
    expect(branchEdge?.label).toBeUndefined();
  });
});

describe('Laço: ligações e o ciclo sem Laço', () => {
  const looped = toProcessGraph({
    nodes: [
      block({ id: 'fix', type: 'human-task', data: { label: 'Corrigir' } }),
      block({ id: 'again', type: 'loop', data: { label: 'De novo?' } }),
      block({ id: 'stop', type: 'end' }),
    ],
    edges: [
      link({ source: 'fix', target: 'again' }),
      link({ source: 'again', target: 'fix', sourceHandle: 'next' }),
      link({ source: 'again', target: 'stop', sourceHandle: 'exhausted' }),
    ],
  });

  it('dá às saídas do Laço o nome e o significado delas', () => {
    const displays = edgeDisplays(looped);

    expect(displays.get('again-next-fix')).toMatchObject({
      text: 'Repetir',
      meaning: 'repeat',
      meaningText: 'Repetição',
    });
    expect(displays.get('again-exhausted-stop')).toMatchObject({
      text: 'Limite atingido',
      meaning: 'exhausted',
    });
  });

  it('destaca a ligação que fecha um ciclo sem Laço, pelo problema que a validação prende a ela', () => {
    const edges = displayEdges({
      graph: looped,
      issuesById: issuesByElement([
        {
          key: 'undeclared-loop:fix-out-again',
          severity: 'error',
          message:
            'Corrigir: a conexão para "De novo?" fecha um ciclo sem um Laço.',
          edgeId: 'fix-out-again',
        },
      ]),
    });

    expect(edges.find((edge) => edge.id === 'fix-out-again')?.className).toBe(
      'process-edge--invalid',
    );
    expect(
      edges.find((edge) => edge.id === 'again-next-fix')?.className,
    ).toBeUndefined();
  });
});

describe('edgeDisplays', () => {
  it('dá o texto, o significado e a descrição de cada conexão', () => {
    const displays = edgeDisplays(graph);

    expect(displays.get('decision-yes-task')).toEqual({
      text: 'Sim',
      meaning: 'condition',
      meaningText: 'Condição',
      description: 'conexão de decision para task',
    });
    expect(displays.get('task-out-end')).toMatchObject({
      text: '',
      meaning: 'next',
    });
  });
});

describe('ligação de dados no canvas', () => {
  const documented = toProcessGraph(DOCUMENTED_PURCHASE);
  const edgeOf = (id: string) =>
    displayEdges({ graph: documented, issuesById: new Map() }).find(
      (edge) => edge.id === id,
    );

  it('é pontilhada, com a seta aberta, e o nome diz quem lê ou grava o quê', () => {
    expect(edgeOf('order-out-pay')).toMatchObject({
      className: DATA_EDGE_CLASS,
      markerEnd: { type: MarkerType.Arrow },
      ariaLabel: 'Dado Pedido, lido por Pagar',
      domAttributes: { 'aria-roledescription': 'ligação de dados' },
    });
    expect(edgeOf('approve-approved-order')?.ariaLabel).toBe(
      'Dado Pedido, gravado por Aprovar',
    );
    expect(edgeOf('pay-out-end')).toMatchObject({
      className: undefined,
      markerEnd: { type: MarkerType.ArrowClosed },
    });
  });

  it('não herda o nome da saída de onde parte', () => {
    const edge = documented.edges.find(
      ({ id }) => id === 'approve-approved-order',
    ) as ProcessEdge;

    expect(edgeLabel({ graph: documented, edge })).toBe('');
    expect(edgeDisplays(documented).get(edge.id)).toMatchObject({
      text: '',
      meaning: 'next',
      data: 'write',
    });
  });

  it('diz no nome do objeto que ele é uma lista', () => {
    const names = displayNodes(documented.nodes).map((node) => node.ariaLabel);

    expect(names).toContain('Objeto de dados: Pedido');
    expect(names).toContain('Objeto de dados: Recibos, lista');
  });

  it('diz que o objeto é uma lista quando o item que ele representa é', () => {
    const names = displayNodes(documented.nodes, {
      ...EMPTY_DECLARATIONS,
      itemDefinitions: [{ id: 'pedido', collection: true }],
    }).map((node) => node.ariaLabel);

    expect(names).toContain('Objeto de dados: Pedido, lista');
  });
});

describe('taskAtPoint', () => {
  it('acha a atividade sob o ponto e deixa de fora o bloco que não é atividade', () => {
    const withTasks: ProcessGraph = toProcessGraph({
      nodes: [
        block({ id: 'step', type: 'decision' }),
        {
          ...block({ id: 'work', type: 'automated-task' }),
          position: { x: 400, y: 0 },
        },
      ],
      edges: [],
    });

    expect(
      taskAtPoint({ graph: withTasks, point: { x: 410, y: 10 } })?.id,
    ).toBe('work');
    expect(
      taskAtPoint({ graph: withTasks, point: { x: 10, y: 10 } }),
    ).toBeUndefined();
  });

  it.each([
    'task',
    'human-task',
    'approval',
    'automated-task',
    'send-message',
    'receive-task',
    'for-each',
    'subprocess',
  ])('acha a atividade %s, por dentro e com a borda bem perto', (type) => {
    const graph = toProcessGraph({
      nodes: [block({ id: 'ok', type })],
      edges: [],
    });

    expect(taskAtPoint({ graph, point: { x: 10, y: 10 } })?.id).toBe('ok');
    expect(taskAtPoint({ graph, point: { x: 10, y: 75 } })?.id).toBe('ok');
    expect(taskAtPoint({ graph, point: { x: 10, y: 90 } })).toBeUndefined();
  });
});

describe('blockOrigin', () => {
  it('centraliza o bloco no ponto', () => {
    expect(blockOrigin({ x: 100, y: 100 })).toEqual({
      x: 100 - BLOCK_SIZE.width / 2,
      y: 100 - BLOCK_SIZE.height / 2,
    });
  });
});

describe('nomes para o leitor de tela', () => {
  it('nomeia blocos e conexões em PT-BR', () => {
    const [decisionNode] = displayNodes(graph.nodes);
    const [branchEdge] = displayEdges({ graph, issuesById: new Map() });

    expect(decisionNode).toMatchObject({
      ariaLabel: 'Decisão exclusiva: decision',
      domAttributes: { 'aria-roledescription': 'bloco' },
    });
    expect(branchEdge).toMatchObject({
      ariaLabel: 'Conexão de decision para task, Sim',
      domAttributes: { 'aria-roledescription': 'conexão' },
    });
  });

  it('deixa o ponteiro passar pela caixa do evento e do desvio, e não pela atividade', () => {
    const [decisionNode, taskNode, endNode] = displayNodes(graph.nodes);

    expect(decisionNode?.style).toEqual({ pointerEvents: 'none' });
    expect(endNode?.style).toEqual({ pointerEvents: 'none' });
    expect(taskNode?.style).toBeUndefined();
  });

  it('diz o problema no nome da conexão que quebra uma regra', () => {
    const [branchEdge, plainEdge] = displayEdges({
      graph,
      issuesById: issuesByElement([
        {
          key: 'x',
          severity: 'error',
          message: 'A saída de task já tem uma conexão.',
          edgeId: 'task-out-end',
        },
      ]),
    });

    expect(plainEdge?.ariaLabel).toBe(
      'Conexão de task para end. Problema: A saída de task já tem uma conexão.',
    );
    expect(branchEdge?.ariaLabel).toBe('Conexão de decision para task, Sim');
  });

  it('junta os problemas quando a conexão tem mais de um', () => {
    const [branchEdge] = displayEdges({
      graph,
      issuesById: issuesByElement([
        {
          key: 'a',
          severity: 'error',
          message: 'Primeiro problema.',
          edgeId: 'decision-yes-task',
        },
        {
          key: 'b',
          severity: 'error',
          message: 'Segundo problema.',
          edgeId: 'decision-yes-task',
        },
      ]),
    });

    expect(branchEdge?.ariaLabel).toBe(
      'Conexão de decision para task, Sim. Problemas: Primeiro problema. Segundo problema.',
    );
  });

  it('diz o caminho padrão no nome da conexão do ramo padrão, antes do problema', () => {
    const withDefault: ProcessGraph = {
      ...graph,
      nodes: graph.nodes.map((node) =>
        node.id === 'decision'
          ? { ...node, data: { ...node.data, defaultBranchId: 'yes' } }
          : node,
      ),
    };

    const [defaultEdge, plainEdge] = displayEdges({
      graph: withDefault,
      issuesById: issuesByElement([
        {
          key: 'x',
          severity: 'error',
          message: 'O ramo não leva a lugar nenhum.',
          edgeId: 'decision-yes-task',
        },
      ]),
    });

    expect(defaultEdge?.ariaLabel).toBe(
      'Conexão de decision para task, Sim, caminho padrão. Problema: O ramo não leva a lugar nenhum.',
    );
    expect(plainEdge?.ariaLabel).toBe('Conexão de task para end');
  });

  it('diz o nome dado à conexão', () => {
    const named = toProcessGraph({
      nodes: [
        block({ id: 'task', type: 'task' }),
        block({ id: 'end', type: 'end' }),
      ],
      edges: [
        {
          ...link({ source: 'task', target: 'end' }),
          data: { label: 'Pedido conferido' },
        },
      ],
    });

    const [edge] = displayEdges({ graph: named, issuesById: new Map() });

    expect(edge?.ariaLabel).toBe('Conexão de task para end, Pedido conferido');
  });

  it('nomeia a conexão que sai da Aprovação pelo parecer', () => {
    const approvalGraph: ProcessGraph = toProcessGraph({
      nodes: [
        block({ id: 'ok', type: 'approval' }),
        block({ id: 'end', type: 'end' }),
      ],
      edges: [link({ source: 'ok', target: 'end', sourceHandle: 'rejected' })],
    });

    const [edge] = displayEdges({
      graph: approvalGraph,
      issuesById: new Map(),
    });

    expect(edge?.ariaLabel).toBe('Conexão de ok para end, Rejeitado');
    expect(edgeDisplays(approvalGraph).get('ok-rejected-end')).toMatchObject({
      text: 'Rejeitado',
      meaning: 'rejected',
      meaningText: 'Rejeição',
    });
  });
});

describe('a exceção e a etapa dona no canvas', () => {
  const attached = toProcessGraph({
    nodes: [
      block({
        id: 'approve',
        type: 'approval',
        data: { label: 'Aprovar a compra' },
      }),
      {
        ...block({
          id: 'late',
          type: 'exception',
          data: { label: 'Sem resposta' },
        }),
        parentId: 'approve',
        position: { x: 100, y: 48 },
      },
      block({ id: 'pay', type: 'task', data: { label: 'Pagar' } }),
    ],
    edges: [],
  }).nodes;

  function drawnBlocksById(selectedId: string | null) {
    const selected = attached.map((node) => ({
      ...node,
      selected: node.id === selectedId,
    }));
    return new Map(displayNodes(selected).map((node) => [node.id, node]));
  }

  it('diz no nome do evento de borda a etapa a que ele está preso', () => {
    const drawn = drawnBlocksById(null);

    expect(drawn.get('late')?.ariaLabel).toBe(
      'Evento de borda: Sem resposta, preso a Aprovar a compra',
    );
    expect(drawn.get('approve')?.ariaLabel).toBe('Aprovação: Aprovar a compra');
  });

  it('destaca as exceções da etapa selecionada', () => {
    const drawn = drawnBlocksById('approve');

    expect(drawn.get('late')?.className).toBe(LINKED_CLASS);
    expect(drawn.get('approve')?.className).toBeUndefined();
    expect(drawn.get('pay')?.className).toBeUndefined();
  });

  it('destaca a etapa dona da exceção selecionada', () => {
    const drawn = drawnBlocksById('late');

    expect(drawn.get('approve')?.className).toBe(LINKED_CLASS);
    expect(drawn.get('late')?.className).toBeUndefined();
  });

  it('não destaca ninguém quando o selecionado não tem exceção nem dona', () => {
    const drawn = drawnBlocksById('pay');

    expect(drawn.get('approve')?.className).toBeUndefined();
    expect(drawn.get('late')?.className).toBeUndefined();
  });

  it('vira a saída do evento de borda para fora do lado em que ele está', () => {
    const sideOf = (position: ProcessNode['position']) => {
      const moved = attached.map((node) =>
        node.id === 'late' ? { ...node, position } : node,
      );
      return displayNodes(moved).find((node) => node.id === 'late')
        ?.sourcePosition;
    };

    expect(sideOf({ x: 100, y: 48 })).toBe('bottom');
    expect(sideOf({ x: 100, y: -24 })).toBe('top');
    expect(sideOf({ x: 164, y: 10 })).toBe('right');
    expect(sideOf({ x: -24, y: 10 })).toBe('left');
  });

  it('põe o evento de borda na borda inferior medida da etapa, no lugar gravado', () => {
    const late = attached.find((node) => node.id === 'late');
    const measured = attached.map((node) =>
      node.id === 'approve'
        ? { ...node, measured: { width: 180, height: 96 } }
        : node,
    );

    const before = new Map(
      displayNodes(attached).map((node) => [node.id, node]),
    );
    const after = new Map(
      displayNodes(measured).map((node) => [node.id, node]),
    );

    expect(before.get('late')?.position).toBe(late?.position);
    expect(after.get('late')?.position).toEqual({ x: late?.position.x, y: 80 });
    expect(after.get('approve')?.position).toEqual(
      attached.find((node) => node.id === 'approve')?.position,
    );
  });
});
