import type {
  DecisionRecord,
  JsonObject,
  TaskRecord,
} from '../execution/records';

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

function factsOf(task: TaskRecord): ActivityFact[] {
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
  return facts;
}

/**
 * O histórico da tarefa no formato do `TaskActivityResponse` do `task`, do registro mais recente ao mais antigo: os
 * fatos que o estado da tarefa simulada guarda (a abertura, a tomada e a decisão). O `task` grava cada fato na mesma
 * transação da mudança; o falso não repete essa regra, que tem teste no serviço.
 */
export function taskActivityOf(task: TaskRecord): JsonObject[] {
  const entries: JsonObject[] = [];
  for (const fact of factsOf(task)) {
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
