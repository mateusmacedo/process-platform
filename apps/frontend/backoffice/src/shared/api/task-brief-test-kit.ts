import type { TaskProcessData } from './task-process-data-contract';

/**
 * Os dados do processo no detalhe da aprovação de uma compra, como o `task` os devolve e a tela os lê: duas etapas, a
 * mais recente por último.
 */
export const PURCHASE_DATA: TaskProcessData = {
  inputs: [],
  steps: [
    {
      step: 'pedido',
      name: 'Registrar pedido',
      fields: [
        { id: 'f1', label: 'Item', type: 'text', value: 'Notebook' },
        { id: 'f2', label: 'Valor', type: 'number', value: 4500 },
        { id: 'f3', label: 'Orçamento', type: 'file', value: 'orcamento.pdf' },
        {
          id: 'f4',
          label: 'Centros de custo',
          type: 'group',
          fields: [
            { id: 's1', label: 'Área', type: 'text' },
            { id: 's2', label: 'Percentual', type: 'number' },
          ],
          value: [{ s1: 'TI', s2: 100 }],
        },
        {
          id: 'f5',
          label: 'Fornecedores',
          type: 'list',
          itemType: 'text',
          value: ['Alfa', 'Beta'],
        },
        { id: 'parecer', label: 'Observação', type: 'text', value: 'Urgente' },
      ],
    },
    {
      step: 'cotar',
      name: 'Cotar preços',
      fields: [
        { id: 'f6', label: 'Cotado em', type: 'date', value: '2026-12-20' },
      ],
    },
  ],
  omittedFields: 0,
};
