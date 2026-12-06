import type { ReactNode } from 'react';

import type { Session } from '@/core/session/session';
import { SessionProvider } from '@/core/session/session-context';
import { apiResponse, sentRequest } from '@/shared/api/api-test-kit';
import type { BoardApi } from '@/shared/api/board-api';
import type { CardApi } from '@/shared/api/card-api';
import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import type { WorkspaceMemberName } from '@/shared/process/board-service-content';
import {
  FAKE_WORKSPACE_ID,
  type FakeBoardService,
  fakeBoardService,
} from '@/shared/process/board-service-fake';
import type { FakeServiceBoard } from '@/shared/process/board-service-records';
import type { ProcessDefinition } from '@/shared/process/catalog';
import {
  type FakeDefinitionsApi,
  fakeDefinitionsApi,
} from '@/shared/process/definitions-api-fake';

const WORKSPACE_NAME = 'Operações';

/** A sessão de quem está logado, no workspace do serviço simulado; com `null`, sem workspace ativo. */
export function workspaceSession(
  workspaceId: string | null = FAKE_WORKSPACE_ID,
): Session {
  const workspace =
    workspaceId === null
      ? undefined
      : { id: workspaceId, name: WORKSPACE_NAME, permissions: [] };
  return {
    status: 'ready',
    user: { displayName: 'Ana' },
    permissions: new Set(),
    workspaces: workspace === undefined ? [] : [workspace],
    activeWorkspace: workspace,
    reload: () => undefined,
  };
}

export interface ServiceServerParams {
  readonly boards?: readonly FakeServiceBoard[];
  readonly definitions?: readonly ProcessDefinition[];
}

/** O serviço `board` e as definições de processo simulados, e a API do painel sobre os dois. */
export interface ServiceServer {
  readonly service: FakeBoardService;
  readonly processDefinitions: FakeDefinitionsApi;
  readonly api: PanelApi;
}

/**
 * O servidor simulado das telas de processos. NOTE: a API do painel só tem as rotas de leitura que essas telas usam; a
 * rota antiga dos documentos de quadro fica de fora, porque elas não a chamam.
 */
export function serviceServer(params: ServiceServerParams): ServiceServer {
  const service = fakeBoardService({ boards: params.boards });
  const processDefinitions = fakeDefinitionsApi(params.definitions);
  const api: PanelApi = {
    boards: {} as never,
    board: service.board as BoardApi,
    cards: service.cards as CardApi,
    processDefinitions,
  };
  return { service, processDefinitions, api };
}

export interface ServiceProvidersProps {
  readonly api: PanelApi;
  /** Sem ela, a sessão no workspace do serviço simulado. */
  readonly session?: Session;
  readonly children: ReactNode;
}

/** A sessão e a API do painel, como o shell as entrega às telas. */
export function ServiceProviders({
  api,
  session = workspaceSession(),
  children,
}: Readonly<ServiceProvidersProps>) {
  return (
    <SessionProvider value={session}>
      <PanelApiProvider value={api}>{children}</PanelApiProvider>
    </SessionProvider>
  );
}

const MEMBERS_PATH = `/access/workspaces/${FAKE_WORKSPACE_ID}`;
const NOT_FOUND = 404;

/**
 * Simula o BFF respondendo os membros do workspace do serviço simulado (`/access/workspaces/{id}`); o resto responde
 * 404. Desfaça com `vi.unstubAllGlobals()`.
 */
export function stubWorkspaceMembers(
  members: readonly WorkspaceMemberName[],
): void {
  const body = {
    id: FAKE_WORKSPACE_ID,
    name: WORKSPACE_NAME,
    permissions: [],
    roles: [],
    members: members.map((member) => ({ ...member, email: '', roles: [] })),
  };
  vi.stubGlobal(
    'fetch',
    vi.fn<typeof fetch>(async (...call) =>
      sentRequest(call).url === MEMBERS_PATH
        ? apiResponse({ body })
        : apiResponse({ status: NOT_FOUND }),
    ),
  );
}
