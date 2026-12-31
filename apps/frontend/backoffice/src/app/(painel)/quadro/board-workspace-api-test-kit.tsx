import { type RenderResult, render } from '@testing-library/react';
import { Activity, type ReactElement } from 'react';
import type { Session } from '@/core/session/session';
import { SessionProvider } from '@/core/session/session-context';
import { createFakeAssistanceApi } from '@/shared/api/assistance-api-fake';
import type { AutomationApi } from '@/shared/api/automation-api';
import { fakeBindingApi } from '@/shared/api/binding-api-fake';
import { fakeConnectionApi } from '@/shared/api/connection-api-fake';
import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import { fakeProcessApi } from '@/shared/api/process-api-fake';
import { fakeRunApi } from '@/shared/api/run-api-fake';
import { fakeTaskApi } from '@/shared/api/task-api-fake';

import { BoardWorkspace } from './board-workspace';
import type {
  BoardSeed,
  FakeBoardService,
} from './store/board-service-test-kit';

export interface SessionParams {
  readonly permissions?: readonly string[];
  /** Sem ele, a sessão não tem workspace ativo. */
  readonly workspaceId?: string | null;
}

/** A sessão de quem usa o quadro, com as permissões e o workspace ativo pedidos. */
export function sessionWith(params: SessionParams = {}): Session {
  const permissions = params.permissions ?? ['boards:read', 'boards:create'];
  const workspaceId =
    params.workspaceId === undefined ? 'w-1' : params.workspaceId;
  const workspace = workspaceId
    ? { id: workspaceId, name: 'Operações', permissions }
    : undefined;
  return {
    status: 'ready',
    user: { displayName: 'Ana' },
    permissions: new Set(permissions),
    workspaces: workspace ? [workspace] : [],
    activeWorkspace: workspace,
    reload: () => undefined,
  };
}

export interface TreeParams {
  readonly service: FakeBoardService;
  readonly session?: Session;
  /** Sem ela, as pessoas do `access` do painel. */
  readonly withPeople?: boolean;
  /** A pessoa está na tela do quadro; fora dela, a tela continua viva em segundo plano. */
  readonly visible?: boolean;
}

export function workspaceTree(params: TreeParams): ReactElement {
  const { service, session = sessionWith(), withPeople = true } = params;
  const panelApi: PanelApi = {
    board: service.board,
    cards: service.cards,
    processes: fakeProcessApi(),
    bindings: fakeBindingApi(),
    tasks: fakeTaskApi(),
    runs: fakeRunApi(),
    connections: fakeConnectionApi(),
    automations: {} as AutomationApi,
    webhooks: {} as PanelApi['webhooks'],
    inboundIntegrations: {} as PanelApi['inboundIntegrations'],
    migrations: {} as PanelApi['migrations'],
    assistance: createFakeAssistanceApi(),
    explanations: {} as PanelApi['explanations'],
  };
  return (
    <SessionProvider value={session}>
      <PanelApiProvider value={panelApi}>
        <Activity mode={params.visible === false ? 'hidden' : 'visible'}>
          <BoardWorkspace people={withPeople ? service.people : undefined} />
        </Activity>
      </PanelApiProvider>
    </SessionProvider>
  );
}

export interface RenderWorkspaceParams {
  readonly service: FakeBoardService;
  readonly session?: Session;
}

export function renderWorkspace({
  service,
  session = sessionWith(),
}: RenderWorkspaceParams): RenderResult {
  return render(workspaceTree({ service, session }));
}

/** O quadro de Vendas: "A fazer" com dois cards e "Em andamento" cheia, com limite estrito de um card. */
export const SALES: BoardSeed = {
  id: 'b-1',
  name: 'Vendas',
  columns: [
    {
      id: 'c-1',
      name: 'A fazer',
      cards: [
        { id: 'x', title: 'Contrato' },
        { id: 'y', title: 'Proposta' },
      ],
    },
    {
      id: 'c-2',
      name: 'Em andamento',
      wip: { limit: 1, strict: true },
      cards: [{ id: 'z', title: 'Reunião' }],
    },
  ],
};
