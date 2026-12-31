import { useState } from 'react';

import type { ApiResult } from '@/shared/api/api-result';
import { usePanelApi } from '@/shared/api/panel-api-context';
import type { TaskApi } from '@/shared/api/task-api';
import type { TaskCandidate } from '@/shared/api/task-candidates-contract';
import type { TaskData } from '@/shared/api/task-contract';
import { refusedPeopleOf, taskErrorMessage } from '@/shared/api/task-errors';

/** O pedido sobre a tarefa: assumir, devolver ou reatribuir a outros candidatos. */
export type TaskCommandRequest =
  | { readonly kind: 'claim'; readonly task: TaskData }
  | { readonly kind: 'release'; readonly task: TaskData }
  | {
      readonly kind: 'assign';
      readonly task: TaskData;
      readonly candidates: readonly TaskCandidate[];
    };

/** O que a tela mostra depois do pedido: o aviso de que deu certo ou o motivo da recusa, já com o assunto da tarefa. */
export interface TaskCommandOutcome {
  readonly ok: boolean;
  readonly message: string;
  /** O id de cada pessoa indicada que não participa do espaço; vazio fora da reatribuição recusada por isso. */
  readonly refusedPeople: readonly string[];
  /** A recusa é de revisão velha: a tarefa mudou e precisa ser lida de novo. */
  readonly stale?: boolean;
}

export interface TaskCommands {
  /** A tarefa com um pedido a caminho; `null` sem nenhum. */
  readonly busyTaskId: string | null;
  readonly run: (request: TaskCommandRequest) => Promise<TaskCommandOutcome>;
}

const PRECONDITION_FAILED = 412;

const DONE_TEXT: Readonly<Record<TaskCommandRequest['kind'], string>> = {
  claim: 'tarefa assumida. Ela fica com você até decidir ou devolver.',
  release: 'tarefa devolvida. Ela volta para quem responde por ela.',
  assign: 'tarefa reatribuída.',
};

interface SendParams {
  readonly api: TaskApi;
  readonly workspaceId: string;
  readonly request: TaskCommandRequest;
}

/** WHY: cada clique é uma intenção nova; a chave só se repete quando o mesmo pedido é reenviado. */
function send({
  api,
  workspaceId,
  request,
}: SendParams): Promise<ApiResult<TaskData>> {
  const command = {
    workspaceId,
    taskId: request.task.taskId,
    idempotencyKey: crypto.randomUUID(),
  };
  if (request.kind === 'claim') {
    return api.claimTask(command);
  }
  const revised = { ...command, revision: request.task.revision };
  if (request.kind === 'release') {
    return api.releaseTask(revised);
  }
  return api.assignTask({ ...revised, candidates: request.candidates });
}

/** Assumir, devolver e reatribuir as tarefas do workspace pelo `task`, um pedido por vez. */
export function useTaskCommands(workspaceId: string): TaskCommands {
  const { tasks: api } = usePanelApi();
  const [busyTaskId, setBusyTaskId] = useState<string | null>(null);

  async function run(request: TaskCommandRequest): Promise<TaskCommandOutcome> {
    setBusyTaskId(request.task.taskId);
    const result = await send({ api, workspaceId, request });
    setBusyTaskId(null);
    const { subject } = request.task;
    if (result.ok) {
      const message = `${subject}: ${DONE_TEXT[request.kind]}`;
      return { ok: true, message, refusedPeople: [] };
    }
    return {
      ok: false,
      message: `${subject}: ${taskErrorMessage(result.error)}`,
      refusedPeople: refusedPeopleOf(result.error),
      stale: result.error.status === PRECONDITION_FAILED,
    };
  }

  return { busyTaskId, run };
}
