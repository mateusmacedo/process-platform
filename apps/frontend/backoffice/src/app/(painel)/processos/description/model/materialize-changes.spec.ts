import type { SuggestionOperation } from '@/shared/api/assistance-contract';
import type { BlockData, GraphEdge, GraphNode } from '../../model/blocks';
import { stepKeys } from '../../model/data-catalog';
import type { ProcessDocument } from '../../model/document';
import { citedPieces } from './cited-text';
import { itemKey } from './item-ref';
import { type MaterializeParams, materialize } from './materialize';
import type { ActivitySource } from './offered-data';

type Values = Partial<SuggestionOperation> & Pick<SuggestionOperation, 'type'>;

const BLANK = {
  id: '',
  nodeId: '',
  port: '',
  targetId: '',
  edgeId: '',
  branchId: '',
  fieldId: '',
  kind: '',
  label: '',
  source: '',
  fieldType: '',
  key: '',
  required: false,
  options: [],
  dataNodeId: '',
  dataKey: '',
  operator: '',
  value: '',
  assignee: '',
} as const;

function block(id: string, type: string, data: Partial<BlockData> = {}) {
  return {
    id,
    type,
    position: { x: 0, y: 0 },
    data: { label: id, ...data },
  } as GraphNode;
}

function edge(id: string, source: string, target: string, port = 'out') {
  return {
    id,
    source,
    target,
    sourceHandle: port,
    targetHandle: 'in',
  } as GraphEdge;
}

const DAYS = {
  id: 'f-dias',
  key: 'dias',
  label: 'Dias',
  type: 'number',
  required: true,
} as const;

const TITLE = {
  id: 'f-titulo',
  key: 'titulo',
  label: 'Título',
  type: 'text',
  required: true,
} as const;

/** O empréstimo de um livro: pedir, conferir, decidir pelo prazo e encerrar. */
function loan(): ProcessDocument {
  return {
    version: 2,
    lanes: [],
    graph: {
      nodes: [
        block('inicio', 'start'),
        block('pedir', 'human-task', {
          label: 'Pedir livro',
          fields: [DAYS, TITLE],
        }),
        block('conferir', 'human-task', { label: 'Conferir estante' }),
        block('avisar', 'automated-task', { label: 'Avisar leitor' }),
        block('fim', 'end', { label: 'Encerrado' }),
      ],
      edges: [
        edge('e1', 'inicio', 'pedir'),
        edge('e2', 'pedir', 'conferir'),
        edge('e3', 'conferir', 'avisar'),
        edge('e4', 'avisar', 'fim'),
      ],
    },
  };
}

const NOTICE: ActivitySource = {
  switchTo: (_, id) =>
    id === 'mural.publicar.v1' ? { activityType: id } : undefined,
  inputType: (_, key) =>
    ({ vagas: 'number', aberto: 'checkbox', texto: 'text' })[key],
};

function proposed(
  operations: readonly Values[],
  params: Partial<MaterializeParams> = {},
) {
  let created = 0;
  return materialize({
    document: loan(),
    levelPath: [],
    createId: () => {
      created += 1;
      return `novo-${created}`;
    },
    activities: NOTICE,
    parts: operations.map((values, index) => ({
      seq: index + 1,
      kind: 'operation',
      understanding: '',
      sourceExcerpt: '',
      replaces: 0,
      reason: '',
      explained: false,
      content: { operations: [{ ...BLANK, ...values }], openQuestions: [] },
    })),
    ...params,
  });
}

function links({ document }: ReturnType<typeof proposed>) {
  return document.graph.edges.map(
    ({ source, target }) => `${source}>${target}`,
  );
}

function dataOf({ document }: ReturnType<typeof proposed>, id: string) {
  const found = document.graph.nodes.find((node) => node.id === id);
  expect(found).toBeDefined();
  return found?.data as BlockData;
}

describe('materialize sobre um processo que já existe', () => {
  it('remove o bloco com as ligações e as exceções presas a ele', () => {
    const document = loan();
    const timer = { ...block('prazo', 'boundary-timer'), parentId: 'conferir' };
    const result = proposed([{ type: 'removeStep', nodeId: 'conferir' }], {
      document: {
        ...document,
        graph: {
          nodes: [...document.graph.nodes, timer],
          edges: [...document.graph.edges, edge('e5', 'prazo', 'fim')],
        },
      },
    });

    expect(result.document.graph.nodes.map((node) => node.id)).toEqual([
      'inicio',
      'pedir',
      'avisar',
      'fim',
    ]);
    expect(links(result)).toEqual(['inicio>pedir', 'avisar>fim']);
  });

  it('religa a saída ao bloco seguinte e mantém a mesma ligação', () => {
    const result = proposed([
      { type: 'removeStep', nodeId: 'conferir' },
      { type: 'reconnect', edgeId: 'e2', targetId: 'avisar' },
    ]);

    expect(links(result)).toEqual([
      'inicio>pedir',
      'pedir>avisar',
      'avisar>fim',
    ]);
    expect(result.document.graph.edges[1].id).toBe('e2');
  });

  it('solta a ligação antes de usar a mesma saída em outra', () => {
    const result = proposed([
      { type: 'connect', nodeId: 'pedir', port: 'out', targetId: 'avisar' },
      { type: 'disconnect', edgeId: 'e2' },
      { type: 'disconnect', edgeId: 'e3' },
    ]);

    expect(links(result)).toEqual([
      'inicio>pedir',
      'avisar>fim',
      'pedir>avisar',
    ]);
  });

  it('põe o bloco novo na ligação antiga mesmo quando o vizinho sai', () => {
    const result = proposed([
      {
        type: 'insertStep',
        id: 'n1',
        kind: 'human-task',
        label: 'Separar livro',
        edgeId: 'e2',
      },
      { type: 'connect', nodeId: 'n1', port: 'out', targetId: 'avisar' },
      { type: 'removeStep', nodeId: 'conferir' },
    ]);
    const added = result.identities.get(itemKey({ nodeId: 'n1' }));

    expect(links(result)).toEqual([
      'inicio>pedir',
      `pedir>${added}`,
      'avisar>fim',
      `${added}>avisar`,
    ]);
  });

  it('ignora o que cita um bloco ou uma ligação que não existe', () => {
    const document = loan();
    const result = proposed(
      [
        { type: 'removeStep', nodeId: 'nada' },
        { type: 'renameStep', nodeId: 'nada', label: 'Outro' },
        { type: 'reconnect', edgeId: 'nada', targetId: 'fim' },
        { type: 'reconnect', edgeId: 'e1', targetId: 'nada' },
        { type: 'disconnect', edgeId: 'nada' },
        { type: 'setOutcome', nodeId: 'pedir', value: 'rejected' },
        { type: 'setOutcome', nodeId: 'fim', value: 'inventado' },
        { type: 'setActivity', nodeId: 'nada', value: 'mural.publicar.v1' },
        { type: 'setActivityInput', nodeId: 'nada', key: 'texto', value: 'a' },
      ],
      { document },
    );

    expect(result.document).toBe(document);
  });
});

describe('chave do dado quando o bloco muda', () => {
  function withDecision(): ProcessDocument {
    const document = loan();
    return {
      ...document,
      graph: {
        ...document.graph,
        nodes: [
          ...document.graph.nodes,
          block('repetir', 'human-task', {
            label: 'Pedir livro',
            fields: [DAYS],
          }),
        ],
      },
    };
  }

  it('grava a chave antiga no bloco que troca de nome', () => {
    const before = stepKeys(loan().graph).get('pedir');
    const result = proposed([
      { type: 'renameStep', nodeId: 'pedir', label: 'Solicitar empréstimo' },
    ]);

    expect(dataOf(result, 'pedir')).toMatchObject({
      label: 'Solicitar empréstimo',
      key: before,
    });
    expect(stepKeys(result.document.graph).get('pedir')).toBe(before);
    expect(dataOf(result, 'conferir')).not.toHaveProperty('key');
  });

  it('mantém a chave do que fica quando sai um de dois com o mesmo nome', () => {
    const document = withDecision();
    const before = stepKeys(document.graph).get('repetir');
    const result = proposed([{ type: 'removeStep', nodeId: 'pedir' }], {
      document,
    });

    expect(before).not.toBe(stepKeys(document.graph).get('pedir'));
    expect(stepKeys(result.document.graph).get('repetir')).toBe(before);
  });
});

describe('desfecho e atividade', () => {
  it('grava o desfecho do Fim, com o nome só no desfecho próprio', () => {
    const rejected = proposed([
      { type: 'setOutcome', nodeId: 'fim', value: 'rejected', label: 'Sobra' },
    ]);
    const own = proposed([
      {
        type: 'setOutcome',
        nodeId: 'fim',
        value: 'other',
        label: 'Extraviado',
      },
    ]);

    expect(dataOf(rejected, 'fim')).toMatchObject({ outcome: 'rejected' });
    expect(dataOf(rejected, 'fim').outcomeLabel).toBeUndefined();
    expect(dataOf(own, 'fim')).toMatchObject({
      outcome: 'other',
      outcomeLabel: 'Extraviado',
    });
  });

  it('escolhe a atividade, escreve as entradas e deixa a conexão para a pessoa', () => {
    const input = (key: string, value: string): Values => ({
      type: 'setActivityInput',
      nodeId: 'avisar',
      key,
      value,
    });
    const result = proposed([
      { type: 'setActivity', nodeId: 'avisar', value: 'mural.publicar.v1' },
      input('texto', 'Livro {{pedir.titulo}} por {{pedir.dias}} dias'),
      input('vagas', '{{pedir.dias}}'),
      input('aberto', 'true'),
      input('perdida', '{{nada.titulo}}'),
    ]);
    const data = dataOf(result, 'avisar');

    expect(data.activityType).toBe('mural.publicar.v1');
    expect(
      data.inputMappings?.map(({ key, expression }) => [key, expression]),
    ).toEqual([
      [
        'texto',
        '"Livro " + string(etapas.pedir_livro.titulo) + " por " + string(etapas.pedir_livro.dias) + " dias"',
      ],
      ['vagas', 'etapas.pedir_livro.dias'],
      ['aberto', 'true'],
    ]);
    expect(result.pending).toEqual([
      {
        kind: 'connection',
        ref: { nodeId: 'avisar' },
        text: 'Avisar leitor',
      },
    ]);
  });

  it('não pede a conexão que o bloco já tem', () => {
    const document = loan();
    const nodes = document.graph.nodes.map((node) =>
      node.id === 'avisar'
        ? {
            ...node,
            data: {
              ...node.data,
              activityType: 'mural.publicar.v1',
              connectionId: 'c-1',
            },
          }
        : node,
    );
    const result = proposed(
      [{ type: 'setActivity', nodeId: 'avisar', value: 'mural.publicar.v1' }],
      { document: { ...document, graph: { ...document.graph, nodes } } },
    );

    expect(result.pending).toEqual([]);
    expect(dataOf(result, 'avisar').connectionId).toBe('c-1');
  });

  it('grava a atividade sem o catálogo, sem levar as entradas da antiga', () => {
    const result = proposed(
      [{ type: 'setActivity', nodeId: 'avisar', value: 'outra.v1' }],
      { activities: undefined },
    );

    expect(dataOf(result, 'avisar')).toMatchObject({
      activityType: 'outra.v1',
    });
  });
});

describe('citedPieces', () => {
  it('separa o texto dos dados citados', () => {
    expect(citedPieces('{{a.b}} e {{ c.d }}!')).toEqual([
      { kind: 'data', nodeId: 'a', dataKey: 'b' },
      { kind: 'literal', text: ' e ' },
      { kind: 'data', nodeId: 'c', dataKey: 'd' },
      { kind: 'literal', text: '!' },
    ]);
    expect(citedPieces('')).toEqual([]);
  });
});
