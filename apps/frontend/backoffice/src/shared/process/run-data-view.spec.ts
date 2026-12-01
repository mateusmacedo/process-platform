import { approval, end, planOf, step, subprocess } from './engine-test-kit';
import type { StepField } from './fields';
import type { RunData } from './run-data';
import { runDataViews } from './run-data-view';

const fields: readonly StepField[] = [
  {
    id: 'f-valor',
    key: 'valor',
    label: 'Valor',
    type: 'number',
    required: true,
  },
  {
    id: 'f-prazo',
    key: 'prazo',
    label: 'Prazo',
    type: 'date',
    required: false,
  },
  { id: 'f-urgente', label: 'Urgente', type: 'checkbox', required: false },
];

const plan = planOf([
  step({ id: 'inicio', kind: 'start', to: 'pedido' }),
  step({ id: 'pedido', to: 'analise', data: { label: 'Pedido', fields } }),
  approval({ id: 'analise', approved: 'sub', data: { label: '  ' } }),
  subprocess({
    id: 'sub',
    to: 'fim',
    inner: [step({ id: 'avaliar', data: { label: 'Avaliar', fields } })],
    data: { label: 'Análise técnica' },
  }),
  end({ id: 'fim' }),
]);

describe('runDataViews', () => {
  it('devolve nada quando nenhuma etapa produziu dado', () => {
    expect(runDataViews({ plan, data: {} })).toEqual([]);
  });

  it('mostra os valores pelo nome do campo, na ordem do roteiro, prontos para leitura', () => {
    const data: RunData = {
      'sub/avaliar': { values: { valor: 8 } },
      pedido: {
        values: {
          valor: 1500,
          prazo: '2026-12-10',
          'f-urgente': false,
          solto: 'sem campo',
        },
        note: 'Pedido do setor',
      },
    };

    expect(runDataViews({ plan, data })).toEqual([
      {
        stepRef: 'pedido',
        name: 'Pedido',
        entries: [
          { label: 'Valor', value: '1500' },
          { label: 'Prazo', value: '10/12/2026' },
          { label: 'Urgente', value: 'Não' },
          { label: 'solto', value: 'sem campo' },
          { label: 'Observação', value: 'Pedido do setor' },
        ],
      },
      {
        stepRef: 'sub/avaliar',
        name: 'Avaliar',
        entries: [{ label: 'Valor', value: '8' }],
      },
    ]);
  });

  it('mostra o caminho seguido, o parecer da aprovação e as entradas e saídas do subprocesso', () => {
    const data: RunData = {
      analise: { values: {}, exit: 'Aprovado', note: 'Dentro do orçamento' },
      sub: { values: { passou: true }, inputs: { minimo: 7 } },
    };

    expect(runDataViews({ plan, data })).toEqual([
      {
        stepRef: 'analise',
        name: 'Etapa sem nome',
        entries: [
          { label: 'Caminho seguido', value: 'Aprovado' },
          { label: 'Parecer', value: 'Dentro do orçamento' },
        ],
      },
      {
        stepRef: 'sub',
        name: 'Análise técnica',
        entries: [
          { label: 'Entrada: minimo', value: '7' },
          { label: 'passou', value: 'Sim' },
        ],
      },
    ]);
  });

  it('deixa de fora a etapa que só tem dados vazios e a que não está no roteiro', () => {
    const data: RunData = {
      pedido: { values: {} },
      fantasma: { values: { valor: 1 } },
    };

    expect(runDataViews({ plan, data })).toEqual([]);
  });
});
