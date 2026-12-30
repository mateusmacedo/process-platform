'use client';

import { CAlert, CButton } from '@coreui/react';
import { usePathname, useRouter, useSearchParams } from 'next/navigation';
import { Fragment, type ReactNode, Suspense, useEffect, useState } from 'react';

import {
  WORKSPACE_PARAM,
  writeWorkspaceAddress,
} from '@/core/session/panel-address';
import type { Session, WorkspaceAccess } from '@/core/session/session';
import { useSession } from '@/core/session/session-context';
import { LoadingState } from '@/shared/ui/states';

import { isWorkspaceFreeRoute } from './nav';
import { switchTarget } from './switch-target';
import { WorkspaceDialog } from './workspace-dialog';

const SWITCHING_LABEL = 'Abrindo o espaço de trabalho…';

function WorkspaceRefusal() {
  const [choosing, setChoosing] = useState(false);
  return (
    <div className="text-center py-5">
      <h1 className="h4">Você não tem acesso a este espaço de trabalho</h1>
      <p className="text-body-secondary">
        O endereço aberto é de um espaço que o seu acesso não inclui.
      </p>
      <CButton color="primary" onClick={() => setChoosing(true)} type="button">
        Escolher outro espaço
      </CButton>
      {choosing && <WorkspaceDialog onClose={() => setChoosing(false)} />}
    </div>
  );
}

function LostWorkspaceNotice() {
  const { lostWorkspaceId, activeWorkspace } = useSession();
  const [dismissedId, setDismissedId] = useState<string>();
  if (lostWorkspaceId === undefined || lostWorkspaceId === dismissedId) {
    return null;
  }
  return (
    <CAlert
      color="warning"
      dismissible
      onClose={() => setDismissedId(lostWorkspaceId)}
    >
      {`O espaço de trabalho que você usava não está mais disponível. Você está em ${activeWorkspace?.name}.`}
    </CAlert>
  );
}

interface AddressWriterProps {
  readonly workspaceId: string;
  readonly pathname: string;
  readonly requested: string | null;
}

/**
 * Leva o espaço em uso ao endereço que não o tem, a cada rota.
 *
 * WHY: é um irmão antes das telas, para o efeito rodar antes dos delas. Uma escrita no histórico depois de um
 * `router.replace` faria o Next descartar a navegação, como a da página sem acesso.
 */
function AddressWriter({
  workspaceId,
  pathname,
  requested,
}: Readonly<AddressWriterProps>) {
  // biome-ignore lint/correctness/useExhaustiveDependencies: a rota nova pede a escrita do espaço no endereço dela
  useEffect(() => {
    if (requested !== workspaceId) {
      writeWorkspaceAddress(workspaceId);
    }
  }, [pathname, requested, workspaceId]);
  return null;
}

interface LostWorkspaceExitProps {
  readonly pathname: string;
  readonly search: string;
  readonly workspaceId: string;
}

/**
 * Leva o endereço de um espaço que se perdeu à raiz da seção no espaço que ficou, para nenhuma tela montar pedindo o
 * quadro, o cartão ou a execução do antigo.
 */
function LostWorkspaceExit({
  pathname,
  search,
  workspaceId,
}: Readonly<LostWorkspaceExitProps>) {
  const router = useRouter();
  useEffect(() => {
    router.replace(switchTarget({ pathname, search, workspaceId }));
  }, [router, pathname, search, workspaceId]);
  return <LoadingState label={SWITCHING_LABEL} />;
}

interface AddressedContentProps {
  readonly session: Session;
  readonly active?: WorkspaceAccess;
  readonly children: ReactNode;
}

/**
 * O endereço manda no espaço: se ele pede outro que a pessoa alcança, a sessão troca antes de qualquer tela montar; se
 * pede um que ela não alcança, aparece a recusa e a sessão fica sem espaço até a escolha, abrindo só as telas que não
 * são de um espaço; sem pedido, o espaço em uso vai para o endereço. A `key` descarta na troca tudo o que as telas
 * tinham, inclusive as que o Next mantém escondidas.
 */
function AddressedContent({
  session,
  active,
  children,
}: Readonly<AddressedContentProps>) {
  const { workspaces = [], lostWorkspaceId, selectWorkspace } = session;
  const pathname = usePathname();
  const searchParams = useSearchParams();
  const requested = searchParams.get(WORKSPACE_PARAM);
  const differs = requested !== null && requested !== active?.id;
  const reachable =
    differs && workspaces.some((workspace) => workspace.id === requested);
  const leavingLost =
    active !== undefined &&
    differs &&
    !reachable &&
    requested === lostWorkspaceId;
  const refused = differs && !reachable && !leavingLost;

  useEffect(() => {
    if (differs && !leavingLost && requested !== null) {
      selectWorkspace?.(requested);
    }
  }, [differs, leavingLost, requested, selectWorkspace]);

  if (refused) {
    return <WorkspaceRefusal />;
  }
  if (reachable) {
    return <LoadingState label={SWITCHING_LABEL} />;
  }
  if (!active) {
    return isWorkspaceFreeRoute(pathname) ? children : <WorkspaceRefusal />;
  }
  if (leavingLost) {
    return (
      <LostWorkspaceExit
        pathname={pathname}
        search={`?${searchParams.toString()}`}
        workspaceId={active.id}
      />
    );
  }
  return (
    <Fragment key={active.id}>
      <AddressWriter
        pathname={pathname}
        requested={requested}
        workspaceId={active.id}
      />
      <LostWorkspaceNotice />
      {children}
    </Fragment>
  );
}

export interface WorkspaceGateProps {
  readonly children: ReactNode;
}

/**
 * NOTE: sem espaço ativo nem recusa (sessão ainda sem resposta, ou pessoa sem espaço), quem decide é o `SessionGate`.
 */
export function WorkspaceGate({ children }: Readonly<WorkspaceGateProps>) {
  const session = useSession();
  const { status, activeWorkspace, refusedWorkspaceId } = session;
  const addressed =
    activeWorkspace !== undefined || refusedWorkspaceId !== undefined;
  if (status !== 'ready' || !addressed) {
    return children;
  }
  return (
    <Suspense fallback={<LoadingState label={SWITCHING_LABEL} />}>
      <AddressedContent active={activeWorkspace} session={session}>
        {children}
      </AddressedContent>
    </Suspense>
  );
}
