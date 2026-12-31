import { unknownProperties } from './unknown-properties';

const NODE = {
  id: 'a',
  type: 'human-task',
  position: { x: 0, y: 0 },
  data: { label: 'Tarefa' },
};
const END = {
  id: 'b',
  type: 'end',
  position: { x: 0, y: 128 },
  data: { label: 'Fim', outcome: 'completed' },
};
const EDGE = {
  id: 'a-b',
  source: 'a',
  target: 'b',
  sourceHandle: 'out',
  targetHandle: 'in',
};

function text(document: object): string {
  return JSON.stringify(document);
}

const CLEAN = {
  version: 2,
  lanes: [],
  graph: { nodes: [NODE, END], edges: [EDGE] },
};

describe('unknownProperties', () => {
  it('não acusa o rascunho da versão 1, que vira 2 ao gravar', () => {
    expect(unknownProperties(text({ ...CLEAN, version: 1 }))).toEqual([]);
  });

  it('não acusa listas e textos vazios, que somem na gravação', () => {
    const empty = {
      ...CLEAN,
      graph: {
        ...CLEAN.graph,
        nodes: [
          {
            ...NODE,
            data: { ...NODE.data, extra: '', fields: [], other: {} },
          },
          END,
        ],
      },
      declarations: { itemDefinitions: [], errors: [], signals: [] },
    };

    expect(unknownProperties(text(empty))).toEqual([]);
  });

  it('não acusa valor que o leitor só ajustou', () => {
    const adjusted = {
      ...CLEAN,
      graph: {
        ...CLEAN.graph,
        nodes: [NODE, { ...END, data: { label: 'Fim', outcome: 'talvez' } }],
      },
    };

    expect(unknownProperties(text(adjusted))).toEqual([]);
  });

  it.each<[string, object]>([
    ['na raiz', { ...CLEAN, extra: 1 }],
    ['no grafo', { ...CLEAN, graph: { ...CLEAN.graph, extra: 1 } }],
    [
      'num bloco',
      {
        ...CLEAN,
        graph: { ...CLEAN.graph, nodes: [{ ...NODE, extra: 1 }, END] },
      },
    ],
    [
      'em data',
      {
        ...CLEAN,
        graph: {
          ...CLEAN.graph,
          nodes: [{ ...NODE, data: { ...NODE.data, extra: 1 } }, END],
        },
      },
    ],
    [
      'numa ligação',
      { ...CLEAN, graph: { ...CLEAN.graph, edges: [{ ...EDGE, extra: 1 }] } },
    ],
  ])('acusa a chave desconhecida %s', (_title, document) => {
    const lost = unknownProperties(text(document));

    expect(lost).toHaveLength(1);
    expect(lost[0]).toContain('extra');
  });

  it('bloqueia o texto que o editor não lê', () => {
    expect(unknownProperties('{')).toEqual(['$']);
    expect(unknownProperties(text({ version: 9 }))).toEqual(['$']);
  });
});
