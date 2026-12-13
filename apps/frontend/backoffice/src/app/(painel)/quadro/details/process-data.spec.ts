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

describe('processDataViews: lista de valores', () => {
  it('mostra os itens separados por vírgula, com a data em DD/MM/AAAA', () => {
    const steps: ReadonlyMap<string, VersionStep> = new Map([
      [
        'collect',
        {
          label: 'Coletar',
          kind: 'human-task',
          fields: [
            {
              id: 'f-datas',
              label: 'Datas',
              type: 'list',
              itemType: 'date',
              required: false,
            },
            {
              id: 'f-qtd',
              label: 'Quantidades',
              type: 'list',
              itemType: 'number',
              required: false,
            },
          ],
        },
      ],
    ]);
    const data: RunProcessData = new Map<string, RunStepData>([
      [
        'collect',
        {
          values: {
            datas: ['2026-12-01', '2026-12-24'],
            quantidades: [10, 2.5],
            soltos: ['a', 'b'],
          },
          exit: null,
          note: null,
          inputs: {},
        },
      ],
    ]);

    expect(processDataViews({ data, steps })[0]?.entries).toEqual([
      { label: 'Datas', value: '01/12/2026, 24/12/2026' },
      { label: 'Quantidades', value: '10, 2.5' },
      { label: 'soltos', value: 'a, b' },
    ]);
  });
});

describe('processDataViews: resultado do "para cada"', () => {
  it('mostra a lista de cada campo com o item sem valor como travessão, a marca como Sim ou Não e a data em DD/MM/AAAA', () => {
    const steps: ReadonlyMap<string, VersionStep> = new Map([
      [
        'check',
        {
          label: 'Conferir',
          kind: 'for-each',
          fields: [
            { id: 'f-peso', label: 'Peso', type: 'number', required: false },
            { id: 'f-ok', label: 'Ok', type: 'checkbox', required: false },
            { id: 'f-dia', label: 'Dia', type: 'date', required: false },
          ],
        },
      ],
    ]);
    const data: RunProcessData = new Map<string, RunStepData>([
      [
        'check',
        {
          values: {
            peso: [10, null, 7],
            ok: [true, false, null],
            dia: ['2026-12-15', null, '2026-12-16'],
          },
          exit: null,
          note: null,
          inputs: {},
        },
      ],
    ]);

    expect(processDataViews({ data, steps })[0]?.entries).toEqual([
      { label: 'Peso', value: '10, —, 7' },
      { label: 'Ok', value: 'Sim, Não, —' },
      { label: 'Dia', value: '15/12/2026, —, 16/12/2026' },
    ]);
  });
});
