'use client';

import { lacksWorkspace } from '@/core/session/no-workspace';
import { useSession } from '@/core/session/session-context';

/** O motivo de estar na página: nenhum workspace, ou uma área que o workspace ativo não libera. */
export function NoAccessMessage() {
  const session = useSession();
  if (lacksWorkspace(session)) {
    return (
      <>
        <h1 className="h4">Seu usuário ainda não tem acesso</h1>
        <p className="text-body-secondary mb-0">
          Nenhuma área do painel está liberada para você. Peça o acesso a quem
          administra os usuários.
        </p>
      </>
    );
  }
  const workspaceName = session.activeWorkspace?.name;
  const where = workspaceName ? ` em ${workspaceName}` : '';
  return (
    <>
      <h1 className="h4">Esta área não está liberada para você</h1>
      <p className="text-body-secondary mb-0">
        {`Seu acesso${where} não inclui a área que você abriu. Escolha outro espaço de trabalho no menu do usuário ou peça o acesso a quem administra o espaço.`}
      </p>
    </>
  );
}
