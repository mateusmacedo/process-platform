'use client';

import { CAlert, CButton } from '@coreui/react';
import { usePathname, useRouter, useSearchParams } from 'next/navigation';
import {
  Fragment,
  type ReactNode,
  Suspense,
  useEffect,
  useRef,
  useState,
} from 'react';

import {
  WORKSPACE_PARAM,
  writeWorkspaceAddress,
} from '@/core/session/panel-address';
import type { Session, WorkspaceAccess } from '@/core/session/session';
import { useSession } from '@/core/session/session-context';
import { LoadingState } from '@/shared/ui/states';

import { isWorkspaceFreeRoute } from './nav';
import { switchTarget } from './switch-target';
import { useRememberWorkspace } from './use-remember-workspace';
import { WorkspaceDialog } from './workspace-dialog';

const SWITCHING_LABEL = 'Abrindo o espaço de trabalho…';

/** Leva o foco ao que acabou de entrar no lugar da tela, para o leitor de tela e o teclado não ficarem sem lugar. */
function useFocusOnMount<T extends HTMLElement>() {
  const target = useRef<T>(null);
  useEffect(() => target.current?.focus(), []);
  return target;
}

function WorkspaceRefusal() {
  const [choosing, setChoosing] = useState(false);
  const container = useFocusOnMount<HTMLDivElement>();
  return (
    <div className="text-center py-5" ref={container} tabIndex={-1}>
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

/** WHY: o botão que escolheu o espaço some com a recusa, e o foco cairia no corpo da página. */
function ChosenWorkspaceFocus({ name }: Readonly<{ name: string }>) {
  const target = useFocusOnMount<HTMLParagraphElement>();
  return (
    <p className="visually-hidden" ref={target} tabIndex={-1}>
      {`Espaço de trabalho ${name} aberto.`}
    </p>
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
      ariaCloseLabel="Fechar"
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

/**
 * Grava o espaço que acabou de abrir como o último da conta, venha a troca de um link, do voltar ou do avançar.
 *
 * WHY: decide uma vez por montagem. Uma releitura da sessão com o último espaço de outra aba não é troca nesta.
 */
function ActiveWorkspaceRecorder({
  workspaceId,
}: Readonly<{ workspaceId: string }>) {
  const { noteRecentWorkspace } = useSession();
  const rememberWorkspace = useRememberWorkspace({ announcesFailure: false });
  const decided = useRef(false);
  useEffect(() => {
    if (decided.current || !noteRecentWorkspace) {
      return;
    }
    decided.current = true;
    rememberWorkspace(workspaceId);
  }, [noteRecentWorkspace, rememberWorkspace, workspaceId]);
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

interface ChosenAfterRefusalParams {
  readonly showsRefusal: boolean;
  /** O espaço cujas telas vão montar, quando o endereço e a sessão concordam. */
  readonly openedId?: string;
}

/** O espaço que a pessoa abriu a partir da recusa, para o foco ir às telas dele. */
function useChosenAfterRefusal({
  showsRefusal,
  openedId,
}: ChosenAfterRefusalParams): string | undefined {
  const [refusalSeen, setRefusalSeen] = useState(false);
  const [chosenId, setChosenId] = useState<string>();
  if (showsRefusal && !refusalSeen) {
    setRefusalSeen(true);
  }
  if (openedId !== undefined && refusalSeen) {
    setRefusalSeen(false);
    setChosenId(openedId);
  }
  return chosenId;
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
  const [leftLostId, setLeftLostId] = useState<string>();
  const leavingLost =
    active !== undefined &&
    differs &&
    !reachable &&
    requested === lostWorkspaceId &&
    lostWorkspaceId !== leftLostId;
  const refused = differs && !reachable && !leavingLost;
  const showsRefusal =
    refused || (!differs && !active && !isWorkspaceFreeRoute(pathname));

  if (!differs && active && lostWorkspaceId !== leftLostId) {
    setLeftLostId(lostWorkspaceId);
  }
  const chosenId = useChosenAfterRefusal({
    showsRefusal,
    openedId: differs ? undefined : active?.id,
  });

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
    <Fragment key={screensOwner(session.user?.personId, active.id)}>
      <AddressWriter
        pathname={pathname}
        requested={requested}
        workspaceId={active.id}
      />
      <ActiveWorkspaceRecorder workspaceId={active.id} />
      <LostWorkspaceNotice />
      {chosenId === active.id && <ChosenWorkspaceFocus name={active.name} />}
      {children}
    </Fragment>
  );
}

export interface WorkspaceGateProps {
  readonly children: ReactNode;
}

/**
 * WHY: outra pessoa pode entrar no mesmo navegador, em outra aba, e a sessão desta passa a ser a dela. As telas
 * remontam, para ninguém ver nem gravar o que a pessoa de antes carregou ou digitou.
 */
function screensOwner(
  personId: string | undefined,
  workspaceId: string,
): string {
  return `${personId ?? ''}:${workspaceId}`;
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
