'use client';

import { useCallback, useEffect, useMemo, useState } from 'react';

import {
  resolveActiveWorkspace,
  TAB_OWNER_STORAGE_KEY,
  TAB_WORKSPACE_STORAGE_KEY,
} from '@/core/session/active-workspace';
import { requestedWorkspaceOf } from '@/core/session/panel-address';
import type {
  Session,
  SessionStatus,
  SessionUser,
  WorkspaceAccess,
} from '@/core/session/session';
import { SIGN_IN_PAGE, signInPageUrl } from '@/core/session/session-routes';
import type { SessionApi, SessionCheck } from '@/shared/api/session-api';

import { useForbiddenRecheck } from './use-forbidden-recheck';
import { useSessionExpiryRecheck } from './use-session-expiry-recheck';

/** `navigate` troca o endereço do navegador; `currentPath` devolve o caminho com a query, como `/quadro?x=1`. */
export interface BffSessionOptions {
  readonly api: SessionApi;
  readonly navigate: (url: string) => void;
  readonly currentPath: () => string;
}

interface SessionState {
  readonly status: SessionStatus;
  readonly user: SessionUser | null;
  readonly platformAdmin: boolean;
  readonly workspaces: readonly WorkspaceAccess[];
  readonly recentWorkspaceIds?: readonly string[];
  readonly error?: string;
}

interface WorkspaceChoice {
  readonly addressId: string | null;
  readonly tabId: string | null;
  /** A pessoa que usou o `tabId`; `null` enquanto não há espaço guardado com pessoa ou a sessão não informa o id. */
  readonly ownerId: string | null;
  readonly lostId?: string;
}

const NO_PERMISSIONS: ReadonlySet<string> = new Set();
const NO_ACCESS = { platformAdmin: false, workspaces: [] };

const LOADING: SessionState = { status: 'loading', user: null, ...NO_ACCESS };
const SIGNED_OUT: SessionState = {
  status: 'expired',
  user: null,
  ...NO_ACCESS,
};
const UNAVAILABLE: SessionState = {
  status: 'error',
  user: null,
  ...NO_ACCESS,
  error: 'Não foi possível verificar sua sessão agora.',
};

/**
 * WHY: armazenamento bloqueado ou indisponível (modo privado, render no servidor) não pode derrubar a sessão; sem
 * escolha salva, vale a ordem de `resolveActiveWorkspace`.
 */
function readTabStorage(key: string): string | null {
  try {
    return window.sessionStorage.getItem(key);
  } catch {
    return null;
  }
}

interface TabWorkspace {
  readonly workspaceId: string;
  readonly ownerId: string;
}

/** WHY: o erro é descartado porque, com o armazenamento cheio ou bloqueado, o endereço ainda leva o espaço. */
function writeTabWorkspace({ workspaceId, ownerId }: TabWorkspace): void {
  try {
    window.sessionStorage.setItem(TAB_WORKSPACE_STORAGE_KEY, workspaceId);
    window.sessionStorage.setItem(TAB_OWNER_STORAGE_KEY, ownerId);
  } catch {}
}

/** WHY: espaço guardado sem pessoa tem origem desconhecida e não é usado, nem quando a sessão não informa o id. */
function readTabChoice(): Pick<WorkspaceChoice, 'tabId' | 'ownerId'> {
  const ownerId = readTabStorage(TAB_OWNER_STORAGE_KEY);
  const tabId =
    ownerId === null ? null : readTabStorage(TAB_WORKSPACE_STORAGE_KEY);
  return { tabId, ownerId };
}

/** WHY: no render do servidor não há endereço; a escolha é relida no navegador. */
function initialChoice(currentPath: () => string): WorkspaceChoice {
  try {
    return {
      addressId: requestedWorkspaceOf(currentPath()),
      ...readTabChoice(),
    };
  } catch {
    return { addressId: null, tabId: null, ownerId: null };
  }
}

/** O que a aba guardou só vale para quem o guardou. */
function choiceOf(
  choice: WorkspaceChoice,
  personId: string | null,
): WorkspaceChoice {
  if (choice.ownerId === personId) {
    return choice;
  }
  return { addressId: choice.addressId, tabId: null, ownerId: personId };
}

/** O último espaço que esta aba gravou, com quem o usou: a pessoa que entra depois não o herda. */
interface NotedWorkspace {
  readonly workspaceId: string;
  readonly ownerId: string | null;
}

/**
 * WHY: o espaço marcado nesta aba fica à frente do que a leitura da sessão trouxe, para uma releitura atrasada não
 * fazer o painel pular a gravação do próximo.
 */
function withNoted(
  recentIds: readonly string[] | undefined,
  notedId: string | undefined,
): readonly string[] | undefined {
  if (notedId === undefined) {
    return recentIds;
  }
  const others = (recentIds ?? []).filter((id) => id !== notedId);
  return [notedId, ...others];
}

function permissionsOf(
  workspace: WorkspaceAccess | undefined,
): ReadonlySet<string> {
  if (!workspace) {
    return NO_PERMISSIONS;
  }
  return new Set(workspace.permissions);
}

function isSignInPage(path: string): boolean {
  const [pathname] = path.split('?');
  return pathname === SIGN_IN_PAGE || pathname.startsWith(`${SIGN_IN_PAGE}/`);
}

function stateOf(check: SessionCheck): SessionState {
  switch (check.kind) {
    case 'signed-in':
      return {
        status: 'ready',
        user: check.user,
        platformAdmin: check.access.platformAdmin,
        workspaces: check.access.workspaces,
        recentWorkspaceIds: check.recentWorkspaceIds,
      };
    case 'signed-out':
      return SIGNED_OUT;
    case 'unavailable':
      return UNAVAILABLE;
  }
}

/**
 * A sessão real do painel, lida do BFF. O menu usa as permissões do espaço ativo, que vem do endereço, da aba, da
 * conta ou do começo da lista.
 *
 * WHY: quem chega sem sessão vai para a página de entrar com o caminho de volta, e a sessão segue `loading` até a
 * navegação acontecer, para a tela não piscar com o aviso de sessão expirada. Só a própria página de entrar vê o
 * estado `expired`.
 *
 * WHY: o espaço resolvido vira a escolha da aba, para a perda dele ser reconhecida numa releitura da sessão.
 *
 * NOTE: `reload` navega para o endereço atual, o que recarrega a página e refaz a leitura da sessão. `recheck` relê a
 * sessão sem sair da página, pelas mesmas regras da leitura inicial, mas a falha passageira do BFF (rede, tempo
 * esgotado ou `5xx`) mantém o estado que a tela tem, em vez de trocá-la pelo erro.
 */
export function useBffSession({
  api,
  navigate,
  currentPath,
}: BffSessionOptions): Session {
  const [state, setState] = useState<SessionState>(LOADING);
  const [storedChoice, setStoredChoice] = useState(() =>
    initialChoice(currentPath),
  );
  const [noted, setNoted] = useState<NotedWorkspace>();
  const personId = state.user?.personId ?? null;
  const notedId = noted?.ownerId === personId ? noted.workspaceId : undefined;
  const noteRecentWorkspace = useCallback(
    (workspaceId: string) => setNoted({ workspaceId, ownerId: personId }),
    [personId],
  );
  const choice = choiceOf(storedChoice, personId);

  const applyCheck = useCallback(
    (check: SessionCheck) => {
      const path = currentPath();
      if (check.kind === 'signed-out' && !isSignInPage(path)) {
        navigate(signInPageUrl(path));
        return;
      }
      setState(stateOf(check));
    },
    [navigate, currentPath],
  );

  useEffect(() => {
    let active = true;
    void api.current().then((check) => {
      if (active) {
        applyCheck(check);
      }
    });
    return () => {
      active = false;
    };
  }, [api, applyCheck]);

  const reload = useCallback(() => {
    navigate(currentPath());
  }, [navigate, currentPath]);

  const recheck = useCallback(() => {
    void api.current().then((check) => {
      if (check.kind !== 'unavailable') {
        applyCheck(check);
      }
    });
  }, [api, applyCheck]);

  const signIn = useCallback(() => {
    const path = currentPath();
    navigate(signInPageUrl(isSignInPage(path) ? null : path));
  }, [navigate, currentPath]);

  const signOut = useCallback(() => {
    void api.end().then(() => navigate(SIGN_IN_PAGE));
  }, [api, navigate]);

  const selectWorkspace = useCallback((workspaceId: string) => {
    setStoredChoice((current) => ({ ...current, addressId: workspaceId }));
  }, []);

  const {
    workspace: activeWorkspace,
    lostId,
    refusedId,
  } = resolveActiveWorkspace({
    workspaces: state.workspaces,
    accountIds: state.recentWorkspaceIds,
    addressId: choice.addressId,
    tabId: choice.tabId,
  });
  const resolvedId = activeWorkspace?.id;

  const changed =
    resolvedId !== choice.tabId || storedChoice.ownerId !== personId;
  if (resolvedId !== undefined && changed) {
    setStoredChoice({
      addressId: lostId === undefined ? choice.addressId : null,
      tabId: resolvedId,
      ownerId: personId,
      lostId: lostId ?? choice.lostId,
    });
  }

  const { tabId: storedTabId, ownerId: storedOwnerId } = storedChoice;
  useEffect(() => {
    if (storedTabId !== null && storedOwnerId !== null) {
      writeTabWorkspace({ workspaceId: storedTabId, ownerId: storedOwnerId });
    }
  }, [storedTabId, storedOwnerId]);

  useForbiddenRecheck({ workspaceId: resolvedId, recheck });
  useSessionExpiryRecheck(recheck);

  return useMemo(
    () => ({
      ...state,
      recentWorkspaceIds: withNoted(state.recentWorkspaceIds, notedId),
      noteRecentWorkspace,
      permissions: permissionsOf(activeWorkspace),
      activeWorkspace,
      lostWorkspaceId: choice.lostId,
      refusedWorkspaceId: refusedId,
      reload,
      recheck,
      signIn,
      signOut,
      selectWorkspace,
    }),
    [
      state,
      notedId,
      noteRecentWorkspace,
      activeWorkspace,
      choice.lostId,
      refusedId,
      reload,
      recheck,
      signIn,
      signOut,
      selectWorkspace,
    ],
  );
}
