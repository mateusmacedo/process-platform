import { CAlert, CButton } from '@coreui/react';
import { useState } from 'react';
import type { ProcessWorkspace } from './use-process-workspace';

export interface WorkspaceNoticesProps {
  readonly workspace: ProcessWorkspace;
}

interface ConflictNoticeProps {
  readonly message: string;
  /** Uma leitura ou uma escolha anterior está em andamento; as escolhas esperam ela terminar. */
  readonly busy: boolean;
  readonly onReload: () => void;
  readonly onKeepMine: () => void;
}

/** O processo foi alterado em outro lugar: a edição continua na tela, e a pessoa escolhe o que vale. */
function ConflictNotice({
  message,
  busy,
  onReload,
  onKeepMine,
}: Readonly<ConflictNoticeProps>) {
  return (
    <CAlert color="warning" className="py-2 small">
      <p className="mb-2">
        {`${message} A sua edição continua nesta tela. Recarregar traz o que está gravado e descarta o que você não salvou; manter grava a sua versão por cima.`}
      </p>
      <div className="d-flex flex-wrap gap-2">
        <CButton
          color="secondary"
          variant="outline"
          size="sm"
          type="button"
          disabled={busy}
          onClick={onReload}
        >
          Recarregar do servidor
        </CButton>
        <CButton
          color="primary"
          size="sm"
          type="button"
          disabled={busy}
          onClick={onKeepMine}
        >
          Manter a minha versão
        </CButton>
      </div>
    </CAlert>
  );
}

/**
 * Avisos da página de processos: o do endereço, o da leitura do catálogo e o do conflito de gravação do rascunho. Com
 * uma escolha do conflito em andamento (recarregar ou manter), as duas ficam travadas.
 */
export function WorkspaceNotices({
  workspace,
}: Readonly<WorkspaceNoticesProps>) {
  const { catalog, conflict } = workspace;
  const [resolving, setResolving] = useState(false);
  const busy = catalog.loading || resolving;

  async function resolve(action: () => Promise<unknown>) {
    setResolving(true);
    await action();
    setResolving(false);
  }

  return (
    <>
      {workspace.notice === null ? null : (
        <CAlert
          color="warning"
          dismissible
          onClose={workspace.dismissNotice}
          className="py-2 small"
        >
          {workspace.notice}
        </CAlert>
      )}
      {catalog.loadFailure === null ? null : (
        <CAlert color="danger" className="py-2 small">
          {`Os processos não puderam ser recarregados. ${catalog.loadFailure.message}`}
        </CAlert>
      )}
      {conflict === null ? null : (
        <ConflictNotice
          message={conflict.message}
          busy={busy}
          onReload={() => {
            void resolve(workspace.reloadFromServer);
          }}
          onKeepMine={() => {
            void resolve(workspace.keepMine);
          }}
        />
      )}
    </>
  );
}
