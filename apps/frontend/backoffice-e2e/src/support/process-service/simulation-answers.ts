import type { SimulationAnswer } from './world';

export interface SingleStep {
  /** O id do bloco no desenho. */
  readonly step: string;
  /** O nome que a tela mostra no título da etapa. */
  readonly name: string;
  readonly kind?: string;
}

const COMPLETED_OUTCOME = { kind: 'completed', label: 'Concluído' };
const NO_TIMES = { dueIn: null, deadline: null, duration: null, until: null };

function tokenOf({ step }: SingleStep): string {
  return `token-${step}`;
}

function openedEffectOf(single: SingleStep) {
  const { step, name, kind = 'task' } = single;
  return {
    type: 'step-opened',
    step,
    token: tokenOf(single),
    kind,
    name,
    waiting: 'person',
  };
}

function resolvedEffectOf({ step, name }: SingleStep) {
  return {
    type: 'step-resolved',
    step,
    name,
    by: 'person',
    exits: [],
    entries: [],
    note: null,
  };
}

function openStepOf(single: SingleStep) {
  const { step, name, kind = 'task' } = single;
  return {
    token: tokenOf(single),
    step,
    kind,
    name,
    within: [],
    state: 'pending',
    waiting: 'person',
    resolution: 'complete',
    choices: [],
    multiple: false,
    exceptions: [],
    fields: [],
    initialValues: {},
    role: null,
    times: NO_TIMES,
  };
}

function runningAnswerOf(single: SingleStep) {
  return {
    status: 'running',
    finished: false,
    outcome: null,
    applied: 0,
    trail: [{ type: 'process-started' }, openedEffectOf(single)],
    open: [openStepOf(single)],
    states: { [single.step]: 'active' },
    takenExits: [],
    data: {},
    issues: [],
    correlations: [],
  };
}

function completedAnswerOf(single: SingleStep) {
  return {
    status: 'completed',
    finished: true,
    outcome: COMPLETED_OUTCOME,
    applied: 1,
    trail: [
      { type: 'process-started' },
      openedEffectOf(single),
      resolvedEffectOf(single),
      { type: 'process-finished', outcome: COMPLETED_OUTCOME },
    ],
    open: [],
    states: { [single.step]: 'done' },
    takenExits: [],
    data: {},
    issues: [],
    correlations: [],
  };
}

/**
 * A simulação de um desenho com uma etapa só, no formato que o serviço dá: sem respostas, a etapa está aberta para uma
 * pessoa concluir; com a resposta dela, o processo termina. Não calcula nada do desenho: é o que a tela precisa para
 * mostrar a etapa e o fim.
 */
export function singleStepSimulation(single: SingleStep): SimulationAnswer {
  return ({ answers }) => {
    const answered = Array.isArray(answers) && answers.length > 0;
    return answered ? completedAnswerOf(single) : runningAnswerOf(single);
  };
}

/**
 * A simulação parada na Convergência em que a volta do ciclo entra, depois do máximo de voltas, no formato que o serviço
 * dá: a trilha com a parada (`cycle-stopped`) e o problema `cycle-limit`.
 */
export function cycleStoppedSimulation(
  merge: Pick<SingleStep, 'step' | 'name'>,
  maxPasses: number,
): SimulationAnswer {
  const { step, name } = merge;
  return () => ({
    status: 'running',
    finished: false,
    outcome: null,
    applied: 0,
    trail: [
      { type: 'process-started' },
      { type: 'cycle-stopped', step, name, token: 'token-1', maxPasses },
    ],
    open: [],
    states: { [step]: 'active' },
    takenExits: [],
    data: {},
    issues: [
      {
        code: 'cycle-limit',
        step,
        nodeId: step,
        answer: null,
        message: `${name}: o ciclo passou de ${maxPasses} voltas e parou aqui.`,
      },
    ],
  });
}

export interface LoopPass {
  /** O Laço: o id do bloco e o nome dele. */
  readonly loop: SingleStep;
  /** A etapa que o Laço repete, aberta para uma pessoa depois da passagem. */
  readonly step: SingleStep;
  /** A passagem que a chegada ao Laço contou, de 1 em diante. */
  readonly pass: number;
  readonly maxPasses: number;
}

/**
 * A simulação parada na etapa que o Laço repete, depois da passagem dada, no formato que o serviço dá: a trilha com a
 * passagem (`loop-passed`) e o andamento do Laço (`progress`). Não conta nada do desenho: o teste diz a passagem.
 */
export function loopPassSimulation(passed: LoopPass): SimulationAnswer {
  const { loop, step, pass, maxPasses } = passed;
  return () => ({
    ...runningAnswerOf(step),
    trail: [
      { type: 'process-started' },
      {
        type: 'loop-passed',
        step: loop.step,
        name: loop.name,
        pass,
        maxPasses,
        exhausted: false,
      },
      openedEffectOf(step),
    ],
    states: { [loop.step]: 'done', [step.step]: 'active' },
    progress: { [loop.step]: { done: pass, total: maxPasses } },
  });
}
