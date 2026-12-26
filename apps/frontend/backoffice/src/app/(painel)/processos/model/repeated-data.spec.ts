import type { StepField } from '@/shared/process/fields';

import type { BlockData, Graph } from './blocks';
import { offeredSteps } from './data-catalog';
import { listSources } from './list-sources';
import { REPEATED_DATA_NOTE } from './repeated-data';
import type { StepRepetition } from './repetition';
import { block } from './test-graph';

const price: StepField = {
  id: 'f-preco',
  label: 'Preço',
  type: 'number',
  required: true,
};

const repetition: StepRepetition = {
  mode: 'parallel',
  source: { kind: 'count', expression: '3' },
};

interface StepGraphParams {
  readonly type: string;
  readonly data?: Partial<BlockData>;
}

function stepGraph({ type, data = {} }: StepGraphParams): Graph {
  return {
    nodes: [
      block({
        id: 'a',
        type,
        data: { label: 'Cotar', fields: [price], ...data },
      }),
    ],
    edges: [],
  };
}

describe('dados da etapa que se repete', () => {
  it('oferece cada campo e o parecer da tarefa de pessoa como listas', () => {
    const graph = stepGraph({ type: 'human-task', data: { repetition } });

    expect(offeredSteps({ graph })).toEqual([
      {
        nodeId: 'a',
        key: 'cotar',
        name: 'Cotar',
        data: [
          { key: 'preco', label: 'Preço', type: 'list', fieldId: 'f-preco' },
          { key: 'parecer', label: 'Parecer', type: 'list' },
        ],
        note: REPEATED_DATA_NOTE,
      },
    ]);
  });

  it('oferece as decisões e os pareceres da aprovação como listas, sem repetir o parecer', () => {
    const graph = stepGraph({ type: 'approval', data: { repetition } });
    const [step] = offeredSteps({ graph });

    expect(step?.data.map(({ key, type }) => [key, type])).toEqual([
      ['preco', 'list'],
      ['saida', 'list'],
      ['parecer', 'list'],
    ]);
  });

  it('mantém os dados e nenhuma nota na etapa que abre uma tarefa só', () => {
    const [step] = offeredSteps({ graph: stepGraph({ type: 'human-task' }) });

    expect(step?.note).toBeUndefined();
    expect(step?.data.map(({ key, type }) => [key, type])).toEqual([
      ['preco', 'number'],
    ]);
  });

  it('serve de lista de origem para a repetição seguinte e para o "para cada"', () => {
    const graph = stepGraph({ type: 'human-task', data: { repetition } });
    const sources = listSources({ graph, steps: offeredSteps({ graph }) });

    expect(sources.map(({ path, label }) => [path, label])).toEqual([
      ['etapas.cotar.preco', 'Cotar: Preço'],
      ['etapas.cotar.parecer', 'Cotar: Parecer'],
    ]);
  });
});
