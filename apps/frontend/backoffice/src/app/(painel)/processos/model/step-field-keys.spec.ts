import { fieldKeys } from '@/shared/process/field-keys';
import type { StepField } from '@/shared/process/fields';

import type { Graph } from './blocks';
import { insertStepField } from './step-field-order';
import { updateStepField } from './step-fields';
import { block } from './test-graph';

interface TextFieldParams {
  readonly id: string;
  readonly label: string;
  readonly key?: string;
}

function textField({ id, label, key }: Readonly<TextFieldParams>): StepField {
  const field: StepField = { id, label, type: 'text', required: false };
  return key === undefined ? field : { ...field, key };
}

function graphWith(fields: readonly StepField[]): Graph {
  return {
    nodes: [block({ id: 'step', type: 'human-task', data: { fields } })],
    edges: [],
  };
}

function fieldsOf(graph: Graph): readonly StepField[] {
  return graph.nodes[0]?.data.fields ?? [];
}

function keysOf(graph: Graph): Record<string, string> {
  return Object.fromEntries(fieldKeys(fieldsOf(graph)));
}

function writtenKeys(graph: Graph): Record<string, string | undefined> {
  return Object.fromEntries(fieldsOf(graph).map(({ id, key }) => [id, key]));
}

interface RenameParams {
  readonly graph: Graph;
  readonly fieldId: string;
  readonly label: string;
  /** Chave escrita que o campo tinha quando a pessoa começou a mudar o nome. */
  readonly key?: string;
}

function rename({ graph, fieldId, label, key }: Readonly<RenameParams>): Graph {
  return updateStepField({
    graph,
    nodeId: 'step',
    fieldId,
    patch: { label, key },
  });
}

/** O nome digitado letra por letra, cada uma a partir da chave que o campo tinha no começo. */
function typeName({ graph, fieldId, label, key }: Readonly<RenameParams>) {
  let typed = graph;
  for (let end = 1; end <= label.length; end += 1) {
    typed = rename({ graph: typed, fieldId, label: label.slice(0, end), key });
  }
  return typed;
}

const price = textField({ id: 'price', label: 'Valor R$' });

describe('renomear um campo não muda a chave dos outros', () => {
  it('dá outra chave ao campo incluído acima com um nome que sugere a chave do de baixo', () => {
    const inserted = insertStepField({
      graph: graphWith([price]),
      nodeId: 'step',
      fieldId: 'new',
      type: 'number',
      index: 0,
    });

    const named = typeName({
      graph: inserted,
      fieldId: 'new',
      label: 'Valor (R$)',
    });

    expect(keysOf(named)).toEqual({ new: 'valor_r_2', price: 'valor_r' });
    expect(writtenKeys(named)).toEqual({ new: 'valor_r_2', price: undefined });
  });

  it('protege também a chave escrita do campo de baixo', () => {
    const graph = graphWith([
      textField({ id: 'first', label: 'Campo 1' }),
      textField({ id: 'amount', label: 'Quantia', key: 'valor' }),
    ]);

    const named = rename({ graph, fieldId: 'first', label: 'Valor' });

    expect(keysOf(named)).toEqual({ first: 'valor_2', amount: 'valor' });
  });

  it('pula os números que os outros campos já usam', () => {
    const graph = graphWith([
      textField({ id: 'top', label: 'Total' }),
      textField({ id: 'middle', label: 'Campo 2' }),
      textField({ id: 'bottom', label: 'Total!' }),
    ]);

    const named = rename({ graph, fieldId: 'middle', label: 'Total?' });

    expect(keysOf(named)).toEqual({
      top: 'total',
      middle: 'total_3',
      bottom: 'total_2',
    });
  });

  it('mantém a chave do campo de baixo quando o de cima deixa de disputá-la', () => {
    const graph = graphWith([
      textField({ id: 'top', label: 'Ação' }),
      textField({ id: 'bottom', label: 'Acao' }),
    ]);

    const named = rename({ graph, fieldId: 'top', label: 'Motivo' });

    expect(keysOf(named)).toEqual({ top: 'motivo', bottom: 'acao_2' });
  });
});

describe('a chave do campo renomeado', () => {
  it('acompanha o nome quando nenhum outro campo a usa', () => {
    const named = typeName({
      graph: graphWith([price]),
      fieldId: 'price',
      label: 'Preço',
    });

    expect(keysOf(named)).toEqual({ price: 'preco' });
    expect(writtenKeys(named)).toEqual({ price: undefined });
  });

  it('não guarda a chave de um nome que era só passagem', () => {
    const graph = graphWith([
      textField({ id: 'first', label: 'Campo 1' }),
      textField({ id: 'amount', label: 'Valor' }),
    ]);

    const passing = typeName({ graph, fieldId: 'first', label: 'Valor' });
    const named = rename({
      graph: passing,
      fieldId: 'first',
      label: 'Valor total',
    });

    expect(keysOf(passing)).toEqual({ first: 'valor_2', amount: 'valor' });
    expect(writtenKeys(named)).toEqual({ first: undefined, amount: undefined });
    expect(keysOf(named)).toEqual({ first: 'valor_total', amount: 'valor' });
  });

  it('fica como está quando foi escrita antes, mesmo igual à que o painel daria', () => {
    const graph = graphWith([
      textField({ id: 'top', label: 'Valor (R$)', key: 'valor_r_2' }),
      price,
    ]);

    const named = typeName({
      graph,
      fieldId: 'top',
      label: 'Total',
      key: 'valor_r_2',
    });

    expect(keysOf(named)).toEqual({ top: 'valor_r_2', price: 'valor_r' });
  });

  it('não é escrita quando o campo vem depois do que já usa a sugerida', () => {
    const graph = graphWith([price, textField({ id: 'last', label: 'Nota' })]);

    const named = rename({ graph, fieldId: 'last', label: 'Valor (R$)' });

    expect(keysOf(named)).toEqual({ price: 'valor_r', last: 'valor_r_2' });
  });

  it('não é escrita no campo que fica sem nome', () => {
    const graph = graphWith([
      textField({ id: 'top', label: 'Nota' }),
      textField({ id: 'bottom', label: 'Campo 1' }),
    ]);

    const named = rename({ graph, fieldId: 'top', label: '' });

    expect(writtenKeys(named)).toEqual({ top: undefined, bottom: undefined });
  });
});
