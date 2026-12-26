import type {
  RunProcessData,
  RunStepData,
} from '@/shared/api/run-data-contract';

import { processDataViews } from './process-data';
import { writtenValues } from './repeated-step-data';
import type { VersionStep } from './version-steps';

const STEPS: ReadonlyMap<string, VersionStep> = new Map([
  [
    'board',
    {
      label: 'Diretoria',
      kind: 'approval',
      fields: [
        { id: 'f-valor', label: 'Valor', type: 'number', required: true },
      ],
    },
  ],
]);

function dataOf(values: RunStepData['values']): RunProcessData {
  return new Map([['board', { values, exit: null, note: null, inputs: {} }]]);
}

describe('dados da etapa que se repete', () => {
  it('mostra o caminho e o parecer de cada instância, com um travessão em quem não respondeu', () => {
    const data = dataOf({
      valor: [10, null, 7],
      saida: ['Aprovado', null, 'Rejeitado'],
      parecer: ['Pode seguir', null, null],
    });

    expect(processDataViews({ data, steps: STEPS })).toEqual([
      {
        stepRef: 'board',
        name: 'Diretoria',
        entries: [
          { label: 'Valor', value: '10, —, 7' },
          { label: 'Caminho seguido', value: 'Aprovado, —, Rejeitado' },
          { label: 'Parecer', value: 'Pode seguir, —, —' },
        ],
      },
    ]);
  });

  it('deixa de fora o parecer em que ninguém escreveu', () => {
    const data = dataOf({ saida: ['Aprovado'], parecer: [null] });

    const [board] = processDataViews({ data, steps: STEPS });

    expect(board?.entries).toEqual([
      { label: 'Caminho seguido', value: 'Aprovado' },
    ]);
  });

  it('tira só a lista em que nenhuma instância tem valor', () => {
    expect(
      writtenValues({ valor: [null, null], itens: [], urgente: [null, true] }),
    ).toEqual({ itens: [], urgente: [null, true] });
  });
});
