import type { StepField } from '@/shared/process/fields';

import type { Graph } from './blocks';
import { offeredSteps } from './data-catalog';
import { listSources } from './list-sources';
import { block } from './test-graph';

const items: StepField = {
  id: 'f-itens',
  label: 'Itens',
  type: 'list',
  itemType: 'text',
  required: true,
};

const amount: StepField = {
  id: 'f-valor',
  label: 'Valor',
  type: 'number',
  required: true,
};

describe('listSources', () => {
  it('oferece os campos de lista de valores dos blocos, com o caminho que o "para cada" grava', () => {
    const graph: Graph = {
      nodes: [
        block({
          id: 'a',
          type: 'human-task',
          data: { label: 'Pedido', fields: [amount, items] },
        }),
      ],
      edges: [],
    };

    expect(listSources({ graph, steps: offeredSteps({ graph }) })).toEqual([
      {
        path: 'etapas.pedido.itens',
        label: 'Pedido: Itens',
        nodeId: 'a',
        stepKey: 'pedido',
        dataKey: 'itens',
        fieldId: 'f-itens',
      },
    ]);
  });

  it('deixa de fora o resultado de outro "para cada", que a publicação não aceita como fonte', () => {
    const graph: Graph = {
      nodes: [
        block({
          id: 'f',
          type: 'for-each',
          data: { label: 'Conferir', fields: [amount] },
        }),
      ],
      edges: [],
    };

    expect(listSources({ graph, steps: offeredSteps({ graph }) })).toEqual([]);
  });
});
