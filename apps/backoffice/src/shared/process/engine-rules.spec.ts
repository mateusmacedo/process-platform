import { celExpressions } from './cel-expressions';
import { advance, type RunAction, startRun } from './engine';
import {
  ACTED_AT,
  approval,
  end,
  planOf,
  STARTED_AT,
  step,
  subprocess,
  tokenAt,
  tokenRefs,
} from './engine-test-kit';
import type { ExpressionEngine } from './expression';
import type { StepField } from './fields';
import type { PlanExit, PlanStep, ProcessPlan } from './plan';
import type { ProcessRun } from './run';

const orderFields: readonly StepField[] = [
  {
    id: 'f-valor',
    key: 'valor',
    label: 'Valor',
    type: 'number',
    required: true,
  },
  {
    id: 'f-urgente',
    key: 'urgente',
    label: 'Urgente',
    type: 'checkbox',
    required: false,
  },
  {
    id: 'f-prazo',
    key: 'prazo',
    label: 'Prazo',
    type: 'date',
    required: false,
  },
];

const order: PlanStep = step({
  id: 'pedido',
  to: 'decisao',
  data: { key: 'pedido', fields: orderFields },
});

interface RuleExitParams {
  readonly id: string;
  readonly to: string;
  readonly condition?: string;
}

function ruleExit(params: RuleExitParams): PlanExit {
  const { id, to, condition } = params;
  return { id, meaning: 'branch', label: id, to, condition };
}

interface DecisionParams {
  readonly exits: readonly PlanExit[];
  readonly data?: Partial<PlanStep>;
}

function decision(params: DecisionParams): PlanStep {
  const { exits, data = {} } = params;
  return {
    id: 'decisao',
    kind: 'decision',
    label: 'Decisão',
    automatic: true,
    exits,
    ...data,
  };
}

const byAmount: readonly PlanExit[] = [
  ruleExit({
    id: 'alto',
    to: 'diretoria',
    condition: 'etapas.pedido.valor > 1000',
  }),
  ruleExit({
    id: 'medio',
    to: 'gerencia',
    condition: 'etapas.pedido.valor > 100',
  }),
];

function planWith(subject: PlanStep): ProcessPlan {
  return planOf([
    step({ id: 'inicio', kind: 'start', to: 'pedido' }),
    order,
    subject,
    step({ id: 'diretoria', to: 'fim' }),
    step({ id: 'gerencia', to: 'fim' }),
    step({ id: 'compras', to: 'fim' }),
    end({ id: 'fim' }),
  ]);
}

interface BeginParams {
  readonly plan: ProcessPlan;
  readonly expressions?: ExpressionEngine;
}

function begin(params: BeginParams): ProcessRun {
  const result = startRun({
    definitionId: 'process-1',
    version: 1,
    name: 'Processo',
    plan: params.plan,
    at: STARTED_AT,
    expressions: params.expressions,
  });
  if (!result.ok) {
    throw new Error(result.refusal.message);
  }
  return result.run;
}

interface ActParams extends BeginParams {
  readonly run: ProcessRun;
  readonly action: RunAction;
}

function act(params: ActParams): ProcessRun {
  const { plan, run, action, expressions } = params;
  const result = advance({ plan, run, action, at: ACTED_AT, expressions });
  if (!result.ok) {
    throw new Error(result.refusal.message);
  }
  return result.run;
}

interface OrderParams extends BeginParams {
  /** Valor do pedido, como a pessoa digita. */
  readonly amount: string;
}

/** Inicia o processo e conclui o pedido com o valor dado. */
function afterOrder(params: OrderParams): ProcessRun {
  const { plan, expressions = celExpressions, amount } = params;
  const run = begin({ plan, expressions });
  return act({
    plan,
    run,
    expressions,
    action: {
      kind: 'complete',
      tokenId: tokenAt({ run, stepRef: 'pedido' }).id,
      values: { 'f-valor': amount, 'f-urgente': true, 'f-prazo': '2026-12-10' },
    },
  });
}

function lastDetails(run: ProcessRun): readonly (string | undefined)[] {
  return run.log.slice(-2).map((event) => `${event.kind}: ${event.detail}`);
}

describe('dados entre etapas no motor', () => {
  it('não cria o campo de dados enquanto nenhuma etapa produz dado', () => {
    const run = begin({ plan: planWith(decision({ exits: byAmount })) });

    expect(run.data).toBeUndefined();
  });

  it('guarda os valores da etapa concluída com o tipo de cada campo, pela chave', () => {
    const plan = planWith(
      decision({ exits: byAmount, data: { automatic: false } }),
    );

    const run = afterOrder({ plan, amount: '1500' });

    expect(run.data?.pedido).toEqual({
      values: { valor: 1500, urgente: true, prazo: '2026-12-10' },
    });
  });

  it('segue sozinho pela primeira saída com a condição atendida e registra a escolha', () => {
    const plan = planWith(decision({ exits: byAmount }));

    const run = afterOrder({ plan, amount: '1500' });

    expect(tokenRefs(run)).toEqual(['diretoria']);
    expect(lastDetails(run)).toEqual([
      'step: undefined',
      'choice: alto (pela regra)',
    ]);
    expect(run.data?.decisao).toEqual({ values: {}, exit: 'alto' });
  });

  it('segue pela saída padrão quando nenhuma condição é atendida', () => {
    const exits = [...byAmount, ruleExit({ id: 'baixo', to: 'compras' })];
    const plan = planWith(
      decision({ exits, data: { defaultExitId: 'baixo' } }),
    );

    const run = afterOrder({ plan, amount: '50' });

    expect(tokenRefs(run)).toEqual(['compras']);
    expect(run.data?.decisao?.exit).toBe('baixo');
  });

  it('deixa a escolha com uma pessoa, com o motivo na trilha, quando nenhuma saída serve', () => {
    const plan = planWith(decision({ exits: byAmount }));

    const stopped = afterOrder({ plan, amount: '50' });

    expect(tokenRefs(stopped)).toEqual(['decisao']);
    expect(stopped.log.at(-1)).toMatchObject({
      kind: 'rule',
      label: 'Decisão',
      detail: 'Nenhuma condição foi atendida. A escolha ficou com uma pessoa.',
    });

    const chosen = act({
      plan,
      run: stopped,
      expressions: celExpressions,
      action: {
        kind: 'choose',
        tokenId: tokenAt({ run: stopped, stepRef: 'decisao' }).id,
        exitIds: ['medio'],
      },
    });
    expect(tokenRefs(chosen)).toEqual(['gerencia']);
    expect(chosen.data?.decisao?.exit).toBe('medio');
  });

  it('deixa a escolha com uma pessoa quando uma condição não pode ser calculada', () => {
    const exits = [
      ruleExit({
        id: 'alto',
        to: 'diretoria',
        condition: 'etapas.pedido.desconto > 10',
      }),
    ];
    const plan = planWith(decision({ exits }));

    const run = afterOrder({ plan, amount: '1500' });

    expect(tokenRefs(run)).toEqual(['decisao']);
    expect(run.log.at(-1)?.detail).toBe(
      'alto: O dado "desconto" não existe ou ainda não foi preenchido. A escolha ficou com uma pessoa.',
    );
  });

  it('recusa como condição o que não resulta em verdadeiro ou falso', () => {
    const exits = [
      ruleExit({
        id: 'alto',
        to: 'diretoria',
        condition: 'etapas.pedido.valor * 2',
      }),
    ];
    const plan = planWith(decision({ exits }));

    const run = afterOrder({ plan, amount: '1500' });

    expect(run.log.at(-1)?.detail).toBe(
      'alto: A condição precisa resultar em verdadeiro ou falso. A escolha ficou com uma pessoa.',
    );
  });

  it('na decisão inclusiva, segue por todas as saídas atendidas', () => {
    const subject = decision({
      exits: byAmount,
      data: { kind: 'inclusive-split' },
    });
    const plan = planWith(subject);

    const run = afterOrder({ plan, amount: '1500' });

    expect(tokenRefs(run)).toEqual(['diretoria', 'gerencia']);
    expect(run.data?.decisao?.exit).toBe('alto, medio');
  });

  it('sem linguagem de expressão, a decisão automática espera uma pessoa, sem aviso', () => {
    const plan = planWith(decision({ exits: byAmount }));
    const started = begin({ plan });

    const run = act({
      plan,
      run: started,
      action: {
        kind: 'complete',
        tokenId: tokenAt({ run: started, stepRef: 'pedido' }).id,
        values: { 'f-valor': '1500' },
      },
    });

    expect(tokenRefs(run)).toEqual(['decisao']);
    expect(run.log.at(-1)?.kind).toBe('step');
  });

  it('guarda a saída e o parecer da aprovação, e a decisão seguinte os lê', () => {
    const review = approval({
      id: 'analise',
      approved: 'decisao',
      rejected: 'decisao',
      data: { key: 'analise' },
    });
    const exits = [
      ruleExit({
        id: 'refazer',
        to: 'compras',
        condition:
          'etapas.analise.saida == "Rejeitado" && etapas.analise.parecer != ""',
      }),
      ruleExit({ id: 'seguir', to: 'diretoria' }),
    ];
    const plan = planOf([
      step({ id: 'inicio', kind: 'start', to: 'analise' }),
      review,
      decision({ exits, data: { defaultExitId: 'seguir' } }),
      step({ id: 'diretoria', to: 'fim' }),
      step({ id: 'compras', to: 'fim' }),
      end({ id: 'fim' }),
    ]);
    const started = begin({ plan, expressions: celExpressions });

    const run = act({
      plan,
      run: started,
      expressions: celExpressions,
      action: {
        kind: 'choose',
        tokenId: tokenAt({ run: started, stepRef: 'analise' }).id,
        exitIds: ['rejected'],
        note: 'Falta o orçamento',
      },
    });

    expect(run.data?.analise).toEqual({
      values: {},
      exit: 'Rejeitado',
      note: 'Falta o orçamento',
    });
    expect(tokenRefs(run)).toEqual(['compras']);
  });
});

describe('dados do subprocesso', () => {
  const innerFields: readonly StepField[] = [
    {
      id: 'f-nota',
      key: 'nota',
      label: 'Nota',
      type: 'number',
      required: true,
    },
  ];

  function nested(data: Partial<PlanStep>): ProcessPlan {
    return planOf([
      step({ id: 'inicio', kind: 'start', to: 'pedido' }),
      { ...order, exits: [{ id: 'out', meaning: 'next', to: 'analise' }] },
      subprocess({
        id: 'analise',
        to: 'decisao',
        inner: [
          step({ id: 'comeco', kind: 'start', to: 'avaliar' }),
          step({
            id: 'avaliar',
            data: { key: 'avaliar', fields: innerFields },
          }),
        ],
        data: { key: 'analise', ...data },
      }),
      decision({
        exits: [
          ruleExit({
            id: 'aprovado',
            to: 'diretoria',
            condition: 'etapas.analise.passou',
          }),
          ruleExit({ id: 'de-novo', to: 'analise' }),
        ],
        data: { defaultExitId: 'de-novo' },
      }),
      step({ id: 'diretoria', to: 'fim' }),
      end({ id: 'fim' }),
    ]);
  }

  const mappings: Partial<PlanStep> = {
    dataInputs: [{ key: 'minimo', expression: 'etapas.pedido.valor / 100' }],
    dataOutputs: [
      { key: 'passou', expression: 'etapas.avaliar.nota >= entrada.minimo' },
    ],
  };

  interface GradeParams {
    readonly plan: ProcessPlan;
    readonly run: ProcessRun;
    readonly grade: string;
  }

  function grade(params: GradeParams): ProcessRun {
    const { plan, run } = params;
    return act({
      plan,
      run,
      expressions: celExpressions,
      action: {
        kind: 'complete',
        tokenId: tokenAt({ run, stepRef: 'analise/avaliar' }).id,
        values: { 'f-nota': params.grade },
      },
    });
  }

  it('calcula as entradas ao começar e as saídas ao terminar, e o nível de fora lê as saídas', () => {
    const plan = nested(mappings);
    const entered = afterOrder({ plan, amount: '700' });

    expect(entered.data?.analise).toEqual({
      values: {},
      inputs: { minimo: 7 },
    });

    const run = grade({ plan, run: entered, grade: '8' });

    expect(run.data?.analise).toEqual({
      values: { passou: true },
      inputs: { minimo: 7 },
    });
    expect(tokenRefs(run)).toEqual(['diretoria']);
  });

  it('ao entrar de novo no subprocesso, apaga o que a passagem anterior deixou dentro dele', () => {
    const plan = nested(mappings);
    const entered = afterOrder({ plan, amount: '700' });

    const again = grade({ plan, run: entered, grade: '5' });

    expect(tokenRefs(again)).toEqual(['analise', 'analise/avaliar']);
    expect(again.data?.['analise/avaliar']).toBeUndefined();
    expect(again.data?.analise).toEqual({ values: {}, inputs: { minimo: 7 } });
  });

  it('registra na trilha a entrada e a saída que não puderam ser calculadas', () => {
    const plan = nested({
      dataInputs: [{ key: 'minimo', expression: 'etapas.pedido.desconto' }],
      dataOutputs: [{ key: 'passou', expression: 'etapas.avaliar.nota >' }],
    });
    const entered = afterOrder({ plan, amount: '700' });

    expect(entered.log.at(-1)).toMatchObject({
      kind: 'rule',
      detail:
        'Entradas não calculadas. minimo: O dado "desconto" não existe ou ainda não foi preenchido.',
    });
    expect(entered.data?.analise).toEqual({ values: {} });

    const run = grade({ plan, run: entered, grade: '8' });
    const notices = run.log.filter((event) => event.kind === 'rule');

    expect(notices.at(1)?.detail).toBe(
      'Saídas não calculadas. passou: A expressão tem um erro de escrita perto da posição 21.',
    );
  });
});
