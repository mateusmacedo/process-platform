/** As respostas do `process` simulado para o Início por evento e para a Decisão por evento, tiradas do desenho pedido. */
import { startsOfDocument } from './execution/process-starts';
import { type GraphNode, graphOf, textOf } from './execution/step-graph';
import type {
  JsonObject,
  SimulationBody,
  SimulationRequest,
} from './process-service/records';

const NO_TIMES = { dueIn: null, deadline: null, duration: null, until: null };
const EXPIRED = { kind: 'expired', label: 'Expirado' };

const RUNNING = {
  status: 'running',
  finished: false,
  outcome: null,
  takenExits: [],
  data: {},
  issues: [],
  correlations: [],
};

function named({ id, data }: GraphNode): JsonObject {
  return { step: id, name: textOf(data.label) };
}

function tokenOf({ id }: GraphNode): string {
  return `token-${id}`;
}

type Waiting = 'person' | 'message' | 'time';

interface OpenStep {
  readonly node: GraphNode;
  readonly waiting: Waiting;
}

function openedEffect({ node, waiting }: OpenStep): JsonObject {
  return {
    ...named(node),
    type: 'step-opened',
    token: tokenOf(node),
    kind: node.type,
    waiting,
  };
}

function openStep({ node, waiting }: OpenStep): JsonObject {
  return {
    ...named(node),
    token: tokenOf(node),
    kind: node.type,
    within: [],
    state: 'pending',
    waiting,
    resolution: 'complete',
    choices: [],
    multiple: false,
    exceptions: [],
    boundaryTimers: [],
    times: NO_TIMES,
    fields: [],
    initialValues: {},
    role: null,
  };
}

interface OpenAnswer {
  readonly trail: readonly JsonObject[];
  readonly steps: readonly OpenStep[];
  readonly applied: number;
}

function waitingFor({ trail, steps, applied }: OpenAnswer): SimulationBody {
  return {
    ...RUNNING,
    applied,
    trail: [...trail, ...steps.map(openedEffect)],
    open: steps.map(openStep),
    states: Object.fromEntries(steps.map(({ node }) => [node.id, 'active'])),
  };
}

interface NodeSearch {
  readonly document: JsonObject;
  readonly matches: (node: GraphNode) => boolean;
}

function nodeOf({ document, matches }: NodeSearch): GraphNode {
  const found = graphOf(document.graph).nodes.find(matches);
  if (found === undefined) {
    throw new Error('O desenho simulado no e2e não tem o bloco esperado.');
  }
  return found;
}

/** A "Primeira etapa" do processo da base, a única tarefa sem tipo dos desenhos destes specs. */
function firstStep(document: JsonObject): GraphNode {
  return nodeOf({ document, matches: ({ type }) => type === 'task' });
}

/**
 * Começa pelo Início que o pedido escolheu e para na "Primeira etapa".
 *
 * WHY: a tela só pede a simulação depois da escolha, e o serviço recusa o pedido sem ela.
 */
export function startedByChoice({
  document,
  start,
}: SimulationRequest): SimulationBody {
  const chosen = startsOfDocument(document).find(
    ({ nodeId }) => nodeId === start?.nodeId,
  );
  if (chosen === undefined) {
    throw new Error('A simulação do e2e foi pedida sem o Início escolhido.');
  }
  const { nodeId, name, kind, eventName } = chosen;
  const started = {
    type: 'process-started',
    step: nodeId,
    name,
    ...(kind === 'none' ? {} : { trigger: kind }),
    ...(eventName === undefined ? {} : { eventName }),
  };
  return waitingFor({
    trail: [started],
    steps: [{ node: firstStep(document), waiting: 'person' }],
    applied: 0,
  });
}

const STARTED = { type: 'process-started' };

interface RaceNodes {
  readonly race: GraphNode;
  readonly answer: GraphNode;
  readonly deadline: GraphNode;
}

function raceNodes(document: JsonObject): RaceNodes {
  const ofType = (type: string) =>
    nodeOf({ document, matches: (node) => node.type === type });
  return {
    race: ofType('event-gateway'),
    answer: ofType('wait-event'),
    deadline: ofType('timer'),
  };
}

function deadlineWon({ race, answer, deadline }: RaceNodes): SimulationBody {
  return {
    ...RUNNING,
    status: 'completed',
    finished: true,
    outcome: EXPIRED,
    applied: 2,
    trail: [
      STARTED,
      {
        ...named(race),
        type: 'event-race-decided',
        winner: deadline.id,
        winnerName: textOf(deadline.data.label),
        token: tokenOf(deadline),
        lost: [{ ...named(answer), token: tokenOf(answer) }],
      },
      { type: 'process-finished', outcome: EXPIRED },
    ],
    open: [],
    states: { [deadline.id]: 'done' },
  };
}

/** A "Primeira etapa", depois as duas esperas da Decisão e, com a segunda resposta, o prazo que vence primeiro. */
export function raceWonByDeadline({
  document,
  answers,
}: SimulationRequest): SimulationBody {
  const applied = Array.isArray(answers) ? answers.length : 0;
  if (applied === 0) {
    return waitingFor({
      trail: [STARTED],
      steps: [{ node: firstStep(document), waiting: 'person' }],
      applied,
    });
  }
  const nodes = raceNodes(document);
  if (applied > 1) {
    return deadlineWon(nodes);
  }
  return waitingFor({
    trail: [STARTED],
    steps: [
      { node: nodes.answer, waiting: 'message' },
      { node: nodes.deadline, waiting: 'time' },
    ],
    applied,
  });
}
