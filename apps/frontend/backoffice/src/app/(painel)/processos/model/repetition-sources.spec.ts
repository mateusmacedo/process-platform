import type { OfferedStep } from './data-catalog';
import { repetitionSources } from './repetition-sources';

const steps: readonly OfferedStep[] = [
  {
    nodeId: 'a',
    key: 'pedido',
    name: 'Pedido',
    data: [
      { key: 'valor', label: 'Valor', type: 'number', fieldId: 'f-valor' },
      { key: 'itens', label: 'Itens', type: 'list', fieldId: 'f-itens' },
      { key: 'socios', label: 'Sócios', type: 'group', fieldId: 'f-socios' },
    ],
  },
];

describe('listas que a repetição sugere', () => {
  it('oferece as listas de valores e as linhas dos grupos', () => {
    expect(repetitionSources(steps)).toEqual([
      {
        path: 'etapas.pedido.itens',
        label: 'Pedido: Itens',
        nodeId: 'a',
        stepKey: 'pedido',
        dataKey: 'itens',
        fieldId: 'f-itens',
      },
      {
        path: 'etapas.pedido.socios',
        label: 'Pedido: Sócios',
        nodeId: 'a',
        stepKey: 'pedido',
        dataKey: 'socios',
        fieldId: 'f-socios',
      },
    ]);
  });
});
