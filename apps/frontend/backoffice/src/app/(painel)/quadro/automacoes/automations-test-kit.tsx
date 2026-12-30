import { type RenderResult, render } from '@testing-library/react';

import { SessionProvider } from '@/core/session/session-context';
import { SwitchGuardProvider } from '@/core/session/switch-guards';
import type { AccessApi } from '@/shared/api/access-api';
import { failed, succeeded } from '@/shared/api/api-result';
import {
  type FakeAutomationApi,
  fakeAutomationApi,
} from '@/shared/api/automation-api-fake';
import { fakeBindingApi } from '@/shared/api/binding-api-fake';
import type { BoardDetails } from '@/shared/api/board-contract';
import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import {
  TEST_WORKSPACE_ID,
  testSession,
} from '@/shared/process/process-providers-test-kit';
import { ToastProvider } from '@/shared/ui/toast';
import { AutomationsContent } from './automations-content';

export const TEST_BOARD_ID = 'board-1';

/** O quadro de exemplo com duas colunas e uma etiqueta, como a tela o lê. */
export function fakeBoardDetails(): BoardDetails {
  const column = {
    wip: null,
    hidden: false,
    locked: false,
    cardCount: 0,
    revision: 1,
  };
  return {
    id: TEST_BOARD_ID,
    name: 'Compras',
    codePrefix: 'CP',
    rules: [],
    doneColumnId: 'col-2',
    labels: [{ id: 'lab-1', name: 'Urgente', color: 'danger' }],
    cardCount: 0,
    revision: 1,
    columns: [
      { id: 'col-1', name: 'A fazer', ...column },
      { id: 'col-2', name: 'Concluído', ...column },
    ],
    cardTypes: [
      {
        id: 'tipo-pedido',
        name: 'Pedido',
        color: 'info',
        fields: { properties: { prazo: { type: 'number', title: 'Prazo' } } },
        cardCount: 0,
        revision: 1,
      },
    ],
  };
}

export const TEST_PERSON = {
  id: 'pessoa-1',
  name: 'Ana Souza',
  email: 'ana@exemplo.com',
  active: true,
};

/** O seletor de pessoas: a busca devolve a pessoa de teste. */
export function fakeAccess(): AccessApi {
  return {
    searchPeople: () =>
      Promise.resolve(succeeded({ items: [TEST_PERSON], nextCursor: null })),
  } as unknown as AccessApi;
}

export interface RenderAutomationsParams {
  /** O serviço simulado das automações; sem ele, o falso padrão com uma automação. */
  readonly automations?: FakeAutomationApi;
  /** Quem tem `boards:update`; por padrão, sim. */
  readonly canEdit?: boolean;
  /** O quadro devolvido pela leitura; por padrão, `fakeBoardDetails()`. */
  readonly board?: BoardDetails;
  /** Quando verdadeiro, a leitura do quadro falha com `500`. */
  readonly boardFails?: boolean;
}

export interface AutomationsView extends RenderResult {
  readonly automations: FakeAutomationApi;
}

/**
 * A lista de automações do quadro com a sessão, a API simulada e os avisos do painel. O quadro lido pelo teste é o
 * `fakeBoardDetails()`, com colunas e etiqueta, e as automações vêm do falso.
 */
export function renderAutomations(
  params: RenderAutomationsParams = {},
): AutomationsView {
  const {
    canEdit = true,
    board = fakeBoardDetails(),
    boardFails = false,
  } = params;
  const automations = params.automations ?? fakeAutomationApi();
  const permissions = canEdit
    ? ['boards:read', 'boards:update']
    : ['boards:read'];
  const viewBoard = () =>
    Promise.resolve(
      boardFails ? failed({ kind: 'server', status: 500 }) : succeeded(board),
    );
  const api = {
    bindings: fakeBindingApi(),
    board: { viewBoard },
    automations,
  } as unknown as PanelApi;
  const access = fakeAccess();
  const view = render(
    <SessionProvider value={testSession(TEST_WORKSPACE_ID, permissions)}>
      <PanelApiProvider value={api}>
        <ToastProvider>
          <SwitchGuardProvider>
            <AutomationsContent
              access={access}
              boardId={TEST_BOARD_ID}
              canEdit={canEdit}
              workspaceId={TEST_WORKSPACE_ID}
            />
          </SwitchGuardProvider>
        </ToastProvider>
      </PanelApiProvider>
    </SessionProvider>,
  );
  return { ...view, automations };
}
