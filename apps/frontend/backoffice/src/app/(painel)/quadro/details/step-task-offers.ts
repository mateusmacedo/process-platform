import type { TaskData } from '@/shared/api/task-contract';
import { type TaskViewer, taskActionsOf } from '@/shared/process/task-handling';

import type { ProcessPermissions } from '../card-process-scope';
import type { StepTaskReading } from './use-step-tasks';

/** A decisão que a etapa oferece a quem olha: agora, depois da retomada da execução pausada, ou nenhuma. */
export type DecisionOffer = 'now' | 'after-resume' | 'none';

/** O que a etapa que espera uma pessoa oferece a quem olha. */
export interface StepTaskOffers {
  readonly decision: DecisionOffer;
  readonly delegate: boolean;
  /** A tarefa a reatribuir; `null` quando a reatribuição não cabe a quem olha. */
  readonly reassign: TaskData | null;
}

export interface StepTaskOffersParams {
  readonly reading: StepTaskReading;
  readonly viewer: TaskViewer;
  readonly permissions: ProcessPermissions;
  readonly now: Date;
}

interface DelegationParams {
  readonly reading: StepTaskReading;
  readonly viewer: TaskViewer;
}

interface ReadTaskParams extends DelegationParams {
  readonly now: Date;
}

/** A tarefa lida aceita a decisão de quem olha: pendente, no prazo, livre ou com a pessoa, e de quem responde. */
function decisionOffer({
  reading,
  viewer,
  now,
}: ReadTaskParams): DecisionOffer {
  if (reading.kind !== 'ready') {
    return 'none';
  }
  const actions = taskActionsOf({ task: reading.task, viewer, now });
  if (actions.decide) {
    return 'now';
  }
  return actions.decideAfterResume ? 'after-resume' : 'none';
}

/**
 * A regra do `board` para delegar: ele lê a tarefa com o token de quem pede, e quem não a vê recebe `404`.
 *
 * WHY: o `task` só mostra a tarefa a quem responde por ela ou tem `tasks:assign`; sem `tasks:assign`, a tarefa lida já
 * diz que quem olha responde por ela, e a que não foi lida (carregando, com falha ou escondida) fica sem a oferta.
 */
function delegationOffered({ reading, viewer }: DelegationParams): boolean {
  if (viewer.assigns) {
    return true;
  }
  return reading.kind === 'ready';
}

function reassignableTask({
  reading,
  viewer,
  now,
}: ReadTaskParams): TaskData | null {
  if (reading.kind !== 'ready') {
    return null;
  }
  const actions = taskActionsOf({ task: reading.task, viewer, now });
  return actions.reassign ? reading.task : null;
}

/** As ações da etapa que o serviço aceitaria de quem olha: decidir, delegar a um card filho e reatribuir. */
export function stepTaskOffers(params: StepTaskOffersParams): StepTaskOffers {
  const { permissions } = params;
  return {
    decision: permissions.decide ? decisionOffer(params) : 'none',
    delegate: permissions.delegate && delegationOffered(params),
    reassign: reassignableTask(params),
  };
}
