import { currentBindings } from '../board-service/bindings';
import type { BindingRecord, EventStartRecord } from '../board-service/records';
import type { JsonObject } from '../execution/records';
import { graphOf, recordsOf } from '../execution/step-graph';
import type { ExecutionWorld } from '../execution/world';
import type { StoredVersion } from '../process-service/records';
import type {
  ServiceAnswer,
  ServiceHandlers,
  ServiceRequest,
} from '../service-types';

const OK = 200;

type StartsRequest = ServiceRequest<ExecutionWorld>;

interface BindingIn {
  readonly world: ExecutionWorld;
  readonly binding: BindingRecord;
}

interface StartIn extends BindingIn {
  readonly start: EventStartRecord;
  readonly published: StoredVersion | undefined;
}

/** A definição do evento no desenho publicado; vazia quando a versão não existe. */
function definitionOf({ published, start }: StartIn): JsonObject {
  const node = graphOf(published?.document.graph).nodes.find(
    ({ id }) => id === start.nodeId,
  );
  return recordsOf(node?.data.eventDefinitions).at(0) ?? {};
}

function startView(params: StartIn): JsonObject {
  const { world, binding, start } = params;
  const definition = definitionOf(params);
  const state = world.startStates.of({
    bindingKey: binding.bindingKey,
    startName: start.name,
  });
  return {
    nodeId: start.nodeId,
    name: start.name,
    kind: start.kind,
    eventName: start.eventName ?? null,
    timeDate: definition.timeDate ?? null,
    timeCycle: definition.timeCycle ?? null,
    timeZone: definition.timeZone ?? null,
    nextAt: state.nextAt ?? null,
    problem: state.problem ?? null,
    lastOccurrence: state.lastOccurrence ?? null,
  };
}

function bindingView({ world, binding }: BindingIn): JsonObject {
  const process = world.processes.find(binding.processId);
  const published = process?.versions.find(
    ({ number }) => number === binding.processVersion,
  );
  return {
    bindingKey: binding.bindingKey,
    bindingVersion: binding.version,
    processId: binding.processId,
    processVersion: binding.processVersion,
    processName: process?.name ?? '',
    activatedAt: binding.activatedAt,
    starts: (binding.trigger.starts ?? []).map((start) =>
      startView({ world, binding, start, published }),
    ),
  };
}

/** Os Inícios inscritos pelos vínculos por evento em uso no quadro, com o que o teste informou de cada um. */
function listStartSubscriptions({
  world,
  params,
}: StartsRequest): ServiceAnswer {
  const board = world.board.board({
    workspaceId: params.workspaceId,
    boardId: params.boardId,
  });
  const items = currentBindings(board)
    .filter(({ trigger }) => trigger.kind === 'event')
    .map((binding) => bindingView({ world, binding }));
  return { status: OK, body: { items } };
}

export const START_SUBSCRIPTION_HANDLERS: ServiceHandlers<ExecutionWorld> = {
  'get /boards/{boardId}/start-subscriptions': listStartSubscriptions,
};
