import {
  ACTED_AT,
  begin,
  branching,
  end,
  planOf,
  resolve,
  STARTED_AT,
  step,
  subprocess,
} from './engine-test-kit';
import { planMilestones } from './plan';
import { parsePlan } from './plan-parse';
import { parseRun } from './run';

/** Roteiro com marco na primeira tarefa e no Fim: start > a (Em execução) > b > end (Aprovado). */
const milestonePlan = planOf([
  step({ id: 'start', kind: 'start', to: 'a' }),
  step({ id: 'a', to: 'b', data: { milestone: 'Em execução' } }),
  step({ id: 'b', to: 'end' }),
  { ...end({ id: 'end' }), milestone: 'Aprovado' },
]);

/** Roteiro com volta: start > a (Em execução) > d, que volta para a ou segue para o Fim. */
const loopPlan = planOf([
  step({ id: 'start', kind: 'start', to: 'a' }),
  step({ id: 'a', to: 'd', data: { milestone: 'Em execução' } }),
  branching({
    id: 'd',
    kind: 'decision',
    branches: { again: 'a', done: 'end' },
  }),
  end({ id: 'end' }),
]);

describe('marcos do quadro na execução', () => {
  it('registra o marco da etapa a que a execução chega', () => {
    const run = begin(milestonePlan);

    expect(run.milestone).toEqual({
      name: 'Em execução',
      at: STARTED_AT,
      count: 1,
    });
    expect(run.log).toContainEqual({
      at: STARTED_AT,
      kind: 'milestone',
      stepRef: 'a',
      label: 'a',
      detail: 'Em execução',
    });
  });

  it('mantém o último marco enquanto passa por etapa sem marco e conta o do Fim', () => {
    const atB = resolve({
      plan: milestonePlan,
      run: begin(milestonePlan),
      stepRef: 'a',
    });
    const finished = resolve({ plan: milestonePlan, run: atB, stepRef: 'b' });

    expect(atB.milestone).toEqual({
      name: 'Em execução',
      at: STARTED_AT,
      count: 1,
    });
    expect(finished.status).toBe('completed');
    expect(finished.milestone).toEqual({
      name: 'Aprovado',
      at: ACTED_AT,
      count: 2,
    });
  });

  it('conta de novo o marco alcançado numa volta do processo', () => {
    const atDecision = resolve({
      plan: loopPlan,
      run: begin(loopPlan),
      stepRef: 'a',
    });

    const back = resolve({
      plan: loopPlan,
      run: atDecision,
      stepRef: 'd',
      exitIds: ['again'],
    });

    expect(back.milestone).toEqual({
      name: 'Em execução',
      at: ACTED_AT,
      count: 2,
    });
  });

  it('deixa a execução sem marco quando o roteiro não tem nenhum', () => {
    const plain = planOf([
      step({ id: 'start', kind: 'start', to: 'a' }),
      step({ id: 'a', to: 'end' }),
      end({ id: 'end' }),
    ]);

    const run = begin(plain);

    expect(run.milestone).toBeUndefined();
    expect(run.log.some((event) => event.kind === 'milestone')).toBe(false);
  });

  it('lê o marco da execução guardada e descarta o que vier fora do formato', () => {
    const stored = JSON.parse(JSON.stringify(begin(milestonePlan)));

    expect(parseRun(stored)?.milestone).toEqual({
      name: 'Em execução',
      at: STARTED_AT,
      count: 1,
    });
    expect(
      parseRun({ ...stored, milestone: { name: 'Em execução', count: 0 } })
        ?.milestone,
    ).toBeUndefined();
    expect(parseRun({ ...stored, milestone: 'Em execução' })).toMatchObject({
      status: 'running',
      milestone: undefined,
    });
  });
});

describe('marcos do roteiro', () => {
  it('lista os marcos na ordem das etapas, sem repetição, com os de dentro dos subprocessos', () => {
    const plan = planOf([
      step({ id: 'start', kind: 'start', to: 'a' }),
      step({ id: 'a', to: 'sub', data: { milestone: 'Em execução' } }),
      subprocess({
        id: 'sub',
        to: 'b',
        inner: [
          step({ id: 'in', to: 'out', data: { milestone: 'Em revisão' } }),
          end({ id: 'out' }),
        ],
      }),
      step({ id: 'b', to: 'end', data: { milestone: 'Em execução' } }),
      { ...end({ id: 'end' }), milestone: 'Aprovado' },
    ]);

    expect(planMilestones(plan)).toEqual([
      'Em execução',
      'Em revisão',
      'Aprovado',
    ]);
    expect(planMilestones(loopPlan)).toEqual(['Em execução']);
  });

  it('mantém o marco ao ler o roteiro guardado', () => {
    const stored = JSON.parse(JSON.stringify(milestonePlan));

    const plan = parsePlan(stored);

    expect(plan?.steps.map((item) => item.milestone)).toEqual([
      undefined,
      'Em execução',
      undefined,
      'Aprovado',
    ]);
  });
});
