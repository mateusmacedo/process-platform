/** A corrida de uma Decisão por evento: o primeiro evento que ocorre tira da espera os outros que ela esperava. */
import type { ActivationRecord, JsonObject, RunRecord } from './records';
import { nodeAt, STEP_REF_SEPARATOR, textOf } from './step-graph';
import { documentOf, type RunAt } from './task-opening';
import { WITHDRAWN_FACTS } from './wait-withdrawal';

const SYSTEM_ACTOR = 'system';
const EVENT_RACE_LOST = 'event_race_lost';

interface Race {
  /** O endereço da Decisão por evento no desenho. */
  readonly step: string;
  readonly stepName: string;
  /** Os endereços das etapas que ela pôs à espera. */
  readonly waits: ReadonlySet<string>;
}

interface StepAt {
  readonly document: JsonObject;
  readonly step: string;
}

/** A Decisão por evento que pôs a etapa à espera; `undefined` quando quem a abriu foi outro bloco. */
function raceOf({ document, step }: StepAt): Race | undefined {
  const { graph, node } = nodeAt({ document, step });
  const sources = graph.edges
    .filter(({ target }) => target === node.id)
    .map(({ source }) => source);
  const gateway = graph.nodes.find(
    ({ id, type }) => type === 'event-gateway' && sources.includes(id),
  );
  if (gateway === undefined) {
    return undefined;
  }
  const prefix = step.split(STEP_REF_SEPARATOR).slice(0, -1);
  const addressOf = (id: string) => [...prefix, id].join(STEP_REF_SEPARATOR);
  const targets = graph.edges
    .filter(({ source }) => source === gateway.id)
    .map(({ target }) => addressOf(target));
  return {
    step: addressOf(gateway.id),
    stepName: textOf(gateway.data.label),
    waits: new Set(targets),
  };
}

interface LostWait extends RunAt {
  readonly activation: ActivationRecord;
}

function withdrawLost({ world, run, activation }: LostWait): void {
  const type = WITHDRAWN_FACTS[activation.waiting];
  if (type === undefined) {
    throw new Error(
      `A Decisão por evento do e2e não espera "${activation.waiting}", que a etapa ${activation.step} espera.`,
    );
  }
  world.record({
    run,
    type,
    body: {
      runId: run.runId,
      activationId: activation.activationId,
      reason: EVENT_RACE_LOST,
    },
    actor: SYSTEM_ACTOR,
  });
}

/** A etapa como o fato da corrida a traz: o endereço no desenho e o nome. */
function branchOf({ step, stepName }: ActivationRecord): JsonObject {
  return { step, stepName };
}

export interface RaceSettling extends RunAt {
  /** A espera cujo evento ocorreu. */
  readonly winner: ActivationRecord;
}

/**
 * O evento da espera ocorreu: se ela é de uma Decisão por evento, as outras dela saem com o motivo `event_race_lost`, e
 * a corrida fica na linha do tempo (`run.event-race-decided.v1`). Devolve a execução sem as perdidas; a que não disputa
 * nada volta como veio.
 */
export function settleRace({ world, run, winner }: RaceSettling): RunRecord {
  const { step } = winner;
  const race = raceOf({ document: documentOf({ world, run }), step });
  if (race === undefined) {
    return run;
  }
  const lost = run.activations.filter(
    (candidate) => candidate.step !== step && race.waits.has(candidate.step),
  );
  world.record({
    run,
    type: 'run.event-race-decided.v1',
    body: {
      runId: run.runId,
      step: race.step,
      stepName: race.stepName,
      winner: branchOf(winner),
      lost: lost.map(branchOf),
    },
    actor: SYSTEM_ACTOR,
  });
  for (const activation of lost) {
    withdrawLost({ world, run, activation });
  }
  const left = new Set(lost.map(({ activationId }) => activationId));
  return world.saveRun({
    ...run,
    activations: run.activations.filter(
      ({ activationId }) => !left.has(activationId),
    ),
  });
}
