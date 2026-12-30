'use client';

import { CButton, CSpinner } from '@coreui/react';
import { useState } from 'react';
import { useOptionalSession } from '@/core/session/session-context';
import type { ConnectionData } from '@/shared/api/connection-contract';
import type { PagedList } from '@/shared/hooks/use-paged-list';
import { useScreenReady } from '@/shared/hooks/use-screen-ready';
import { EmptyState, ErrorState, LoadingState } from '@/shared/ui/states';

import { ConnectionFormDialog } from './connection-form-dialog';
import { ConnectionRemoveDialog } from './connection-remove-dialog';
import { ConnectionTable } from './connection-table';
import { useConnectionList } from './use-connection-list';

/** A janela aberta sobre a lista: o formulário (`connection` nulo cria) ou a confirmação de remover. */
type ConnectionDialog =
  | { readonly kind: 'form'; readonly connection: ConnectionData | null }
  | { readonly kind: 'remove'; readonly connection: ConnectionData };

interface ConnectionsBodyProps {
  readonly list: PagedList<ConnectionData>;
  readonly onCreate: () => void;
  readonly onEdit: (connection: ConnectionData) => void;
  readonly onRemove: (connection: ConnectionData) => void;
}

interface NewConnectionButtonProps {
  readonly onClick: () => void;
}

function NewConnectionButton({ onClick }: Readonly<NewConnectionButtonProps>) {
  return (
    <CButton color="primary" onClick={onClick} type="button">
      Nova conexão
    </CButton>
  );
}

interface LoadMoreProps {
  readonly list: PagedList<ConnectionData>;
}

function LoadMore({ list }: Readonly<LoadMoreProps>) {
  return (
    <div className="mt-2">
      {list.moreFailure && (
        <div className="alert alert-danger mb-2" role="alert">
          {list.moreFailure}
        </div>
      )}
      <CButton
        color="secondary"
        disabled={list.loadingMore}
        onClick={list.loadMore}
        type="button"
        variant="ghost"
      >
        {list.loadingMore && (
          <CSpinner aria-hidden="true" className="me-2" size="sm" />
        )}
        Carregar mais
      </CButton>
    </div>
  );
}

function ConnectionsBody({
  list,
  onCreate,
  onEdit,
  onRemove,
}: Readonly<ConnectionsBodyProps>) {
  const { phase, items } = list;
  useScreenReady(phase.kind !== 'ready');
  if (phase.kind === 'loading') {
    return <LoadingState label="Carregando as conexões…" />;
  }
  if (phase.kind === 'failed') {
    return <ErrorState message={phase.message} onRetry={list.retry} />;
  }
  if (items.length === 0) {
    return (
      <EmptyState message="Nenhuma conexão neste espaço.">
        <NewConnectionButton onClick={onCreate} />
      </EmptyState>
    );
  }
  return (
    <>
      <div className="d-flex justify-content-end mb-3">
        <NewConnectionButton onClick={onCreate} />
      </div>
      <ConnectionTable
        connections={items}
        onEdit={onEdit}
        onRemove={onRemove}
      />
      {list.hasMore && <LoadMore list={list} />}
    </>
  );
}

interface ConnectionDialogsProps {
  readonly workspaceId: string;
  readonly dialog: ConnectionDialog | null;
  readonly onClose: () => void;
  readonly onChanged: () => void;
}

function ConnectionDialogs({
  workspaceId,
  dialog,
  onClose,
  onChanged,
}: Readonly<ConnectionDialogsProps>) {
  if (dialog === null) {
    return null;
  }
  if (dialog.kind === 'remove') {
    return (
      <ConnectionRemoveDialog
        connection={dialog.connection}
        key={dialog.connection.connectionId}
        onClose={onClose}
        onRemoved={onChanged}
      />
    );
  }
  return (
    <ConnectionFormDialog
      connection={dialog.connection}
      key={dialog.connection?.connectionId ?? 'new'}
      onClose={onClose}
      onSaved={onChanged}
      workspaceId={workspaceId}
    />
  );
}

interface ConnectionsContentProps {
  readonly workspaceId: string;
}

function ConnectionsContent({
  workspaceId,
}: Readonly<ConnectionsContentProps>) {
  const list = useConnectionList(workspaceId);
  const [dialog, setDialog] = useState<ConnectionDialog | null>(null);
  return (
    <>
      <ConnectionsBody
        list={list}
        onCreate={() => setDialog({ kind: 'form', connection: null })}
        onEdit={(connection) => setDialog({ kind: 'form', connection })}
        onRemove={(connection) => setDialog({ kind: 'remove', connection })}
      />
      <ConnectionDialogs
        dialog={dialog}
        onChanged={list.reload}
        onClose={() => setDialog(null)}
        workspaceId={workspaceId}
      />
    </>
  );
}

/**
 * "Conexões": os destinos HTTP e de e-mail que as atividades dos processos do workspace ativo chamam, lidos do serviço
 * `process`. Quem administra o espaço (`workspace:manage`, conferida pelo menu e pela rota) cria, edita e remove; o
 * segredo de uma conexão só é escrito aqui, nunca mostrado.
 */
export function ConnectionsScreen() {
  const workspaceId = useOptionalSession()?.activeWorkspace?.id;
  if (!workspaceId) {
    return (
      <EmptyState message="Escolha um espaço de trabalho para ver as conexões." />
    );
  }
  return <ConnectionsContent key={workspaceId} workspaceId={workspaceId} />;
}
