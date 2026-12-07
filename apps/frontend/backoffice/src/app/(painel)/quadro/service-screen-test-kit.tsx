import {
  act,
  fireEvent,
  type RenderResult,
  render,
  screen,
} from '@testing-library/react';

import type { Session } from '@/core/session/session';
import { SessionProvider } from '@/core/session/session-context';
import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';

import { BoardWorkspace } from './board-workspace';
import {
  type BoardSeed,
  CURRENT_PERSON_ID,
  createFakeBoardService,
  type FakeBoardService,
} from './store/board-service-test-kit';

export const WORKSPACE_ID = 'w-1';

/** A sessão de quem usa o quadro no workspace ativo, como a pessoa do serviço simulado. */
export function serviceSession(): Session {
  const permissions = ['boards:read', 'boards:create', 'boards:update'];
  const workspace = { id: WORKSPACE_ID, name: 'Operações', permissions };
  return {
    status: 'ready',
    user: { displayName: 'Ana', personId: CURRENT_PERSON_ID },
    permissions: new Set(permissions),
    workspaces: [workspace],
    activeWorkspace: workspace,
    reload: () => undefined,
  };
}

/** O serviço simulado com os quadros semeados, na ordem dada. */
export function serviceWith(...boards: readonly BoardSeed[]): FakeBoardService {
  const service = createFakeBoardService();
  for (const board of boards) {
    service.seed(board);
  }
  return service;
}

export interface ServiceWorkspaceOptions {
  /** O catálogo de processos; sem ele, a tela não lê processos. */
  readonly processDefinitions?: PanelApi['processDefinitions'];
  /** Sem ela, a sessão de quem usa o quadro no workspace ativo. */
  readonly session?: Session;
}

/** A tela dos quadros com a API ligada, sobre o serviço simulado. */
export function renderServiceWorkspace(
  service: FakeBoardService,
  options: ServiceWorkspaceOptions = {},
): RenderResult {
  const panelApi: PanelApi = {
    board: service.board,
    cards: service.cards,
    processDefinitions:
      options.processDefinitions ?? ({} as PanelApi['processDefinitions']),
  };
  return render(
    <SessionProvider value={options.session ?? serviceSession()}>
      <PanelApiProvider value={panelApi}>
        <BoardWorkspace people={service.people} />
      </PanelApiProvider>
    </SessionProvider>,
  );
}

/** Deixa o React aplicar o que as respostas do serviço simulado mudaram. */
export async function settle(): Promise<void> {
  for (let round = 0; round < 8; round += 1) {
    await act(() => Promise.resolve());
  }
}

/** Abre o painel de detalhes do card pelo título e espera as leituras dele. */
export async function openServiceCard(title: string): Promise<HTMLElement> {
  fireEvent.click(screen.getByRole('button', { name: title }));
  await settle();
  return screen.getByRole('dialog', { name: 'Detalhes do card' });
}
