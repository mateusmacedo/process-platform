import { CButton } from '@coreui/react';
import { useId, useMemo } from 'react';

import type { RunActivation, RunData } from '@/shared/api/run-contract';
import { adHocActivations } from '@/shared/process/ad-hoc-wait';
import { formatMoment } from '@/shared/process/process-moment';
import type { Registration } from '@/shared/process/use-registration';
import {
  type DirectorySource,
  defaultWorkspaceReader,
  type WorkspaceDetailsReader,
  WorkspaceDirectoryProvider,
} from '@/shared/process/workspace-directory';
import { ConfirmModal } from '@/shared/ui/confirm-modal';

import { AdHocDialog } from './ad-hoc-dialog';
import { useAdHocActivities } from './use-ad-hoc-activities';

interface CancelDialogProps {
  readonly cancelling: Registration<RunActivation, null>;
}

function CancelDialog({ cancelling }: Readonly<CancelDialogProps>) {
  const { wait: activation } = cancelling;
  if (activation === null) {
    return null;
  }
  return (
    <ConfirmModal
      visible
      title={`Cancelar a atividade "${activation.stepName}"`}
      confirmLabel="Cancelar atividade"
      cancelLabel="Manter a atividade"
      confirmColor="danger"
      busy={cancelling.busy}
      onConfirm={() => cancelling.confirm(null)}
      onCancel={cancelling.close}
    >
      <p className="mb-0">
        Ela sai das tarefas de quem a faria, sem resposta. O processo segue como
        está.
      </p>
      {cancelling.problem ? (
        <p role="alert" className="small text-danger mt-2 mb-0">
          {cancelling.problem}
        </p>
      ) : null}
    </ConfirmModal>
  );
}

interface OpenActivityProps {
  readonly activation: RunActivation;
  /** Pede a confirmação do cancelamento; sem ele, a linha só informa. */
  readonly onCancel?: (activation: RunActivation) => void;
}

function OpenActivity({ activation, onCancel }: Readonly<OpenActivityProps>) {
  const { stepName, dueAt } = activation;
  return (
    <li className="d-flex flex-wrap align-items-center gap-2">
      <span className="fw-semibold">{stepName}</span>
      {dueAt === undefined ? null : (
        <span className="text-body-secondary">
          Prazo: {formatMoment(dueAt)}
        </span>
      )}
      {onCancel ? (
        <CButton
          size="sm"
          color="danger"
          variant="ghost"
          aria-label={`Cancelar a atividade ${stepName}`}
          onClick={() => onCancel(activation)}
        >
          Cancelar
        </CButton>
      ) : null}
    </li>
  );
}

export interface AdHocActivitiesProps {
  readonly run: RunData;
  readonly workspaceId: string;
  /** Se quem vê tem `executions:manage`. */
  readonly canManage: boolean;
  /** O serviço aceitou um pedido; a tela lê de novo e avisa com `text`. */
  readonly onChanged: (text: string) => void;
  /** De onde vêm as pessoas, os papéis e os agrupamentos do espaço; o teste passa o simulado. */
  readonly people?: WorkspaceDetailsReader;
}

/**
 * As atividades avulsas da execução, que não estão no desenho: as abertas e, para quem tem `executions:manage` com a
 * execução ativa, os botões de adicionar uma e de cancelar cada uma.
 *
 * WHY: sem nenhuma aberta, a seção é só o botão, ao lado dos outros da execução: uma linha a mais acima do diagrama
 * tiraria a altura dele e faria a página rolar.
 */
export function AdHocActivities({
  run,
  workspaceId,
  canManage,
  onChanged,
  people = defaultWorkspaceReader,
}: Readonly<AdHocActivitiesProps>) {
  const titleId = useId();
  const source = useMemo<DirectorySource>(
    () => ({ workspaceId, reader: people }),
    [workspaceId, people],
  );
  const { adding, cancelling } = useAdHocActivities({
    workspaceId,
    runId: run.runId,
    onDone: onChanged,
  });
  const open = adHocActivations(run);
  const accepts =
    canManage && run.lifecycle === 'active' && run.pending === null;
  if (open.length === 0 && !accepts) {
    return null;
  }
  return (
    <section
      aria-labelledby={titleId}
      className={open.length === 0 ? 'mb-2' : 'w-100 mb-2'}
    >
      <h3
        id={titleId}
        className={open.length === 0 ? 'visually-hidden' : 'h6 mb-1'}
      >
        Atividades avulsas
      </h3>
      {open.length === 0 ? null : (
        <ul className="list-unstyled d-grid gap-1 small mb-2">
          {open.map((activation) => (
            <OpenActivity
              key={activation.activationId}
              activation={activation}
              onCancel={accepts ? cancelling.open : undefined}
            />
          ))}
        </ul>
      )}
      {accepts ? (
        <CButton
          size="sm"
          color="primary"
          variant="outline"
          onClick={() => adding.open(true)}
        >
          Adicionar atividade avulsa
        </CButton>
      ) : null}
      <WorkspaceDirectoryProvider key={workspaceId} source={source}>
        <AdHocDialog adding={adding} />
      </WorkspaceDirectoryProvider>
      <CancelDialog cancelling={cancelling} />
    </section>
  );
}
