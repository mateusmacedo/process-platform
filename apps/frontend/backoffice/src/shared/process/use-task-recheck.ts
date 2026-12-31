import { useOptionalSession } from '@/core/session/session-context';
import { sessionAllows } from '@/core/session/session-permissions';
import {
  ASSISTANCE_DISABLED_MESSAGE,
  assistanceErrorMessage,
} from '@/shared/api/assistance-errors';
import type {
  RecheckReason,
  RecheckStage,
} from '@/shared/api/client-event-types';
import { reportMeasure } from '@/shared/api/client-events';
import { usePanelApi } from '@/shared/api/panel-api-context';
import { createSessionApi } from '@/shared/api/session-api';
import type { TaskData } from '@/shared/api/task-contract';
import { taskErrorMessage } from '@/shared/api/task-errors';
import { useAssistanceEnabled } from '@/shared/hooks/use-assistance-enabled';

import { isOverdue } from './task-handling';

const COMPLETE = 'tasks:complete';
const UNVERIFIED_SESSION =
  'Não foi possível conferir a sua sessão. Tente de novo.';

/** `changed` é a tarefa ou a chave que mudou; `unverified`, a leitura que não respondeu. */
export type RecheckResult =
  | { readonly kind: 'clear' }
  | { readonly kind: 'changed'; readonly reason: string }
  | { readonly kind: 'unverified'; readonly reason: string };

export interface TaskRecheck {
  /** A ajuda está ligada no espaço e permitida a quem olha. */
  readonly assisted: boolean;
  readonly beforeInsert: (fieldId: string) => Promise<RecheckResult>;
  /** Por que a decisão não pode ser enviada; `undefined` quando pode. */
  readonly beforeConclude: () => Promise<string | undefined>;
}

export interface UseTaskRecheckParams {
  readonly task: TaskData;
  readonly workspaceId: string;
}

interface BarrierParams {
  readonly task: TaskData;
  readonly personId: string | undefined;
  /** Os campos que o formulário ainda precisa que a tarefa tenha. */
  readonly fieldIds: readonly string[];
}

function barrierOf({
  task,
  personId,
  fieldIds,
}: BarrierParams): string | undefined {
  if (task.state !== 'open') {
    return 'A tarefa não está mais aberta.';
  }
  if (!task.eligible) {
    return 'Você não responde mais por esta tarefa.';
  }
  if (task.claim !== null && task.claim.personId !== personId) {
    return 'Outra pessoa assumiu a tarefa.';
  }
  if (isOverdue({ task, now: new Date() })) {
    return 'O prazo da tarefa venceu.';
  }
  const present = new Set(task.fields.map((field) => field.id));
  return fieldIds.every((id) => present.has(id))
    ? undefined
    : 'Um campo deste formulário não está mais na tarefa.';
}

interface Barred {
  readonly cause: RecheckReason;
  readonly message: string;
}

/** Relê a sessão no BFF: vale a permissão do espaço da tarefa, e não a que a tela guardou. */
async function sessionBarrier(
  workspaceId: string,
): Promise<Barred | undefined> {
  const check = await createSessionApi().current();
  if (check.kind !== 'signed-in') {
    return { cause: 'session_unavailable', message: UNVERIFIED_SESSION };
  }
  const { platformAdmin, workspaces } = check.access;
  const workspace = workspaces.find((entry) => entry.id === workspaceId);
  return platformAdmin || workspace?.permissions.includes(COMPLETE)
    ? undefined
    : {
        cause: 'permission_lost',
        message: 'Você não pode mais concluir tarefas neste espaço.',
      };
}

interface BlockedRecheck {
  readonly stage: RecheckStage;
  readonly reason: RecheckReason;
}

/** Conta a releitura barrada: só a etapa e o motivo, sem nada da tarefa. */
function reportBlocked({ stage, reason }: BlockedRecheck): void {
  reportMeasure(window.location.pathname, (route) => ({
    kind: 'recheck_blocked',
    route,
    stage,
    reason,
  }));
}

function causeOf(result: Exclude<RecheckResult, { kind: 'clear' }>) {
  return result.kind === 'changed' ? 'task_changed' : 'read_failed';
}

/** As releituras da janela de decisão: antes de inserir a sugestão e, com a assistência ligada, antes de concluir. */
export function useTaskRecheck({
  task,
  workspaceId,
}: UseTaskRecheckParams): TaskRecheck {
  const { tasks, assistance } = usePanelApi();
  const session = useOptionalSession();
  const wanted =
    sessionAllows({ session, permission: 'tasks:read' }) &&
    sessionAllows({ session, permission: COMPLETE });
  const assisted = useAssistanceEnabled({ workspaceId, wanted });
  const personId = session?.user?.personId;

  async function taskBarrier(
    fieldIds: readonly string[],
  ): Promise<RecheckResult> {
    const reading = await tasks.viewTask({ workspaceId, taskId: task.taskId });
    if (!reading.ok) {
      return { kind: 'unverified', reason: taskErrorMessage(reading.error) };
    }
    const reason = barrierOf({ task: reading.value, personId, fieldIds });
    return reason === undefined
      ? { kind: 'clear' }
      : { kind: 'changed', reason };
  }

  async function beforeInsert(fieldId: string): Promise<RecheckResult> {
    const settings = await assistance.readSettings({ workspaceId });
    if (!settings.ok) {
      reportBlocked({ stage: 'insert', reason: 'read_failed' });
      const reason = assistanceErrorMessage(settings.error);
      return { kind: 'unverified', reason };
    }
    if (!settings.value.enabled) {
      reportBlocked({ stage: 'insert', reason: 'assistance_disabled' });
      return { kind: 'changed', reason: ASSISTANCE_DISABLED_MESSAGE };
    }
    const result = await taskBarrier([fieldId]);
    if (result.kind !== 'clear') {
      reportBlocked({ stage: 'insert', reason: causeOf(result) });
    }
    return result;
  }

  async function beforeConclude(): Promise<string | undefined> {
    if (!assisted) {
      return undefined;
    }
    const denied = await sessionBarrier(workspaceId);
    if (denied !== undefined) {
      reportBlocked({ stage: 'complete', reason: denied.cause });
      return `${denied.message} Nada foi enviado.`;
    }
    const result = await taskBarrier(task.fields.map((field) => field.id));
    if (result.kind === 'clear') {
      return undefined;
    }
    reportBlocked({ stage: 'complete', reason: causeOf(result) });
    return `${result.reason} Nada foi enviado.`;
  }

  return { assisted, beforeInsert, beforeConclude };
}
