import { activityOfBlock } from './activity-types';
import type { ActivationRecord } from './records';
import { stepNameOf } from './step-forms';
import { documentOf, type StepOpening } from './task-opening';
import type { ExecutionWorld } from './world';

const FIRST_ATTEMPT = 1;

export interface ActivityOpening extends StepOpening {
  /** A tentativa da etapa; sem ela, a primeira. O `retry` do incidente abre a seguinte. */
  readonly attempt?: number;
}

interface ConnectionLookup {
  readonly world: ExecutionWorld;
  readonly connectionId: string;
}

/** O nome da conexão do bloco, que o `run` lê no `process` antes de mandar a atividade ao worker. */
function connectionNameOf({ world, connectionId }: ConnectionLookup): string {
  const connection = world.processes.connections.find(connectionId);
  if (connection === undefined) {
    throw new Error(
      `A conexão ${connectionId} não existe no process simulado: semeie-a com processes.connections.seed antes de começar a execução.`,
    );
  }
  return connection.name;
}

/**
 * A etapa que a semântica 3 manda ao worker: a ativação nasce sem tarefa, esperando a atividade (`activity`) com o
 * título do catálogo, e a linha do tempo ganha `run.activity-started.v1` com a conexão e a chave do efeito
 * (`<workspace>/<execução>/<ativação>/<tentativa>`).
 */
export function openActivity({
  world,
  run,
  scripted,
  attempt = FIRST_ATTEMPT,
}: ActivityOpening): ActivationRecord {
  const document = documentOf({ world, run });
  const { type, connectionId } = activityOfBlock({
    document,
    step: scripted.step,
  });
  const activationId = `activation-${world.nextNumber()}`;
  const stepName = stepNameOf({ document, step: scripted.step });
  world.record({
    run,
    type: 'run.activity-started.v1',
    body: {
      runId: run.runId,
      activationId,
      step: scripted.step,
      stepName,
      activityType: type.ref,
      activityTitle: type.title,
      connectionName: connectionNameOf({ world, connectionId }),
      effectKey: `${world.workspaceId}/${run.runId}/${activationId}/${attempt}`,
    },
  });
  return {
    activationId,
    taskId: null,
    step: scripted.step,
    stepName,
    waiting: 'activity',
    milestone: null,
    activityTitle: type.title,
    attempt,
  };
}
