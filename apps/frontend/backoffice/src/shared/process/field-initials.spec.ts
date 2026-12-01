import { celExpressions } from './cel-expressions';
import type { ExpressionScope } from './expression';
import { initialValues } from './field-initials';
import type { FieldType, StepField } from './fields';

const scope: ExpressionScope = {
  etapas: {
    pedido: {
      valor: 1500,
      urgente: true,
      nome: 'Notebook',
      prazo: '2026-12-10',
      canal: 'Telefone',
    },
  },
  entrada: {},
};

interface FieldParams {
  readonly id: string;
  readonly type: FieldType;
  readonly initial?: string;
  readonly options?: readonly string[];
}

function field(params: FieldParams): StepField {
  return { label: params.id, required: false, ...params };
}

function initialsOf(fields: readonly StepField[]) {
  return initialValues({ expressions: celExpressions, fields, scope });
}

describe('initialValues', () => {
  it('calcula o valor de cada campo na forma que a tela espera', () => {
    const values = initialsOf([
      field({
        id: 'total',
        type: 'number',
        initial: 'etapas.pedido.valor * 2',
      }),
      field({
        id: 'urgente',
        type: 'checkbox',
        initial: 'etapas.pedido.urgente',
      }),
      field({ id: 'item', type: 'text', initial: 'etapas.pedido.nome' }),
      field({
        id: 'resumo',
        type: 'long-text',
        initial: 'etapas.pedido.valor',
      }),
      field({ id: 'entrega', type: 'date', initial: 'etapas.pedido.prazo' }),
      field({
        id: 'canal',
        type: 'choice',
        initial: 'etapas.pedido.canal',
        options: ['E-mail', 'Telefone'],
      }),
    ]);

    expect(values).toEqual({
      total: '3000',
      urgente: true,
      item: 'Notebook',
      resumo: '1500',
      entrega: '2026-12-10',
      canal: 'Telefone',
    });
  });

  it('deixa vazio o campo sem expressão e o que não pôde ser calculado', () => {
    const values = initialsOf([
      field({ id: 'livre', type: 'text' }),
      field({ id: 'falta', type: 'text', initial: 'etapas.pedido.desconto' }),
      field({ id: 'errada', type: 'text', initial: 'etapas.pedido.nome +' }),
    ]);

    expect(values).toEqual({});
  });

  it('deixa vazio o campo quando o valor calculado não serve ao tipo dele', () => {
    const values = initialsOf([
      field({ id: 'numero', type: 'number', initial: 'etapas.pedido.nome' }),
      field({ id: 'caixa', type: 'checkbox', initial: 'etapas.pedido.nome' }),
      field({ id: 'texto', type: 'text', initial: 'etapas.pedido.urgente' }),
      field({ id: 'data', type: 'date', initial: 'etapas.pedido.nome' }),
      field({ id: 'vazio', type: 'text', initial: '"  "' }),
      field({
        id: 'lista',
        type: 'choice',
        initial: 'etapas.pedido.nome',
        options: ['E-mail'],
      }),
      field({
        id: 'sem-opcoes',
        type: 'choice',
        initial: 'etapas.pedido.canal',
      }),
    ]);

    expect(values).toEqual({});
  });

  it('devolve nada para a etapa sem campos', () => {
    expect(initialValues({ expressions: celExpressions, scope })).toEqual({});
  });
});
