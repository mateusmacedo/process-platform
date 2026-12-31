import type { VersionSummary } from '@/shared/api/process-contract';
import { ConfirmModal } from '@/shared/ui/confirm-modal';

import type { CatalogActions } from './catalog-actions';
import { DraftHistoryDialog } from './draft-history-dialog';
import {
  ArchivedProcessesDialog,
  ProcessVersionsDialog,
} from './process-list-dialogs';
import type { ProcessPermissions } from './process-permissions';
import type { CatalogDialogKind } from './process-switcher';
import {
  ProcessDescriptionDialog,
  ProcessNameDialog,
} from './process-text-dialogs';
import { RevisionCompare } from './revision-compare';
import { SwitchConfirmDialog } from './switch-confirm-dialog';
import { useProcessVersions } from './use-process-versions';
import type { ProcessWorkspace } from './use-process-workspace';

/** Janela aberta na página de processos. */
export type CatalogDialog =
  | { readonly kind: CatalogDialogKind | 'versions' | 'history' }
  | { readonly kind: 'open-version'; readonly version: VersionSummary };

export interface CatalogDialogsProps {
  readonly workspace: ProcessWorkspace;
  readonly actions: CatalogActions;
  readonly permissions: ProcessPermissions;
  readonly dialog: CatalogDialog | null;
  readonly onDialog: (dialog: CatalogDialog | null) => void;
  readonly canDescribe?: boolean;
  /** O rascunho vazio da descrição foi criado. */
  readonly onDescribed?: (processId: string) => void;
}

interface VersionsDialogProps {
  readonly workspace: ProcessWorkspace;
  readonly processId: string;
  readonly processName: string;
  readonly canOpenAsDraft: boolean;
  readonly canDeactivate: boolean;
  readonly onOpenVersion: (version: VersionSummary) => void;
  readonly onClose: () => void;
}

/** A janela de versões: lê a lista do serviço quando abre, desativa versão e compara revisões. */
function VersionsDialog({
  workspace,
  processId,
  processName,
  canOpenAsDraft,
  canDeactivate,
  onOpenVersion,
  onClose,
}: Readonly<VersionsDialogProps>) {
  const { source } = workspace.catalog;
  const { reading, retry, deactivate } = useProcessVersions({
    source,
    processId,
  });
  return (
    <ProcessVersionsDialog
      processName={processName}
      reading={reading}
      canOpenAsDraft={canOpenAsDraft}
      canDeactivate={canDeactivate}
      compare={
        reading.kind === 'ready' ? (
          <RevisionCompare
            source={source}
            processId={processId}
            versions={reading.versions}
          />
        ) : null
      }
      onOpenVersion={onOpenVersion}
      onDeactivate={deactivate}
      onRetry={retry}
      onClose={onClose}
    />
  );
}

/** A janela já fechou: a recusa da gravação aparece como aviso na tela. */
async function showRefusal(
  workspace: CatalogDialogsProps['workspace'],
  refusal: Promise<string | null>,
): Promise<void> {
  const message = await refusal;
  if (message !== null) {
    workspace.showNotice(message);
  }
}

interface RevisionDialogsProps extends CatalogDialogsProps {
  readonly process: NonNullable<ProcessWorkspace['active']>;
}

/** As janelas do que já foi gravado: o histórico do rascunho, as versões e a troca do rascunho por uma delas. */
function RevisionDialogs({
  workspace,
  actions,
  permissions,
  dialog,
  onDialog,
  process,
}: Readonly<RevisionDialogsProps>) {
  const { source } = workspace.catalog;
  const close = () => onDialog(null);
  return (
    <>
      {dialog?.kind === 'history' && source ? (
        <DraftHistoryDialog
          source={source}
          processId={process.id}
          unsaved={() => workspace.guardRef.current?.hasChanges === true}
          canRestore={permissions.update}
          onRestored={workspace.reloadFromServer}
          onClose={close}
        />
      ) : null}
      {dialog?.kind === 'versions' ? (
        <VersionsDialog
          workspace={workspace}
          processId={process.id}
          processName={process.name}
          canOpenAsDraft={permissions.update}
          canDeactivate={permissions.publish}
          onOpenVersion={(version) =>
            onDialog({ kind: 'open-version', version })
          }
          onClose={close}
        />
      ) : null}
      {dialog?.kind === 'open-version' ? (
        <ConfirmModal
          visible
          title={`Abrir a versão ${dialog.version.number} como rascunho`}
          confirmLabel="Substituir o rascunho"
          confirmColor="warning"
          onConfirm={() => {
            close();
            actions.openVersion(dialog.version.number);
          }}
          onCancel={() => onDialog({ kind: 'versions' })}
        >
          O rascunho atual, inclusive o que não foi salvo, será substituído pelo
          desenho desta versão. As versões publicadas não mudam.
        </ConfirmModal>
      ) : null}
    </>
  );
}

/** As janelas do catálogo: nome, descrição, arquivar, arquivados, versões e a confirmação da troca de processo. */
export function CatalogDialogs({
  workspace,
  actions,
  permissions,
  dialog,
  onDialog,
  canDescribe = false,
  onDescribed = () => undefined,
}: Readonly<CatalogDialogsProps>) {
  const { active } = workspace;
  const close = () => onDialog(null);

  async function closeWhenDone(refusal: Promise<string | null>) {
    const message = await refusal;
    if (message === null) {
      close();
    }
    return message;
  }

  return (
    <>
      {dialog?.kind === 'new' ? (
        <ProcessNameDialog
          title="Novo processo"
          creating
          confirmLabel="Criar processo"
          initialName=""
          onSave={(name) => closeWhenDone(actions.create(name))}
          onCancel={close}
          onDescribe={
            canDescribe ? () => onDialog({ kind: 'describe-new' }) : undefined
          }
        />
      ) : null}
      {dialog?.kind === 'describe-new' ? (
        <ProcessNameDialog
          title="Descrever processo"
          creating
          confirmLabel="Criar rascunho e descrever"
          initialName=""
          onSave={(name) =>
            closeWhenDone(
              actions.createDescribed({ name, onCreated: onDescribed }),
            )
          }
          onCancel={close}
        />
      ) : null}
      {dialog?.kind === 'rename' && active ? (
        <ProcessNameDialog
          title="Renomear processo"
          confirmLabel="Renomear"
          initialName={active.name}
          onSave={(name) => closeWhenDone(actions.rename(name))}
          onCancel={close}
        />
      ) : null}
      {dialog?.kind === 'describe' && active ? (
        <ProcessDescriptionDialog
          initialDescription={active.description ?? ''}
          onSave={(description) => {
            close();
            void showRefusal(workspace, actions.describe(description));
          }}
          onCancel={close}
        />
      ) : null}
      {dialog?.kind === 'archive' && active ? (
        <ConfirmModal
          visible
          title="Arquivar processo"
          confirmLabel="Arquivar"
          confirmColor="warning"
          onConfirm={() => {
            close();
            actions.archive();
          }}
          onCancel={close}
        >
          {`${active.name} sai do seletor e dos processos que o quadro oferece. As versões publicadas continuam guardadas, e o processo pode ser restaurado em "Arquivados".`}
        </ConfirmModal>
      ) : null}
      {dialog?.kind === 'archived' ? (
        <ArchivedProcessesDialog
          archived={workspace.archived}
          canRestore={permissions.update}
          onRestore={actions.restore}
          onClose={close}
        />
      ) : null}
      {active ? (
        <RevisionDialogs
          workspace={workspace}
          actions={actions}
          permissions={permissions}
          dialog={dialog}
          onDialog={onDialog}
          process={active}
        />
      ) : null}
      {workspace.confirmingSwitch && active ? (
        <SwitchConfirmDialog
          processName={active.name}
          onSaveAndSwitch={workspace.saveAndSwitch}
          onSwitch={workspace.switchWithoutSaving}
          onCancel={workspace.cancelSwitch}
        />
      ) : null}
    </>
  );
}
