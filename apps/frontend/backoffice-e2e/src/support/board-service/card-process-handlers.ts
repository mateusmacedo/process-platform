import { notFound, ServiceRefusal } from '../service-refusal';
import { currentBindings } from './bindings';
import { retryCapacityWait } from './capacity-waits';
import { placeNewCard } from './card-placement';
import { startReservedRun, withReservedRun } from './card-runs';
import {
  type BoardAnswer,
  type BoardRequest,
  bodyOf,
  cardOfPath,
  expectRevision,
  type HandlerTable,
  refuseConflict,
} from './handler';
import type { CardRecord } from './records';
import { servesCard } from './run-guards';
import { cardView } from './views';

const OK = 200;
const ACCEPTED = 202;
const CREATED = 201;
const UNPROCESSABLE = 422;

/** O início à mão: o `board` reserva a execução no vínculo em uso escolhido, e o `run` a começa. */
function startCardRun(request: BoardRequest): BoardAnswer {
  const { world } = request;
  const card = cardOfPath(request);
  const board = world.boardOf(card);
  const bindingKey = bodyOf(request).requiredText('bindingKey');
  if (card.run !== null) {
    refuseConflict({
      code: 'card_has_active_run',
      message: `O cartão ${card.title} já tem uma execução em andamento.`,
    });
  }
  const binding = currentBindings(board).find(
    (candidate) => candidate.bindingKey === bindingKey,
  );
  if (binding === undefined || !servesCard({ binding, card })) {
    throw new ServiceRefusal({
      status: UNPROCESSABLE,
      code: 'binding_invalid',
      message: 'O vínculo não está em uso no quadro ou não vale para o cartão.',
    });
  }
  if (binding.trigger.kind === 'event') {
    throw new ServiceRefusal({
      status: UNPROCESSABLE,
      code: 'binding_invalid',
      message: `O vínculo ${bindingKey} só inicia por evento: escolha um vínculo por coluna.`,
    });
  }
  const saved = world.saveCard({
    ...withReservedRun({ card, binding }),
    revision: card.revision + 1,
  });
  const answer: BoardAnswer = {
    status: ACCEPTED,
    body: cardView({ world, card: saved, startPending: true }),
    revision: saved.revision,
  };
  startReservedRun({ world, card: saved, binding, trigger: 'manual' });
  return answer;
}

interface TaskOfRequest {
  readonly request: BoardRequest;
  readonly taskId: string;
}

function holderOf({ request, taskId }: TaskOfRequest): CardRecord | undefined {
  return request.world.cards.find(
    (card) => card.archived === null && card.delegatedTaskId === taskId,
  );
}

interface DelegationRequest {
  readonly request: BoardRequest;
  readonly owner: CardRecord;
}

/** Confere a tarefa como o `CardDelegating` do `board`: do card dono, aberta e da execução dele, sem outro filho. */
function requireDelegable({ request, owner }: DelegationRequest): string {
  const taskId = bodyOf(request).requiredText('taskId');
  const task = request.world.execution.task(taskId);
  if (task === undefined || task.cardId !== owner.id) {
    throw notFound('Tarefa não encontrada neste cartão');
  }
  if (task.state === 'blocked') {
    refuseConflict({
      code: 'run_paused',
      message: `A execução do cartão ${owner.title} está pausada: retome-a antes de delegar a etapa.`,
    });
  }
  if (task.state !== 'open' || owner.run?.runId !== task.runId) {
    refuseConflict({
      code: 'task_closed',
      message: `A etapa ${task.stepName} já foi decidida ou fechada: não há o que delegar.`,
    });
  }
  const holder = holderOf({ request, taskId });
  if (holder !== undefined) {
    refuseConflict({
      code: 'task_delegated',
      message: `O cartão ${holder.title} já executa esta etapa: arquive-o para delegar a etapa de novo.`,
    });
  }
  return taskId;
}

/** Delega a etapa: o card filho nasce no fim da coluna do dono, com o nome da etapa e o elo com a tarefa. */
function delegateTask(request: BoardRequest): BoardAnswer {
  const { world } = request;
  const owner = cardOfPath(request);
  const taskId = requireDelegable({ request, owner });
  const stepName = world.execution.task(taskId)?.stepName ?? 'Etapa';
  const board = world.boardOf(owner);
  const child = placeNewCard({
    world,
    board,
    columnId: owner.columnId,
    title: stepName,
    parent: owner,
  });
  const linked = world.saveCard({ ...child, delegatedTaskId: taskId });
  return {
    status: CREATED,
    body: cardView({ world, card: linked }),
    revision: linked.revision,
  };
}

/** A nova tentativa da espera por vaga vencida: a espera volta ao fim da fila da coluna, com prazo novo. */
function retryWait(request: BoardRequest): BoardAnswer {
  const { world } = request;
  const card = cardOfPath(request);
  expectRevision({ request, current: card.revision });
  const saved = retryCapacityWait({ world, card });
  return {
    status: OK,
    body: cardView({ world, card: saved }),
    revision: saved.revision,
  };
}

/**
 * Os handlers do processo no card: o início à mão, a delegação da etapa a um card filho e a nova tentativa da espera
 * por vaga vencida.
 */
export const CARD_PROCESS_HANDLERS: HandlerTable = {
  'post /cards/{cardId}/runs': startCardRun,
  'post /cards/{cardId}/delegations': delegateTask,
  'post /cards/{cardId}/capacity-retries': retryWait,
};
