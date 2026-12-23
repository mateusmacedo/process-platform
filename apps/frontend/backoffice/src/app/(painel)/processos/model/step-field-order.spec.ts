import { fieldKeys } from '@/shared/process/field-keys';
import type { FieldType, StepField } from '@/shared/process/fields';

import type { Graph } from './blocks';
import {
  insertStepField,
  moveStepField,
  removeStepField,
} from './step-field-order';
import { block, link } from './test-graph';

const amount: StepField = {
  id: 'amount',
  label: 'Valor',
  type: 'number',
  required: true,
};

const origin: StepField = {
  id: 'origin',
  label: 'Origem',
  type: 'choice',
  required: false,
  options: ['Loja', 'Site'],
};

const notes: StepField = {
  id: 'notes',
  label: 'Observação',
  type: 'long-text',
  required: false,
};

interface TextFieldParams {
  readonly id: string;
  readonly label: string;
}

function textField({ id, label }: Readonly<TextFieldParams>): StepField {
  return { id, label, type: 'text', required: false };
}

function graphWith(fields: readonly StepField[]): Graph {
  return {
    nodes: [
      block({ id: 'plain', type: 'task' }),
      block({ id: 'step', type: 'human-task', data: { fields } }),
    ],
    edges: [link({ source: 'plain', target: 'step' })],
  };
}

interface InsertParams {
  readonly graph: Graph;
  readonly index: number;
  readonly type?: FieldType;
  readonly nodeId?: string;
}

/** Inclui o campo de id `new`, de texto curto quando o tipo não importa. */
function insert({
  graph,
  index,
  type = 'text',
  nodeId = 'step',
}: Readonly<InsertParams>) {
  return insertStepField({ graph, nodeId, fieldId: 'new', type, index });
}

interface MoveParams {
  readonly graph: Graph;
  readonly fieldId: string;
  readonly toIndex: number;
  readonly nodeId?: string;
}

function move({ nodeId = 'step', ...params }: Readonly<MoveParams>) {
  return moveStepField({ ...params, nodeId });
}

interface RemoveParams {
  readonly graph: Graph;
  readonly fieldId: string;
  readonly nodeId?: string;
}

function remove({ nodeId = 'step', ...params }: Readonly<RemoveParams>) {
  return removeStepField({ ...params, nodeId });
}

function fieldsOf(graph: Graph): readonly StepField[] {
  return graph.nodes.find((node) => node.id === 'step')?.data.fields ?? [];
}

function idsOf(graph: Graph): string[] {
  return fieldsOf(graph).map((field) => field.id);
}

/** A chave de cada campo com nome, pelo id: a chave do campo sem nome é a posição e não entra na comparação. */
function namedKeys(graph: Graph) {
  const fields = fieldsOf(graph);
  const keys = fieldKeys(fields);
  const named = fields.filter((field) => field.label.trim() !== '');
  return Object.fromEntries(
    named.map((field) => [field.id, keys.get(field.id)]),
  );
}

describe('insertStepField', () => {
  it.each([
    ['no começo', 0, ['new', 'amount', 'origin']],
    ['no meio', 1, ['amount', 'new', 'origin']],
    ['no fim', 2, ['amount', 'origin', 'new']],
  ])('põe o campo novo %s da lista', (_, index, expected) => {
    const graph = graphWith([amount, origin]);

    const result = insert({ graph, index });

    expect(idsOf(result)).toEqual(expected);
    expect(result.edges).toBe(graph.edges);
  });

  it.each<[FieldType, Partial<StepField>]>([
    ['text', {}],
    ['number', {}],
    ['choice', { options: [] }],
    ['list', { itemType: 'text' }],
  ])('cria o campo %s opcional, com o que o tipo pede', (type, extra) => {
    const result = insert({ graph: graphWith([]), index: 0, type });

    expect(fieldsOf(result)).toEqual([
      { id: 'new', label: 'Campo 1', type, required: false, ...extra },
    ]);
  });

  it('sugere um nome que nenhum campo do bloco usa', () => {
    const taken = textField({ id: 'a', label: 'Campo 2' });

    const result = insert({ graph: graphWith([taken]), index: 1 });

    expect(fieldsOf(result)[1]?.label).toBe('Campo 3');
  });

  it('devolve o mesmo grafo para bloco que não existe', () => {
    const graph = graphWith([amount]);

    expect(insert({ graph, index: 0, nodeId: 'ghost' })).toBe(graph);
  });

  it('mantém a chave do campo que já usava a chave do nome provisório quando o novo entra antes dele', () => {
    const cited = { ...textField({ id: 'a', label: 'Prazo' }), key: 'campo_2' };

    const result = insert({ graph: graphWith([cited]), index: 0 });

    expect(namedKeys(result)).toMatchObject({ a: 'campo_2' });
  });
});

describe('moveStepField', () => {
  it.each([
    ['sobe', 'notes', 0, ['notes', 'amount', 'origin']],
    ['desce', 'amount', 2, ['origin', 'notes', 'amount']],
  ])(
    '%s o campo para a posição pedida, com os outros na mesma ordem',
    (_, fieldId, toIndex, expected) => {
      const graph = graphWith([amount, origin, notes]);

      const result = move({ graph, fieldId, toIndex });

      expect(idsOf(result)).toEqual(expected);
    },
  );

  it.each([
    ['o campo já está na posição', 'step', 'origin', 1],
    ['o campo não existe', 'step', 'ghost', 0],
    ['o bloco não existe', 'ghost', 'origin', 0],
  ])('devolve o mesmo grafo quando %s', (_, nodeId, fieldId, toIndex) => {
    const graph = graphWith([amount, origin]);

    expect(move({ graph, nodeId, fieldId, toIndex })).toBe(graph);
  });
});

describe('removeStepField', () => {
  it('tira só o campo pedido', () => {
    const graph = graphWith([amount, origin]);

    const result = remove({ graph, fieldId: 'amount' });

    expect(fieldsOf(result)).toEqual([origin]);
  });

  it.each([
    ['campo', 'step', 'ghost'],
    ['bloco', 'ghost', 'amount'],
  ])('devolve o mesmo grafo para %s que não existe', (_, nodeId, fieldId) => {
    const graph = graphWith([amount]);

    expect(remove({ graph, nodeId, fieldId })).toBe(graph);
  });
});

describe('chaves dos campos com nomes que sugerem a mesma chave', () => {
  const gross = textField({ id: 'gross', label: 'Valor (R$)' });
  const net = textField({ id: 'net', label: 'Valor R$' });
  const graph = graphWith([gross, net]);

  it('grava só no campo movido a chave que ele perderia', () => {
    const result = move({ graph, fieldId: 'net', toIndex: 0 });

    expect(fieldsOf(result)).toStrictEqual([
      { ...net, key: 'valor_r_2' },
      gross,
    ]);
  });

  it('não grava chave ao inserir um campo entre os dois', () => {
    const [first, , last] = fieldsOf(insert({ graph, index: 1 }));

    expect([first, last]).toStrictEqual([gross, net]);
  });

  it('grava no campo que fica a chave que ele perderia quando o primeiro sai', () => {
    const result = remove({ graph, fieldId: 'gross' });

    expect(fieldsOf(result)).toStrictEqual([{ ...net, key: 'valor_r_2' }]);
  });
});

describe('chaves dos quatro nomes que disputam entre si', () => {
  const graph = graphWith([
    textField({ id: 'f1', label: 'Ação' }),
    textField({ id: 'f2', label: 'Acao' }),
    textField({ id: 'f3', label: 'Acao?' }),
    textField({ id: 'f4', label: 'Ação 2' }),
  ]);
  const keys = { f1: 'acao', f2: 'acao_2', f3: 'acao_3', f4: 'acao_2_2' };
  const positions = [0, 1, 2, 3];

  it('parte de uma chave diferente para cada campo, que depende da ordem', () => {
    expect(namedKeys(graph)).toEqual(keys);
  });

  describe.each(['f1', 'f2', 'f3', 'f4'])('ao mover o campo %s', (fieldId) => {
    it.each(positions)(
      'para o índice %i, mantém a chave de cada campo',
      (toIndex) => {
        const result = move({ graph, fieldId, toIndex });

        expect(namedKeys(result)).toEqual(keys);
      },
    );
  });

  it.each([...positions, 4])(
    'mantém a chave de cada campo ao inserir no índice %i',
    (index) => {
      expect(namedKeys(insert({ graph, index }))).toMatchObject(keys);
    },
  );

  it.each(['f1', 'f2', 'f3', 'f4'])(
    'mantém a chave dos outros ao remover o campo %s',
    (fieldId) => {
      const result = remove({ graph, fieldId });

      const others = Object.entries(keys).filter(([id]) => id !== fieldId);
      expect(namedKeys(result)).toEqual(Object.fromEntries(others));
    },
  );
});

describe('chaves que não precisam ser escritas', () => {
  const first = textField({ id: 'a', label: 'Campo 1' });
  const blank = textField({ id: 'blank', label: '' });

  it('não grava chave em quem não mudaria de chave', () => {
    const graph = graphWith([amount, origin]);

    const result = move({ graph, fieldId: 'origin', toIndex: 0 });

    expect(fieldsOf(result)).toStrictEqual([origin, amount]);
  });

  it('não grava chave no campo sem nome, que muda de chave com a posição', () => {
    const graph = graphWith([blank, amount]);

    const result = move({ graph, fieldId: 'blank', toIndex: 1 });

    expect(fieldsOf(result)).toStrictEqual([amount, blank]);
  });

  it('não grava chave no campo com nome quando um sem nome passa à frente dele', () => {
    const graph = graphWith([first, blank]);

    const result = move({ graph, fieldId: 'blank', toIndex: 0 });

    expect(fieldsOf(result)).toStrictEqual([blank, first]);
  });

  it('mantém as chaves quando o campo que perdeu o nome tem chave escrita', () => {
    const unnamed: StepField = { ...blank, key: 'valor' };
    const value: StepField = { ...first, label: 'Valor' };
    const graph = graphWith([unnamed, value]);

    const result = move({ graph, fieldId: 'a', toIndex: 0 });

    expect(Object.fromEntries(fieldKeys(fieldsOf(result)))).toEqual({
      a: 'valor_2',
      blank: 'valor',
    });
  });

  it('mantém a chave do campo com nome depois que o sem nome passa à frente e sai', () => {
    const graph = graphWith([first, blank]);
    const moved = move({ graph, fieldId: 'blank', toIndex: 0 });

    const result = remove({ graph: moved, fieldId: 'blank' });

    expect(namedKeys(result)).toEqual({ a: 'campo_1' });
  });
});
