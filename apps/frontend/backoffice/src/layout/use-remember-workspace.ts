import { useSession } from '@/core/session/session-context';
import { reportScriptError } from '@/shared/api/client-events';
import { saveRecentWorkspace } from '@/shared/api/recent-workspaces-api';
import { useOptionalToast } from '@/shared/ui/toast';

const NOT_SAVED_MESSAGE =
  'Não foi possível guardar este espaço como o último usado. Em outro navegador, o painel pode abrir em outro espaço.';

/** WHY: o relato do navegador só leva o nome do erro, que é o que identifica a falha para quem opera. */
const NOT_SAVED_ERROR = { name: 'RecentWorkspaceNotSaved' };

/**
 * WHY: a conta guarda a última gravação que chega. Uma por vez, na ordem das trocas, para duas trocas seguidas não
 * deixarem guardado o espaço de antes. O tempo limite do cliente HTTP impede uma gravação presa de segurar as outras.
 */
let lastSave: Promise<void> = Promise.resolve();

function saveInOrder(save: () => Promise<void>): void {
  lastSave = lastSave.then(save, save);
}

export interface RememberWorkspaceOptions {
  /** Só a escolha pela pessoa avisa na tela; nos outros casos a falha vai apenas no relato do navegador. */
  readonly announcesFailure: boolean;
}

/**
 * Grava o espaço como o último da conta, sem segurar a troca, e não grava o que já é o último.
 *
 * WHY: o espaço é marcado antes da resposta, para quem observa o espaço ativo não repetir o pedido em andamento.
 * O pedido sem resposta já é relatado pelo cliente HTTP; só a recusa com status precisa do relato daqui.
 */
export function useRememberWorkspace({
  announcesFailure,
}: RememberWorkspaceOptions): (workspaceId: string) => void {
  const toast = useOptionalToast();
  const { recentWorkspaceIds, noteRecentWorkspace } = useSession();

  async function save(workspaceId: string): Promise<void> {
    const result = await saveRecentWorkspace({
      workspaceId,
      idempotencyKey: crypto.randomUUID(),
    });
    if (result.ok) {
      return;
    }
    if (announcesFailure) {
      toast?.warning(NOT_SAVED_MESSAGE);
    }
    if (result.error.status !== undefined) {
      reportScriptError(NOT_SAVED_ERROR);
    }
  }

  return (workspaceId) => {
    if (recentWorkspaceIds?.[0] === workspaceId) {
      return;
    }
    noteRecentWorkspace?.(workspaceId);
    saveInOrder(() => save(workspaceId));
  };
}
