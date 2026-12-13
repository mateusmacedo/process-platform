'use client';

import { CButton } from '@coreui/react';
import { useState } from 'react';

import type { RunActivation, RunData } from '@/shared/api/run-contract';
import type { TaskData } from '@/shared/api/task-contract';
import { collectionItemText } from '@/shared/process/collection-item';
import { ReassignDialog } from '@/shared/process/reassign-dialog';
import { TaskDecisionDialog } from '@/shared/process/task-decision-dialog';
import type { TaskViewer } from '@/shared/process/task-handling';
import { useReassignment } from '@/shared/process/use-reassignment';
import {
  decidedText,
  useTaskToDecide,
} from '@/shared/process/use-task-to-decide';
import { useTaskViewer } from '@/shared/process/use-task-viewer';
import type { WorkspaceDirectory } from '@/shared/process/workspace-directory';
import { ConfirmModal } from '@/shared/ui/confirm-modal';

import type { BoardCommands } from '../board-commands';
import type { ProcessPermissions } from '../card-process-scope';
import { TaskFacts } from '../task-facts';
import { stepTaskOffers } from './step-task-offers';
import { type StepTaskReading, stepTask } from './use-step-tasks';

export interface ProcessStepsProps {
  readonly run: RunData;
  /** As tarefas das etapas em curso, lidas pela seção (`useStepTasks`). */
  readonly readings: ReadonlyMap<string, StepTaskReading>;
  readonly cardId: string;
  readonly workspaceId: string;
  readonly permissions: ProcessPermissions;
  readonly commands: Pick<BoardCommands, 'delegateTask'>;
  /** A decisão foi gravada; a seção lê de novo e avisa com `text`. */
  readonly onChanged: (text: string) => void;
  /** O quadro criou o card filho que executa a etapa. */
  readonly onDelegated: (childId: string) => void;
}

/** Cada item do "para cada" tem tarefa própria na mesma etapa; o marco, sem tarefa, é um por etapa. */
function activationKey(activation: RunActivation): string {
  return activation.taskId ?? activation.step;
}

function milestoneText(activation: RunActivation): string {
  const milestone = activation.milestone ?? activation.stepName;
  return `Esperando o quadro levar o cartão ao marco "${milestone}".`;
}

interface StepTaskLineProps {
  readonly reading: StepTaskReading;
  readonly viewer: TaskViewer;
  readonly directory: WorkspaceDirectory | null;
  readonly now: Date;
}

/** Quem responde pela tarefa da etapa, com quem ela está e o prazo; ou por que a tela não os mostra. */
function StepTaskLine({
  reading,
  viewer,
  directory,
  now,
}: Readonly<StepTaskLineProps>) {
  if (reading.kind === 'ready') {
    return (
      <TaskFacts
        task={reading.task}
        viewer={viewer}
        directory={directory}
        now={now}
      />
    );
  }
  if (reading.kind === 'failed') {
    return <span className="d-block text-danger mb-1">{reading.message}</span>;
  }
  const text =
    reading.kind === 'hidden'
      ? 'Esta etapa é de outra pessoa ou de um papel que você não tem neste espaço.'
      : 'Lendo a tarefa da etapa…';
  return <span className="d-block text-body-secondary mb-1">{text}</span>;
}

interface PersonStepProps {
  readonly activation: RunActivation;
  /** A leitura da tarefa da etapa; `null` quando a etapa não tem tarefa. */
  readonly reading: StepTaskReading | null;
  readonly looking: Omit<StepTaskLineProps, 'reading'>;
  readonly permissions: ProcessPermissions;
  readonly decideDisabled: boolean;
  readonly delegateDisabled: boolean;
  readonly onDecide: (taskId: string) => void;
  readonly onDelegate: (activation: RunActivation) => void;
  readonly onReassign: (task: TaskData) => void;
}

/** A etapa que espera uma pessoa: o resumo da tarefa e as ações que cabem a quem olha. */
function PersonStep({
  activation,
  reading,
  looking,
  permissions,
  decideDisabled,
  delegateDisabled,
  onDecide,
  onDelegate,
  onReassign,
}: Readonly<PersonStepProps>) {
  const { taskId } = activation;
  if (taskId === null || reading === null) {
    return null;
  }
  const offers = stepTaskOffers({
    reading,
    viewer: looking.viewer,
    permissions,
    now: looking.now,
  });
  const { reassign } = offers;
  return (
    <>
      <StepTaskLine reading={reading} {...looking} />
      <div className="d-flex flex-wrap gap-2">
        {offers.decision === 'none' ? null : (
          <CButton
            size="sm"
            color="primary"
            disabled={decideDisabled || offers.decision === 'after-resume'}
            onClick={() => onDecide(taskId)}
          >
            Decidir a etapa
          </CButton>
        )}
        {offers.delegate ? (
          <CButton
            size="sm"
            color="secondary"
            variant="outline"
            disabled={delegateDisabled}
            onClick={() => onDelegate(activation)}
          >
            Delegar a um cartão filho
          </CButton>
        ) : null}
        {reassign === null ? null : (
          <CButton
            size="sm"
            color="secondary"
            variant="outline"
            onClick={() => onReassign(reassign)}
          >
            Reatribuir a etapa
          </CButton>
        )}
      </div>
    </>
  );
}

/**
 * As etapas em curso da execução: a que espera uma pessoa mostra quem responde pela tarefa, com quem ela está e o
 * prazo, e oferece decidir (concluir, escolher o caminho ou acionar uma exceção) quando o `task` aceitaria a decisão de
 * quem olha, entregar a etapa a um card filho a quem responde por ela ou tem `tasks:assign` e, com `tasks:assign`,
 * reatribuí-la; a que espera um marco diz o que o quadro tem de fazer.
 */
export function ProcessSteps({
  run,
  readings,
  cardId,
  workspaceId,
  permissions,
  commands,
  onChanged,
  onDelegated,
}: Readonly<ProcessStepsProps>) {
  const deciding = useTaskToDecide(workspaceId);
  const { viewer, directory } = useTaskViewer();
  const reassignment = useReassignment({ workspaceId, onDone: onChanged });
  const now = new Date();
  const [delegating, setDelegating] = useState<RunActivation | null>(null);
  const [busy, setBusy] = useState(false);
  const blocked = run.lifecycle !== 'active';

  async function delegate(activation: RunActivation) {
    if (activation.taskId === null) {
      return;
    }
    setBusy(true);
    const childId = await commands.delegateTask({
      cardId,
      taskId: activation.taskId,
    });
    setBusy(false);
    setDelegating(null);
    if (childId !== undefined) {
      onDelegated(childId);
    }
  }

  return (
    <div className="d-grid gap-2">
      <ul className="list-unstyled mb-0 d-grid gap-2">
        {run.activations.map((activation) => (
          <li
            key={activationKey(activation)}
            className="border rounded p-2 small"
          >
            <p className="fw-semibold mb-1">{activation.stepName}</p>
            {activation.item === undefined ? null : (
              <p className="text-body-secondary mb-1">
                {collectionItemText(activation.item)}
              </p>
            )}
            {activation.waiting === 'milestone' ? (
              <p className="text-body-secondary mb-0">
                {milestoneText(activation)}
              </p>
            ) : (
              <PersonStep
                activation={activation}
                reading={
                  activation.taskId
                    ? stepTask({ readings, taskId: activation.taskId })
                    : null
                }
                looking={{ viewer, directory, now }}
                permissions={permissions}
                decideDisabled={blocked || deciding.opening}
                delegateDisabled={blocked || busy}
                onDecide={deciding.open}
                onDelegate={setDelegating}
                onReassign={reassignment.open}
              />
            )}
          </li>
        ))}
      </ul>
      {deciding.problem ? (
        <p role="alert" className="small text-danger mb-0">
          {deciding.problem}
        </p>
      ) : null}
      <ReassignDialog
        task={reassignment.task}
        busy={reassignment.busy}
        problem={reassignment.problem}
        onConfirm={reassignment.confirm}
        onCancel={reassignment.close}
      />
      <TaskDecisionDialog
        task={deciding.task}
        workspaceId={workspaceId}
        onClose={deciding.close}
        onDecided={(receipt) => {
          deciding.close();
          onChanged(decidedText(receipt));
        }}
      />
      <ConfirmModal
        visible={delegating !== null}
        title={`Delegar a etapa ${delegating?.stepName ?? ''}`.trim()}
        confirmLabel="Criar cartão filho"
        busy={busy}
        onConfirm={() => (delegating ? delegate(delegating) : undefined)}
        onCancel={() => setDelegating(null)}
      >
        <p className="mb-0">
          O quadro cria um cartão filho no fim desta coluna para executar a
          etapa. Quando o filho chegar à coluna de conclusão, a etapa é
          concluída por ele.
        </p>
      </ConfirmModal>
    </div>
  );
}
