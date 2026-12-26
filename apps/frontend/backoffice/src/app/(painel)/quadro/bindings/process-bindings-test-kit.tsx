import { render } from '@testing-library/react';
import { SessionProvider } from '@/core/session/session-context';
import type { AutomationApi } from '@/shared/api/automation-api';
import {
  type FakeBindingApi,
  fakeBindingApi,
} from '@/shared/api/binding-api-fake';
import type { BindingData } from '@/shared/api/binding-contract';
import type { BoardApi } from '@/shared/api/board-api';
import type { CardApi } from '@/shared/api/card-api';
import type { ConnectionApi } from '@/shared/api/connection-api';
import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import {
  type FakeProcessApi,
  type FakeProcessSeed,
  fakeProcessApi,
} from '@/shared/api/process-api-fake';
import type { RunApi } from '@/shared/api/run-api';
import type { TaskApi } from '@/shared/api/task-api';
import { testSession } from '@/shared/process/process-providers-test-kit';

import type { BoardNames } from './binding-text';
import { ProcessBindingsField } from './process-bindings-field';

export const NAMES: BoardNames = {
  lanes: [
    { id: 'todo', title: 'A fazer', cards: [] },
    { id: 'doing', title: 'Em andamento', cards: [] },
    { id: 'done', title: 'Concluído', cards: [] },
  ],
  cardTypes: [{ id: 'type-1', name: 'Contrato', color: 'info' }],
};

const WITH_MILESTONE = {
  version: 2,
  graph: { nodes: [{ id: 'a', data: { milestone: 'Em análise' } }] },
};

export const CONTRACTS: FakeProcessSeed = {
  id: 'p-1',
  name: 'Revisão de contrato',
  versions: [{ document: WITH_MILESTONE }, { document: WITH_MILESTONE }],
};

export interface RenderParams {
  readonly processes?: readonly FakeProcessSeed[];
  readonly bindings?: readonly BindingData[];
}

export interface Rendered {
  readonly processes: FakeProcessApi;
  readonly bindings: FakeBindingApi;
}

/** Monta a seção "Processos vinculados" com os falsos do `process` e dos vínculos, na sessão de teste. */
export function renderField(params: RenderParams = {}): Rendered {
  const processes = fakeProcessApi(params.processes ?? [CONTRACTS]);
  const bindings = fakeBindingApi(params.bindings);
  const api: PanelApi = {
    board: {} as BoardApi,
    cards: {} as CardApi,
    processes,
    bindings,
    tasks: {} as TaskApi,
    runs: {} as RunApi,
    connections: {} as ConnectionApi,
    automations: {} as AutomationApi,
    webhooks: {} as PanelApi['webhooks'],
    inboundIntegrations: {} as PanelApi['inboundIntegrations'],
    migrations: {} as PanelApi['migrations'],
  };
  render(
    <SessionProvider value={testSession()}>
      <PanelApiProvider value={api}>
        <ProcessBindingsField boardId="b-1" names={NAMES} doneLaneId="done" />
      </PanelApiProvider>
    </SessionProvider>,
  );
  return { processes, bindings };
}

export function inUse(overrides: Partial<BindingData> = {}): BindingData {
  return {
    bindingKey: 'revisao-de-contrato',
    version: 1,
    trigger: {
      kind: 'column',
      columnId: 'todo',
      cardTypeMatch: 'any',
      cardTypeId: null,
    },
    processId: 'p-1',
    processVersion: 1,
    milestones: [],
    guardedColumnIds: [],
    manualColumnChangesDuringRun: 'allowed',
    onAutomatedMoveAtCapacity: 'exceed',
    activatedBy: 'person-1',
    activatedAt: '2026-12-10T12:00:00Z',
    ...overrides,
  };
}
