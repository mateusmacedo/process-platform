import type { DecisionRecord, JsonObject } from '../execution/records';
import { priorityChangesOf, type TaskInWorld } from './task-priorities';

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

function priorityFactsOf(on: TaskInWorld): ActivityFact[] {
  return priorityChangesOf(on).map((change, index) => ({
    suffix: `prioritized-${index + 1}`,
    type: 'task.prioritized.v1',
    actor: change.changedBy,
    occurredAt: change.changedAt,
    body: { taskId: on.task.taskId, priority: change.priority },
  }));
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
  facts.push(...priorityFactsOf({ world, task }));
  facts.sort(
    (left, right) => Date.parse(left.occurredAt) - Date.parse(right.occurredAt),
  );
  return facts;
}

/**
 * O histórico da tarefa no formato do `TaskActivityResponse` do `task`, do registro mais recente ao mais antigo: os
 * fatos que o estado da tarefa simulada guarda (a abertura, a tomada, a decisão e cada mudança de prioridade). O
 * `task` grava cada fato na mesma transação da mudança; o falso não repete essa regra, que tem teste no serviço.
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
