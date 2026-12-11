'use client';

import { CButton } from '@coreui/react';
import { useState } from 'react';

import type { RunActivation, RunData } from '@/shared/api/run-contract';
import { TaskDecisionDialog } from '@/shared/process/task-decision-dialog';
import {
  decidedText,
  useTaskToDecide,
} from '@/shared/process/use-task-to-decide';
import { ConfirmModal } from '@/shared/ui/confirm-modal';

import type { BoardCommands } from '../board-commands';
import type { ProcessPermissions } from '../card-process-scope';

export interface ProcessStepsProps {
  readonly run: RunData;
  readonly cardId: string;
  readonly workspaceId: string;
  readonly permissions: ProcessPermissions;
  readonly commands: Pick<BoardCommands, 'delegateTask'>;
  /** A decisão foi gravada; a seção lê de novo e avisa com `text`. */
  readonly onChanged: (text: string) => void;
  /** O quadro criou o card filho que executa a etapa. */
  readonly onDelegated: (childId: string) => void;
}

function milestoneText(activation: RunActivation): string {
  const milestone = activation.milestone ?? activation.stepName;
  return `Esperando o quadro levar o cartão ao marco "${milestone}".`;
}

/**
 * As etapas em curso da execução: a que espera uma pessoa oferece decidir (concluir, escolher o caminho ou acionar uma
 * exceção) e entregar a etapa a um card filho; a que espera um marco diz o que o quadro tem de fazer.
 */
export function ProcessSteps({
  run,
  cardId,
  workspaceId,
  permissions,
  commands,
  onChanged,
  onDelegated,
}: Readonly<ProcessStepsProps>) {
  const deciding = useTaskToDecide(workspaceId);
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
          <li key={activation.step} className="border rounded p-2 small">
            <p className="fw-semibold mb-1">{activation.stepName}</p>
            {activation.waiting === 'milestone' ? (
              <p className="text-body-secondary mb-0">
                {milestoneText(activation)}
              </p>
            ) : (
              <div className="d-flex flex-wrap gap-2">
                {permissions.decide && activation.taskId ? (
                  <CButton
                    size="sm"
                    color="primary"
                    disabled={blocked || deciding.opening}
                    onClick={() => deciding.open(activation.taskId ?? '')}
                  >
                    Decidir a etapa
                  </CButton>
                ) : null}
                {permissions.delegate && activation.taskId ? (
                  <CButton
                    size="sm"
                    color="secondary"
                    variant="outline"
                    disabled={blocked || busy}
                    onClick={() => setDelegating(activation)}
                  >
                    Delegar a um cartão filho
                  </CButton>
                ) : null}
              </div>
            )}
          </li>
        ))}
      </ul>
      {deciding.problem ? (
        <p role="alert" className="small text-danger mb-0">
          {deciding.problem}
        </p>
      ) : null}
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
