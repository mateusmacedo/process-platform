import { celExpressions } from '@/shared/process/cel-expressions';
import { advance, type RunAction } from '@/shared/process/engine';
import {
  ACTED_AT,
  approval,
  end,
  planOf,
  step,
  subprocess,
  tokenAt,
} from '@/shared/process/engine-test-kit';
import type { StepField } from '@/shared/process/fields';
import type { ProcessPlan } from '@/shared/process/plan';
import type { ProcessRun } from '@/shared/process/run';

import type { Board, BoardCard } from './board';
import { NO_PROCESS_DATA, processData } from './process-data';
import {
  boardProcess,
  cardOf,
  processBoard,
  runningCard,
  runOf,
} from './process-test-data';

const orderFields: readonly StepField[] = [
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
  {
    id: 'f-urgente',
    key: 'urgente',
    label: 'Urgente',
    type: 'checkbox',
    required: false,
  },
];

const reviewFields: readonly StepField[] = [
  {
    id: 'f-total',
    key: 'total',
    label: 'Total',
    type: 'number',
    required: false,
    initial: 'etapas.pedido.valor * 2',
  },
  {
    id: 'f-obs',
    key: 'obs',
    label: 'Observação',
    type: 'text',
    required: false,
    initial: 'etapas.analise.parecer',
  },
  {
    id: 'f-livre',
    key: 'livre',
    label: 'Livre',
    type: 'text',
    required: false,
  },
];

/** inicio > pedido (campos) > analise (aprovação) > revisar (campos com valor inicial) > fim. */
const plan: ProcessPlan = planOf([
  step({ id: 'inicio', kind: 'start', to: 'pedido' }),
  step({
    id: 'pedido',
    to: 'analise',
    data: { label: 'Pedido', key: 'pedido', fields: orderFields },
  }),
  approval({
    id: 'analise',
    approved: 'revisar',
    rejected: 'fim',
    data: { label: 'Análise', key: 'analise' },
  }),
  step({
    id: 'revisar',
    to: 'fim',
    data: { label: 'Revisar', key: 'revisar', fields: reviewFields },
  }),
  end({ id: 'fim' }),
]);

interface ActParams {
  readonly plan: ProcessPlan;
  readonly run: ProcessRun;
  readonly action: RunAction;
}

function act(params: ActParams): ProcessRun {
  const result = advance({
    ...params,
    at: ACTED_AT,
    expressions: celExpressions,
  });
  if (!result.ok) {
    throw new Error(result.refusal.message);
  }
  return result.run;
}

interface BoardWithParams {
  readonly plan: ProcessPlan;
  readonly run: (started: ProcessRun) => ProcessRun;
}

/** Quadro com um card cuja execução andou até onde `run` a leva. */
function boardWith(params: BoardWithParams): Board {
  const started = runningCard({ id: 'a', plan: params.plan });
  const card: BoardCard = { ...started, process: params.run(runOf(started)) };
  return processBoard({
    todo: [card],
    processes: [boardProcess(params.plan)],
  });
}

function afterApproval(started: ProcessRun): ProcessRun {
  const ordered = act({
    plan,
    run: started,
    action: {
      kind: 'complete',
      tokenId: tokenAt({ run: started, stepRef: 'pedido' }).id,
      values: { 'f-valor': '1500', 'f-prazo': '2026-12-10', 'f-urgente': true },
    },
  });
  return act({
    plan,
    run: ordered,
    action: {
      kind: 'choose',
      tokenId: tokenAt({ run: ordered, stepRef: 'analise' }).id,
      exitIds: ['approved'],
      note: 'Dentro do orçamento',
    },
  });
}

describe('processData', () => {
  it('devolve nada para o card sem processo e para o quadro sem o roteiro', () => {
    const board = processBoard({
      todo: [{ id: 'a', title: 'Card a' }, runningCard({ id: 'b', plan })],
    });

    expect(processData({ board, card: cardOf({ board, cardId: 'a' }) })).toBe(
      NO_PROCESS_DATA,
    );
    expect(processData({ board, card: cardOf({ board, cardId: 'b' }) })).toBe(
      NO_PROCESS_DATA,
    );
  });

  it('devolve listas vazias enquanto nenhuma etapa produziu dado', () => {
    const board = boardWith({ plan, run: (started) => started });

    const data = processData({ board, card: cardOf({ board, cardId: 'a' }) });

    expect(data).toEqual({ steps: [], initials: {} });
  });

  it('mostra o que cada etapa produziu, na ordem do roteiro e pronto para leitura', () => {
    const board = boardWith({ plan, run: afterApproval });

    const data = processData({ board, card: cardOf({ board, cardId: 'a' }) });

    expect(data.steps).toEqual([
      {
        stepRef: 'pedido',
        name: 'Pedido',
        entries: [
          { label: 'Valor', value: '1500' },
          { label: 'Prazo', value: '10/12/2026' },
          { label: 'Urgente', value: 'Sim' },
        ],
      },
      {
        stepRef: 'analise',
        name: 'Análise',
        entries: [
          { label: 'Caminho seguido', value: 'Aprovado' },
          { label: 'Parecer', value: 'Dentro do orçamento' },
        ],
      },
    ]);
  });

  it('calcula o valor inicial dos campos da etapa à espera de ação, pela ficha', () => {
    const board = boardWith({ plan, run: afterApproval });
    const card = cardOf({ board, cardId: 'a' });
    const tokenId = tokenAt({ run: runOf(card), stepRef: 'revisar' }).id;

    const data = processData({ board, card });

    expect(data.initials).toEqual({
      [tokenId]: { 'f-total': '3000', 'f-obs': 'Dentro do orçamento' },
    });
  });

  it('mostra as entradas e as saídas do subprocesso e a observação da etapa comum', () => {
    const nested: ProcessPlan = planOf([
      step({ id: 'inicio', kind: 'start', to: 'pedido' }),
      step({
        id: 'pedido',
        to: 'sub',
        data: { label: 'Pedido', key: 'pedido', fields: orderFields },
      }),
      subprocess({
        id: 'sub',
        to: 'fim',
        inner: [
          step({ id: 'comeco', kind: 'start', to: 'avaliar' }),
          step({ id: 'avaliar', data: { label: 'Avaliar', key: 'avaliar' } }),
        ],
        data: {
          label: 'Análise',
          key: 'analise',
          dataInputs: [
            { key: 'minimo', expression: 'etapas.pedido.valor / 100' },
          ],
          dataOutputs: [{ key: 'folga', expression: 'entrada.minimo > 10' }],
        },
      }),
      end({ id: 'fim' }),
    ]);
    const board = boardWith({
      plan: nested,
      run: (started) => {
        const ordered = act({
          plan: nested,
          run: started,
          action: {
            kind: 'complete',
            tokenId: tokenAt({ run: started, stepRef: 'pedido' }).id,
            values: { 'f-valor': '1500' },
            note: 'Pedido do setor',
          },
        });
        return act({
          plan: nested,
          run: ordered,
          action: {
            kind: 'complete',
            tokenId: tokenAt({ run: ordered, stepRef: 'sub/avaliar' }).id,
          },
        });
      },
    });

    const data = processData({ board, card: cardOf({ board, cardId: 'a' }) });

    expect(data.steps).toEqual([
      {
        stepRef: 'pedido',
        name: 'Pedido',
        entries: [
          { label: 'Valor', value: '1500' },
          { label: 'Observação', value: 'Pedido do setor' },
        ],
      },
      {
        stepRef: 'sub',
        name: 'Análise',
        entries: [
          { label: 'Entrada: minimo', value: '15' },
          { label: 'folga', value: 'Sim' },
        ],
      },
    ]);
  });
});
