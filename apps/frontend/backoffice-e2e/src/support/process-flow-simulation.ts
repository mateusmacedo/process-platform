/** As respostas do `process` simulado para o tempo no meio do fluxo e para o Fim com término. */
import {
  CHARGE_ID,
  REFUSED_END,
  TIMER_ID,
  TIMER_STEP,
} from './process-flow-events';
import type {
  SimulationBody,
  SimulationRequest,
} from './process-service/records';

const SIMULATED_TIMER = { step: TIMER_ID, name: TIMER_STEP };
const TIMER_TOKEN = 'token-window';
const REFUSED = { kind: 'rejected', label: 'Recusado' };
const NO_TIMES = { dueIn: null, deadline: null, duration: null, until: null };
const STARTED = { type: 'process-started' };

const TIMER_OPENED = {
  ...SIMULATED_TIMER,
  type: 'step-opened',
  token: TIMER_TOKEN,
  kind: 'timer',
};

const OPEN_TIMER = {
  ...SIMULATED_TIMER,
  token: TIMER_TOKEN,
  kind: 'timer',
  within: [],
  state: 'pending',
  resolution: 'complete',
  choices: [],
  multiple: false,
  exceptions: [],
  boundaryTimers: [],
  fields: [],
  initialValues: {},
  role: null,
};

const RUNNING = {
  status: 'running',
  finished: false,
  outcome: null,
  applied: 0,
  states: { [TIMER_ID]: 'active' },
  takenExits: [],
  data: {},
  issues: [],
  correlations: [],
};

const WAITING_TIME: SimulationBody = {
  ...RUNNING,
  trail: [STARTED, { ...TIMER_OPENED, waiting: 'time' }],
  open: [
    {
      ...OPEN_TIMER,
      waiting: 'time',
      times: {
        ...NO_TIMES,
        timer: { timeDate: null, timeDuration: 'P2D', timeCycle: null },
      },
    },
  ],
};

const TERMINATED: SimulationBody = {
  ...RUNNING,
  status: 'completed',
  finished: true,
  outcome: REFUSED,
  applied: 1,
  trail: [
    STARTED,
    { ...TIMER_OPENED, waiting: 'time' },
    {
      ...SIMULATED_TIMER,
      type: 'step-resolved',
      by: 'deadline',
      exits: [],
      entries: [],
      note: null,
    },
    {
      ...REFUSED_END,
      type: 'scope-terminated',
      scope: null,
      cancelledActivities: [CHARGE_ID],
      cancelledSteps: 2,
      cancelledItems: 0,
      droppedArrivals: 0,
    },
    { type: 'process-finished', outcome: REFUSED },
  ],
  open: [],
  states: { [TIMER_ID]: 'done', [REFUSED_END.step]: 'done' },
};

/** A etapa de tempo aberta e, vencido o prazo, o término que encerra o processo com duas etapas abertas. */
export function timedTermination({
  answers,
}: SimulationRequest): SimulationBody {
  const answered = Array.isArray(answers) && answers.length > 0;
  return answered ? TERMINATED : WAITING_TIME;
}

export const UNCALCULATED_TIME = `${TIMER_STEP}: Tempo da espera não calculado. (o campo prazo está vazio) A etapa ficou com uma pessoa.`;

/** A etapa de tempo cuja expressão não deu para calcular: o serviço a entrega a uma pessoa, com o problema. */
export function uncalculatedTime(): SimulationBody {
  return {
    ...RUNNING,
    trail: [STARTED, { ...TIMER_OPENED, waiting: 'person' }],
    open: [{ ...OPEN_TIMER, waiting: 'person', times: NO_TIMES }],
    issues: [
      {
        code: 'timer-not-evaluated',
        message: UNCALCULATED_TIME,
        step: TIMER_ID,
      },
    ],
  };
}
