import type {
  DecisionRecord,
  JsonObject,
  TaskRecord,
} from '../execution/records';
import {
  candidateChangesOf,
  candidateKeyOf,
  type TaskInWorld,
} from '../execution/task-candidates';
import { priorityChangesOf } from './task-priorities';

const SYSTEM_ACTOR = 'system';

interface ActivityFact {
  readonly suffix: string;
  readonly type: string;
  readonly actor: string;
  readonly occurredAt: string;
  readonly body?: JsonObject;
}

/** O fato da decisão diz quais campos ficaram sem conferência; sem nenhum, não leva a chave. */
function decidedBodyOf({ uncheckedFields }: DecisionRecord): JsonObject {
  return uncheckedFields === undefined
    ? {}
    : { uncheckedFields: [...uncheckedFields] };
}

/** O fato de cada troca de candidatos leva a lista das chaves deles. */
function assignmentFactsOf(on: TaskInWorld): ActivityFact[] {
  return candidateChangesOf(on).map((change, index) => ({
    suffix: `assigned-${index + 1}`,
    type: 'task.assigned.v1',
    actor: change.changedBy,
    occurredAt: change.changedAt,
    body: {
      taskId: on.task.taskId,
      candidates: change.candidates.map(candidateKeyOf),
    },
  }));
}

function priorityFactsOf(on: TaskInWorld): ActivityFact[] {
  return priorityChangesOf(on).map((change, index) => ({
    suffix: `prioritized-${index + 1}`,
    type: 'task.prioritized.v1',
    actor: change.changedBy,
    occurredAt: change.changedAt,
    body: { taskId: on.task.taskId, priority: change.priority },
  }));
}

/** A tarefa que a condição de conclusão dispensou guarda o motivo da retirada. */
function withdrawalFactsOf({ withdrawal }: TaskRecord): ActivityFact[] {
  if (withdrawal === undefined) {
    return [];
  }
  return [
    {
      suffix: 'superseded',
      type: 'task.superseded.v1',
      actor: SYSTEM_ACTOR,
      occurredAt: withdrawal.withdrawnAt,
      body: { reason: withdrawal.reason },
    },
  ];
}

/** Os fatos da tarefa, do mais antigo ao mais novo. */
function factsOf({ world, task }: TaskInWorld): ActivityFact[] {
  const facts: ActivityFact[] = [
    {
      suffix: 'opened',
      type: 'task.opened.v1',
      actor: SYSTEM_ACTOR,
      occurredAt: task.openedAt,
    },
    ...assignmentFactsOf({ world, task }),
  ];
  if (task.claim !== null) {
    facts.push({
      suffix: 'claimed',
      type: 'task.claimed.v1',
      actor: task.claim.personId,
      occurredAt: task.claim.claimedAt,
    });
  }
  if (task.decision !== null) {
    facts.push({
      suffix: 'decided',
      type: 'task.decided.v1',
      actor: task.decision.decidedBy,
      occurredAt: task.decision.decidedAt,
      body: decidedBodyOf(task.decision),
    });
  }
  facts.push(...priorityFactsOf({ world, task }), ...withdrawalFactsOf(task));
  facts.sort(
    (left, right) => Date.parse(left.occurredAt) - Date.parse(right.occurredAt),
  );
  return facts;
}

/**
 * O histórico da tarefa no formato do `TaskActivityResponse` do `task`, do registro mais recente ao mais antigo: os
 * fatos que o estado da tarefa simulada guarda (a abertura, cada troca de candidatos, a tomada, a decisão, cada mudança
 * de prioridade e a dispensa pela condição de conclusão). O `task` grava cada fato na mesma transação da mudança; o
 * falso não repete essa regra, que tem teste no serviço.
 */
export function taskActivityOf(on: TaskInWorld): JsonObject[] {
  const { task } = on;
  const entries: JsonObject[] = [];
  for (const fact of factsOf(on)) {
    entries.unshift({
      eventId: `${task.taskId}-${fact.suffix}`,
      type: fact.type,
      occurredAt: fact.occurredAt,
      actor: fact.actor,
      correlationId: task.runId,
      body: fact.body ?? {},
    });
  }
  return entries;
}
