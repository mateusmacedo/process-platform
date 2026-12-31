import { render } from '@testing-library/react';
import { SessionProvider } from '@/core/session/session-context';
import { SwitchGuardProvider } from '@/core/session/switch-guards';
import type { AutomationApi } from '@/shared/api/automation-api';
import {
  type FakeBindingApi,
  fakeBindingApi,
} from '@/shared/api/binding-api-fake';
import type { BindingData } from '@/shared/api/binding-contract';
import type { BoardApi } from '@/shared/api/board-api';
import type { BindingStarts } from '@/shared/api/board-starts-contract';
import type { CardApi } from '@/shared/api/card-api';
import type { ConnectionApi } from '@/shared/api/connection-api';
import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import {
  type FakeProcessApi,
  type FakeProcessSeed,
  fakeProcessApi,
} from '@/shared/api/process-api-fake';
import { type FakeRunApi, fakeRunApi } from '@/shared/api/run-api-fake';
import type { TaskApi } from '@/shared/api/task-api';
import {
  PROCESS_PERMISSION_NAMES,
  TEST_WORKSPACE_ID,
  testSession,
} from '@/shared/process/process-providers-test-kit';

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

const PERMISSIONS = [...PROCESS_PERMISSION_NAMES, 'executions:read'];

export interface RenderParams {
  readonly processes?: readonly FakeProcessSeed[];
  readonly bindings?: readonly BindingData[];
  /** O que o serviço de execuções tem inscrito para os vínculos por evento. */
  readonly starts?: readonly BindingStarts[];
  /** Prepara o falso das execuções antes de a tela ler. */
  readonly prepareRuns?: (runs: FakeRunApi) => void;
  /** As permissões da pessoa; por padrão, as de processo e a de ver execuções. */
  readonly permissions?: readonly string[];
}

export interface Rendered {
  readonly processes: FakeProcessApi;
  readonly bindings: FakeBindingApi;
  readonly runs: FakeRunApi;
}

/** Monta a seção "Processos vinculados" com os falsos do `process` e dos vínculos, na sessão de teste. */
export function renderField(params: RenderParams = {}): Rendered {
  const processes = fakeProcessApi(params.processes ?? [CONTRACTS]);
  const bindings = fakeBindingApi(params.bindings);
  const runs = fakeRunApi();
  runs.setBoardStarts(params.starts ?? []);
  params.prepareRuns?.(runs);
  const api: PanelApi = {
    board: {} as BoardApi,
    cards: {} as CardApi,
    processes,
    bindings,
    tasks: {} as TaskApi,
    runs,
    connections: {} as ConnectionApi,
    automations: {} as AutomationApi,
    webhooks: {} as PanelApi['webhooks'],
    inboundIntegrations: {} as PanelApi['inboundIntegrations'],
    migrations: {} as PanelApi['migrations'],
    assistance: {} as PanelApi['assistance'],
    explanations: {} as PanelApi['explanations'],
  };
  render(
    <SessionProvider
      value={testSession(TEST_WORKSPACE_ID, params.permissions ?? PERMISSIONS)}
    >
      <SwitchGuardProvider>
        <PanelApiProvider value={api}>
          <ProcessBindingsField boardId="b-1" names={NAMES} doneLaneId="done" />
        </PanelApiProvider>
      </SwitchGuardProvider>
    </SessionProvider>,
  );
  return { processes, bindings, runs };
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
