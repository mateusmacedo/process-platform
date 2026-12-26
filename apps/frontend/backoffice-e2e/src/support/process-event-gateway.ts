/** A amostra da Decisão por evento: depois da "Primeira etapa", o processo segue pela resposta ou pelo prazo. */
import type { BoardWorld } from './board-service/world';
import { seedBinding } from './board-setup';
import type { ProcessRuns } from './execution/process-runs';
import type { OutcomeKind } from './execution/records';
import { MAIN_PROCESS_ID } from './process-documents';
import {
  connect,
  type DraftNode,
  draftDocument,
  endNode,
  startNode,
} from './process-drafts';
import type { ProcessSeed } from './process-service/world';

export const FIRST_STEP = 'Primeira etapa';
const FIRST_STEP_ID = 'task-1';
export const RACE = 'Resposta ou prazo';
export const ANSWER_STEP = 'Resposta chegou';
export const DEADLINE_STEP = 'Prazo';
export const EXPIRED_END = 'Expirou';
export const ANSWER_MESSAGE = 'resposta.recebida';

export interface RaceWaits {
  /** O endereço da espera da resposta. */
  readonly answer: string;
  /** O endereço do temporizador. */
  readonly deadline: string;
}

/** As etapas que esperam na amostra, pelo endereço delas. */
export const SAMPLE_WAITS: RaceWaits = { answer: 'answer', deadline: 'window' };
/** O card em que a execução da amostra começa, na coluna "Em andamento". */
const RACE_CARD_ID = 'item-4';
const DUE_AT = '2030-01-10T12:00:00Z';

export const ANSWER_DECLARATIONS = {
  messages: [{ id: 'm-answer', name: ANSWER_MESSAGE }],
};

const NODES: readonly DraftNode[] = [
  startNode({ x: 200, y: 0 }),
  {
    id: FIRST_STEP_ID,
    type: 'task',
    position: { x: 160, y: 120 },
    data: { label: FIRST_STEP },
  },
  {
    id: 'race',
    type: 'event-gateway',
    position: { x: 200, y: 260 },
    data: { label: RACE },
  },
  {
    id: SAMPLE_WAITS.answer,
    type: 'wait-event',
    position: { x: 0, y: 400 },
    data: {
      label: ANSWER_STEP,
      eventDefinitions: [
        { id: 'd-answer', type: 'message', messageRef: 'm-answer' },
      ],
    },
  },
  {
    id: SAMPLE_WAITS.deadline,
    type: 'timer',
    position: { x: 360, y: 400 },
    data: {
      label: DEADLINE_STEP,
      eventDefinitions: [
        { id: 'd-window', type: 'timer', timeDuration: 'P2D' },
      ],
    },
  },
  endNode({ x: 40, y: 540 }),
  {
    id: 'expired',
    type: 'end',
    position: { x: 400, y: 540 },
    data: { label: EXPIRED_END, outcome: 'expired' },
  },
];

/** Início > "Primeira etapa" > a Decisão, que espera a resposta (até o Fim) ou o prazo de dois dias (até "Expirou"). */
export function eventGatewayProcess(): ProcessSeed {
  const document = {
    ...draftDocument({
      nodes: NODES,
      edges: [
        connect({ source: 'start', target: FIRST_STEP_ID }),
        connect({ source: FIRST_STEP_ID, target: 'race' }),
        connect({ source: 'race', target: SAMPLE_WAITS.answer }),
        connect({ source: 'race', target: SAMPLE_WAITS.deadline }),
        connect({ source: SAMPLE_WAITS.answer, target: 'end' }),
        connect({ source: SAMPLE_WAITS.deadline, target: 'expired' }),
      ],
    }),
    declarations: {
      typeLanguage: 'https://json-schema.org/draft/2020-12/schema',
      itemDefinitions: [],
      errors: [],
      eventDefinitions: [],
      ...ANSWER_DECLARATIONS,
    },
  };
  return {
    id: MAIN_PROCESS_ID,
    name: 'Resposta com prazo',
    draft: document,
    versions: [{ document }],
  };
}

export interface RaceStart {
  readonly board: BoardWorld;
  readonly runs: ProcessRuns;
  readonly waits: RaceWaits;
  /** O desfecho do Fim a que o vencedor leva; sem ele, `completed`. */
  readonly outcome?: OutcomeKind;
}

/** Começa a execução no "Item 4" e conclui a "Primeira etapa": a execução para com as duas esperas da Decisão abertas. */
export function startRace({ board, runs, waits, outcome }: RaceStart): string {
  seedBinding({
    board,
    binding: { triggerColumnId: 'doing', processId: MAIN_PROCESS_ID },
  });
  runs.script({
    processId: MAIN_PROCESS_ID,
    stops: [
      [FIRST_STEP_ID],
      [
        { step: waits.answer, wait: { kind: 'message' } },
        { step: waits.deadline, wait: { kind: 'time', dueAt: DUE_AT } },
      ],
    ],
    outcome,
  });
  const cardId = RACE_CARD_ID;
  const runId = runs.startOnCard({ cardId, bindingKey: MAIN_PROCESS_ID });
  runs.completeElsewhere({
    taskId: runs.taskIdOf({ cardId, stepName: FIRST_STEP }),
    values: {},
  });
  return runId;
}
