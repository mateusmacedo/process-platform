import { isAdHoc } from '../execution/ad-hoc-activations';
import {
  activationBoundaries,
  blockBoundaries,
} from '../execution/boundary-listening';
import { collectionProgress } from '../execution/collections';
import { correlationKeysOf } from '../execution/context-correlation';
import { intervene } from '../execution/interventions';
import { receiveMessage } from '../execution/message-delivery';
import {
  type MessageSubscription,
  messageSubscriptionsOf,
} from '../execution/message-listening';
import type {
  ActivationRecord,
  InterventionKind,
  JsonObject,
  RunLifecycle,
  RunRecord,
  TimelineRecord,
} from '../execution/records';
import {
  repetitionProgress,
  repetitionView,
} from '../execution/repetition-views';
import { signalSubscriptionsOf } from '../execution/signal-listening';
import { documentOf, type RunAt } from '../execution/task-opening';
import { receiveSignal } from '../execution/waits';
import type { ExecutionWorld } from '../execution/world';
import type {
  ServiceAnswer,
  ServiceHandler,
  ServiceHandlers,
  ServiceRequest,
} from '../service-types';
import { AD_HOC_HANDLERS } from './ad-hoc-handlers';
import { INCIDENT_HANDLERS } from './incident-handlers';
import { MIGRATION_HANDLERS } from './migration-service';
import { START_SUBSCRIPTION_HANDLERS } from './start-subscription-handlers';

const OK = 200;
const ACCEPTED = 202;
const LIFECYCLES: readonly RunLifecycle[] = [
  'active',
  'paused',
  'cancelling',
  'closed',
];

type RunRequest = ServiceRequest<ExecutionWorld>;

/** Os dados do processo no formato do `RunStepData` do `run`, pelo endereço da etapa. */
function dataView(run: RunRecord): JsonObject {
  const data: Record<string, JsonObject> = {};
  for (const [step, stepData] of Object.entries(run.data)) {
    data[step] = {
      values: { ...stepData.values },
      exit: stepData.exit,
      note: stepData.note,
      inputs: { ...stepData.inputs },
      ...(stepData.uncheckedFields === undefined
        ? {}
        : { uncheckedFields: [...stepData.uncheckedFields] }),
    };
  }
  return data;
}

/**
 * O `stepStates` só com o andamento dos Laços que o roteiro deu, dos "para cada" e das etapas que se repetem: o `run`
 * simulado não interpreta o desenho nem guarda o estado de cada etapa, e sem andamento o campo fica de fora, como na
 * execução gravada antes dele (o painel marca pela linha do tempo).
 */
function stepStatesView(run: RunRecord): JsonObject {
  const progress = {
    ...run.progress,
    ...collectionProgress(run),
    ...repetitionProgress(run),
  };
  if (Object.keys(progress).length === 0) {
    return {};
  }
  return { stepStates: { states: {}, takenExits: [], progress } };
}

interface ActivationAt extends RunAt {
  readonly activation: ActivationRecord;
}

/**
 * A etapa em curso no formato do `RunActivation` do `run`: `dueAt`, `eventName` e `activityTitle` só nas esperas que os
 * têm; a tentativa da atividade é do motor e fica de fora.
 */
function activationView(at: ActivationAt): JsonObject {
  const { activation } = at;
  return {
    activationId: activation.activationId,
    taskId: activation.taskId,
    step: activation.step,
    stepName: activation.stepName,
    waiting: activation.waiting,
    milestone: activation.milestone,
    item: activation.item ?? null,
    dueAt: activation.dueAt ?? null,
    eventName: activation.eventName ?? null,
    incidentId: activation.incidentId ?? null,
    childRunId: activation.childRunId ?? null,
    compensationOf: activation.compensationOf ?? null,
    activityTitle: activation.activityTitle ?? null,
    adHoc: isAdHoc(activation),
    boundaries: activationBoundaries(at),
    ...repetitionView(activation),
  };
}

/** Uma espera no formato do `RunMessageSubscription` do `run`. */
function messageSubscriptionView({
  exception,
  ...subscription
}: MessageSubscription): JsonObject {
  return {
    ...subscription,
    exception: exception === null ? null : { ...exception },
  };
}

/** O Início por onde a execução começou, no formato do `RunStart`; nulo no único sem gatilho, que ninguém escolheu. */
function startView({ start }: RunRecord): JsonObject | null {
  if (start === undefined) {
    return null;
  }
  const { nodeId, name, kind, eventName = null } = start;
  return { step: nodeId, stepName: name, kind, eventName };
}

/** A execução no formato do `RunResponse` do `run`. */
export function runView({ world, run }: RunAt): JsonObject {
  const document = documentOf({ world, run });
  return {
    runId: run.runId,
    cardId: run.cardId,
    boardId: run.boardId,
    processId: run.processId,
    processVersion: run.processVersion,
    processName: run.processName,
    bindingKey: run.bindingKey,
    bindingVersion: run.bindingVersion,
    milestones: [...run.milestones],
    trigger: run.trigger,
    start: startView(run),
    startedBy: run.startedBy,
    startedAt: run.startedAt,
    lifecycle: run.lifecycle,
    parentRunId: run.parentRunId ?? null,
    parentActivationId: run.parentActivationId ?? null,
    migratedFrom: run.migratedFrom ?? null,
    migratedTo: run.closing?.migratedTo ?? null,
    activations: run.activations.map((activation) =>
      activationView({ world, run, activation }),
    ),
    blockBoundaries: blockBoundaries({ world, run }),
    signalSubscriptions: signalSubscriptionsOf(run),
    messageSubscriptions: messageSubscriptionsOf(run).map(
      messageSubscriptionView,
    ),
    correlationKeys: correlationKeysOf({ document, run }).map((known) => ({
      key: known.key,
      values: { ...known.values },
      missing: [...known.missing],
    })),
    data: dataView(run),
    ...stepStatesView(run),
    pending: run.pending === null ? null : { ...run.pending },
    closing:
      run.closing === null
        ? null
        : {
            cause: run.closing.cause,
            outcome:
              run.closing.outcome === null ? null : { ...run.closing.outcome },
            reason: run.closing.reason,
            closedAt: run.closing.closedAt,
            termination:
              run.closing.termination === undefined
                ? null
                : { ...run.closing.termination },
          },
  };
}

function timelineEntryView(entry: TimelineRecord): JsonObject {
  return { ...entry, body: { ...entry.body } };
}

interface RunsOf {
  readonly world: ExecutionWorld;
  readonly runs: readonly RunRecord[];
}

/** Uma página só: o e2e não tem execuções nem fatos que passem do tamanho da página do serviço. */
function runsPage({ world, runs }: RunsOf): ServiceAnswer {
  const items = runs.map((run) => runView({ world, run }));
  return { status: OK, body: { items, nextCursor: null } };
}

function lifecycleOf(query: URLSearchParams): RunLifecycle | undefined {
  const state = query.get('state');
  return LIFECYCLES.find((lifecycle) => lifecycle === state);
}

function listRuns({ world, query }: RunRequest): ServiceAnswer {
  const runs = world.listRuns({ lifecycle: lifecycleOf(query) });
  return runsPage({ world, runs });
}

/** As filhas da execução, das iniciadas há mais tempo para as mais novas, numa página só; a mãe que não existe é `404`. */
function listChildren({ world, params }: RunRequest): ServiceAnswer {
  const mother = world.run(params.runId);
  return runsPage({ world, runs: world.childrenOf(mother.runId) });
}

function listCardRuns({ world, params }: RunRequest): ServiceAnswer {
  return runsPage({ world, runs: world.runsOfCard(params.cardId) });
}

function viewRun({ world, params }: RunRequest): ServiceAnswer {
  const run = world.run(params.runId);
  return { status: OK, body: runView({ world, run }) };
}

function listTimeline({ world, params }: RunRequest): ServiceAnswer {
  const run = world.run(params.runId);
  const items = world.timeline(run.runId).map(timelineEntryView);
  return { status: OK, body: { items, nextCursor: null } };
}

function reasonOf(body: unknown): string | null {
  const reason = ((body ?? {}) as JsonObject).reason;
  return typeof reason === 'string' && reason.trim() !== '' ? reason : null;
}

/** Pausar, retomar ou cancelar: `202` com a execução e o pedido pendente, que o motor atende logo depois. */
function intervention(kind: InterventionKind): ServiceHandler<ExecutionWorld> {
  return ({ world, params, body }) => {
    const requested = intervene({
      world,
      runId: params.runId,
      kind,
      reason: reasonOf(body),
    });
    return { status: ACCEPTED, body: runView({ world, run: requested }) };
  };
}

function textOf(value: unknown): string {
  return typeof value === 'string' ? value : '';
}

/** O sinal registrado: `202` com o recibo; a recusa (`run_closed`, `activation_not_waiting`) sai do motor simulado. */
function signal({ world, params, body }: RunRequest): ServiceAnswer {
  const asked = (body ?? {}) as JsonObject;
  const receipt = receiveSignal({
    world,
    runId: params.runId,
    activationId: textOf(asked.activationId),
    eventName: textOf(asked.eventName),
  });
  return { status: ACCEPTED, body: receipt };
}

/** A mensagem registrada: `202` com o recibo; as recusas saem do motor simulado, como as do sinal. */
function message({ world, params, body }: RunRequest): ServiceAnswer {
  const asked = (body ?? {}) as JsonObject;
  const receipt = receiveMessage({
    world,
    runId: params.runId,
    activationId: textOf(asked.activationId),
    messageName: textOf(asked.messageName),
    values: (asked.values ?? {}) as JsonObject,
  });
  return { status: ACCEPTED, body: receipt };
}

/** Os handlers do `run`, pelo método e pelo caminho do contrato depois de `/v1/workspaces/{workspaceId}`. */
export const RUN_HANDLERS: ServiceHandlers<ExecutionWorld> = {
  'get /runs': listRuns,
  'get /cards/{cardId}/runs': listCardRuns,
  'get /runs/{runId}': viewRun,
  'get /runs/{runId}/children': listChildren,
  'get /runs/{runId}/timeline': listTimeline,
  'post /runs/{runId}/cancellations': intervention('cancel'),
  'post /runs/{runId}/pauses': intervention('pause'),
  'post /runs/{runId}/resumptions': intervention('resume'),
  'post /runs/{runId}/signals': signal,
  'post /runs/{runId}/messages': message,
  ...AD_HOC_HANDLERS,
  ...INCIDENT_HANDLERS,
  ...MIGRATION_HANDLERS,
  ...START_SUBSCRIPTION_HANDLERS,
};
