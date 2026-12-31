'use client';

import { CButton } from '@coreui/react';
import { useState } from 'react';

import type { RunActivation, RunData } from '@/shared/api/run-contract';
import type { IncidentData } from '@/shared/api/run-incident-contract';
import type { TaskData } from '@/shared/api/task-contract';
import { decisionBlocked } from '@/shared/process/compensation';
import { messageWaitsOf } from '@/shared/process/message-wait';
import { ReassignDialog } from '@/shared/process/reassign-dialog';
import { SignalDialog } from '@/shared/process/signal-dialog';
import { TaskDecisionDialog } from '@/shared/process/task-decision-dialog';
import type { TaskViewer } from '@/shared/process/task-handling';
import { useReassignment } from '@/shared/process/use-reassignment';
import { useSignal } from '@/shared/process/use-signal';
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
import { StepHeading } from './step-heading';
import { stepTaskOffers } from './step-task-offers';
import { StepWaitNote } from './step-wait-note';
import { type StepTaskReading, stepTask } from './use-step-tasks';

export interface ProcessStepsProps {
  readonly run: RunData;
  /** As tarefas das etapas em curso, lidas pela seção (`useStepTasks`). */
  readonly readings: ReadonlyMap<string, StepTaskReading>;
  /** Os incidentes abertos da execução, que dão a causa das etapas paradas; vazio enquanto não foram lidos. */
  readonly incidents: readonly IncidentData[];
  readonly cardId: string;
  readonly workspaceId: string;
  readonly permissions: ProcessPermissions;
  readonly commands: Pick<BoardCommands, 'delegateTask'>;
  /** A decisão foi gravada; a seção lê de novo e avisa com `text`. */
  readonly onChanged: (text: string) => void;
  /** A recusa diz que a tarefa mudou; a seção lê de novo, sem aviso. */
  readonly onStale: () => void;
  /** O quadro criou o card filho que executa a etapa. */
  readonly onDelegated: (childId: string) => void;
}

/**
 * Cada item do "para cada" e cada instância da etapa que se repete têm tarefa própria na mesma etapa; sem tarefa (marco,
 * temporizador), a etapa e o item ou a instância a distinguem.
 */
function activationKey(activation: RunActivation): string {
  const { item, repetition, step, taskId } = activation;
  return taskId ?? `${step}#${item?.index ?? repetition?.number ?? ''}`;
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
      ? 'Esta etapa é de outra pessoa, ou de um papel, grupo, cargo ou unidade de que você não faz parte neste espaço.'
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
 * reatribuí-la; a que espera um marco diz o que o quadro tem de fazer, a que espera um temporizador diz quando ele vence e
 * a que espera um sinal diz o evento e o prazo, com o registro do sinal para quem tem `executions:manage`, e a que
 * parou num incidente diz a causa e leva à tela das intervenções. A que espera uma mensagem diz qual é e o prazo.
 */
export function ProcessSteps({
  run,
  readings,
  incidents,
  cardId,
  workspaceId,
  permissions,
  commands,
  onChanged,
  onStale,
  onDelegated,
}: Readonly<ProcessStepsProps>) {
  const deciding = useTaskToDecide(workspaceId);
  const { viewer, directory } = useTaskViewer();
  const reassignment = useReassignment({
    workspaceId,
    onDone: onChanged,
    onStale,
  });
  const signal = useSignal({
    workspaceId,
    runId: run.runId,
    onDone: onChanged,
  });
  const messageWaits = messageWaitsOf(run);
  const now = new Date();
  const [delegating, setDelegating] = useState<RunActivation | null>(null);
  const [busy, setBusy] = useState(false);
  const blocked = run.lifecycle !== 'active' || run.pending !== null;
  const acceptsSignal =
    permissions.manage &&
    (run.lifecycle === 'active' || run.lifecycle === 'paused');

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
            <StepHeading activation={activation} />
            {activation.waiting === 'person' ? (
              <PersonStep
                activation={activation}
                reading={
                  activation.taskId
                    ? stepTask({ readings, taskId: activation.taskId })
                    : null
                }
                looking={{ viewer, directory, now }}
                permissions={permissions}
                decideDisabled={
                  decisionBlocked(run, activation) || deciding.opening
                }
                delegateDisabled={blocked || busy}
                onDecide={deciding.open}
                onDelegate={setDelegating}
                onReassign={reassignment.open}
              />
            ) : (
              <StepWaitNote
                activation={activation}
                incidents={incidents}
                messageWaits={messageWaits.filter(
                  (wait) => wait.activationId === activation.activationId,
                )}
                onSignal={acceptsSignal ? signal.open : undefined}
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
        refused={reassignment.refused}
        onConfirm={reassignment.confirm}
        onCancel={reassignment.close}
      />
      <SignalDialog
        wait={signal.wait}
        busy={signal.busy}
        problem={signal.problem}
        onConfirm={signal.confirm}
        onCancel={signal.close}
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
