import {
  type RenderHookResult,
  renderHook,
  waitFor,
} from '@testing-library/react';

import {
  createFakeBoardService,
  type FakeBoardService,
} from './store/board-service-test-kit';
import { createCommandWorkspaceStore } from './store/command-workspace-store';
import type { WorkspaceCommandStore } from './store/workspace-store';
import { useServiceWorkspace } from './use-service-workspace';
import type { WorkspaceState } from './workspace-state';

export interface SetupParams {
  readonly requested?: string | null;
  readonly seed?: (service: FakeBoardService) => void;
}

/** O hook da lista de quadros montado, o serviço simulado e a porta dos quadros sobre ele. */
export interface WorkspaceSetup
  extends RenderHookResult<WorkspaceState, unknown> {
  readonly service: FakeBoardService;
  readonly store: WorkspaceCommandStore;
}

/** O espaço com os quadros Vendas e Compras. */
export function withTwoBoards(service: FakeBoardService): void {
  service.seed({ id: 'b-1', name: 'Vendas' });
  service.seed({ id: 'b-2', name: 'Compras' });
}

/** Monta o hook sobre o serviço simulado semeado; sem semente, com Vendas e Compras. */
export function setupWorkspace(params: SetupParams = {}): WorkspaceSetup {
  const service = createFakeBoardService();
  (params.seed ?? withTwoBoards)(service);
  const store = createCommandWorkspaceStore({
    api: service,
    workspaceId: 'w-1',
  });
  const hook = renderHook(() =>
    useServiceWorkspace({
      store,
      readRequestedId: () => params.requested ?? null,
    }),
  );
  return { service, store, ...hook };
}

export type WorkspaceResult = WorkspaceSetup['result'];

/** Espera a primeira leitura da lista de quadros terminar, com a lista ou com a falha. */
export async function listRead(result: WorkspaceResult): Promise<void> {
  await waitFor(() => expect(result.current.phase.kind).not.toBe('loading'));
}

/** O hook montado, com a primeira leitura da lista já terminada. */
export async function opened(
  params: SetupParams = {},
): Promise<WorkspaceSetup> {
  const view = setupWorkspace(params);
  await listRead(view.result);
  return view;
}
