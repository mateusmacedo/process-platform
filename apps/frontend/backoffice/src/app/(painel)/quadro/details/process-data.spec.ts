import type {
  RunProcessData,
  RunStepData,
} from '@/shared/api/run-data-contract';

import { processDataViews } from './process-data';
import type { VersionStep } from './version-steps';

const STEPS: ReadonlyMap<string, VersionStep> = new Map([
  [
    'order',
    {
      label: 'Pedido',
      kind: 'human-task',
      fields: [
        { id: 'f-valor', label: 'Valor', type: 'number', required: true },
        {
          id: 'f-urgente',
          label: 'Urgente',
          type: 'checkbox',
          required: false,
        },
        {
          id: 'f-entrega',
          label: 'Prazo',
          type: 'date',
          required: false,
          key: 'data_de_entrega',
        },
      ],
    },
  ],
  ['approve', { label: 'Aprovar', kind: 'approval', fields: [] }],
  ['range', { label: '  ', kind: 'decision', fields: [] }],
]);

describe('processDataViews', () => {
  it('dá o nome da etapa e o rótulo de cada campo pela chave do dado, com a caixa e a data como a pessoa lê', () => {
    const data: RunProcessData = new Map<string, RunStepData>([
      [
        'order',
        {
          values: { valor: 500, urgente: true, data_de_entrega: '2026-12-20' },
          exit: null,
          note: 'Para a semana',
          inputs: {},
        },
      ],
      ['approve', { values: {}, exit: 'Aprovado', note: 'Ok', inputs: {} }],
    ]);

    expect(processDataViews({ data, steps: STEPS })).toEqual([
      {
        stepRef: 'order',
        name: 'Pedido',
        entries: [
          { label: 'Valor', value: '500' },
          { label: 'Urgente', value: 'Sim' },
          { label: 'Prazo', value: '20/12/2026' },
          { label: 'Observação', value: 'Para a semana' },
        ],
      },
      {
        stepRef: 'approve',
        name: 'Aprovar',
        entries: [
          { label: 'Caminho seguido', value: 'Aprovado' },
          { label: 'Parecer', value: 'Ok' },
        ],
      },
    ]);
  });

  it('mostra as entradas do subprocesso e a caixa desmarcada', () => {
    const data: RunProcessData = new Map<string, RunStepData>([
      [
        'payment',
        {
          values: { pago: false },
          exit: null,
          note: null,
          inputs: { valor: 500 },
        },
      ],
    ]);

    expect(processDataViews({ data, steps: new Map() })).toEqual([
      {
        stepRef: 'payment',
        name: 'payment',
        entries: [
          { label: 'Entrada: valor', value: '500' },
          { label: 'pago', value: 'Não' },
        ],
      },
    ]);
  });

  it('dá nome à etapa sem título e deixa de fora a etapa sem dado', () => {
    const data: RunProcessData = new Map<string, RunStepData>([
      ['range', { values: {}, exit: 'Baixo', note: null, inputs: {} }],
      ['order', { values: {}, exit: null, note: null, inputs: {} }],
    ]);

    expect(processDataViews({ data, steps: STEPS })).toEqual([
      {
        stepRef: 'range',
        name: 'Etapa sem nome',
        entries: [{ label: 'Caminho seguido', value: 'Baixo' }],
      },
    ]);
  });
});
