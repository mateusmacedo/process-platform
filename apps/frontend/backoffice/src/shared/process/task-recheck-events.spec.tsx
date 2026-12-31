import { act, renderHook, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';

import { SessionProvider } from '@/core/session/session-context';
import { failed, kindOfStatus, succeeded } from '@/shared/api/api-result';
import { createFakeAssistanceApi } from '@/shared/api/assistance-api-fake';
import { activateReporter } from '@/shared/api/client-events';
import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import { fakeTask } from '@/shared/api/task-api-fake';
import type { TaskData } from '@/shared/api/task-contract';

import { testSession } from './process-providers-test-kit';
import { useTaskRecheck } from './use-task-recheck';

const TASK = fakeTask({
  taskId: 'run-1.a-1',
  stepName: 'Justificar compra',
  fields: [{ id: 'f-1', label: 'Motivo', type: 'long-text', required: false }],
});

const PERMISSIONS = ['tasks:read', 'tasks:complete'];
const ROUTE = '/processos/tarefas';
const BROKEN = failed({ kind: kindOfStatus(500), status: 500 });
const CONTENT = ['run-1', 'card-1', 'f-1', 'Motivo', 'Justificar', 'w-1'];

interface Setup {
  readonly enabled?: boolean;
  readonly settingsFail?: boolean;
  readonly task?: Partial<TaskData>;
  readonly taskFails?: boolean;
  readonly sessionStatus?: number;
  readonly permissions?: readonly string[];
}

const report = vi.fn();
let deactivate = () => {};

beforeEach(() => {
  report.mockReset();
  deactivate = activateReporter({
    report,
    screenRoute: () => ROUTE,
    leave: vi.fn(),
    stop: vi.fn(),
  });
});

afterEach(() => {
  deactivate();
  vi.unstubAllGlobals();
});

function stubSessionRead(setup: Setup) {
  const permissions = setup.permissions ?? PERMISSIONS;
  const body = {
    user: { displayName: 'Ana', personId: 'p-1' },
    platformAdmin: false,
    workspaces: [{ id: 'w-1', name: 'Operações', permissions }],
  };
  vi.stubGlobal(
    'fetch',
    vi.fn(
      async () =>
        new Response(JSON.stringify(body), {
          status: setup.sessionStatus ?? 200,
          headers: { 'content-type': 'application/json' },
        }),
    ),
  );
}

function panelApiOf(setup: Setup): PanelApi {
  const fake = createFakeAssistanceApi();
  if (setup.enabled ?? true) {
    fake.enable('w-1');
  }
  const assistance = setup.settingsFail
    ? { ...fake, readSettings: async () => BROKEN }
    : fake;
  const viewTask = async () =>
    setup.taskFails ? BROKEN : succeeded({ ...TASK, ...setup.task });
  return { tasks: { viewTask }, assistance } as unknown as PanelApi;
}

interface WrapperProps {
  readonly children: ReactNode;
}

interface ProvidersParams {
  readonly api: PanelApi;
}

function providersOf({ api }: ProvidersParams) {
  const session = testSession('w-1', PERMISSIONS);
  const value = { ...session, user: { displayName: 'Ana', personId: 'p-1' } };
  return ({ children }: WrapperProps) => (
    <SessionProvider value={value}>
      <PanelApiProvider value={api}>{children}</PanelApiProvider>
    </SessionProvider>
  );
}

function renderRecheck(setup: Setup = {}) {
  stubSessionRead(setup);
  const wrapper = providersOf({ api: panelApiOf(setup) });
  return renderHook(() => useTaskRecheck({ task: TASK, workspaceId: 'w-1' }), {
    wrapper,
  });
}

async function insert(setup: Setup): Promise<void> {
  const { result } = renderRecheck(setup);
  await act(async () => {
    await result.current.beforeInsert('f-1');
  });
}

async function conclude(setup: Setup): Promise<void> {
  const { result } = renderRecheck(setup);
  await waitFor(() => expect(result.current.assisted).toBe(true));
  await act(async () => {
    await result.current.beforeConclude();
  });
}

function blocked(stage: string, reason: string) {
  return { kind: 'recheck_blocked', route: ROUTE, stage, reason };
}

const AT_INSERT: ReadonlyArray<readonly [string, string, Setup]> = [
  ['a assistência desligada', 'assistance_disabled', { enabled: false }],
  ['a tarefa mudada', 'task_changed', { task: { state: 'closed' } }],
  ['a leitura da chave sem resposta', 'read_failed', { settingsFail: true }],
  ['a leitura da tarefa sem resposta', 'read_failed', { taskFails: true }],
];

const AT_COMPLETE: ReadonlyArray<readonly [string, string, Setup]> = [
  ['a permissão perdida', 'permission_lost', { permissions: ['tasks:read'] }],
  ['a tarefa mudada', 'task_changed', { task: { eligible: false } }],
  ['a sessão sem resposta', 'session_unavailable', { sessionStatus: 500 }],
  ['a leitura da tarefa sem resposta', 'read_failed', { taskFails: true }],
];

describe('aviso de releitura barrada antes de inserir', () => {
  it.each(AT_INSERT)('avisa %s', async (_name, reason, setup) => {
    await insert(setup);

    expect(report.mock.calls).toEqual([[blocked('insert', reason)]]);
  });

  it('não avisa quando a releitura passa', async () => {
    await insert({});

    expect(report).not.toHaveBeenCalled();
  });
});

describe('aviso de releitura barrada antes de concluir', () => {
  it.each(AT_COMPLETE)('avisa %s', async (_name, reason, setup) => {
    await conclude(setup);

    expect(report.mock.calls).toEqual([[blocked('complete', reason)]]);
  });

  it('não avisa quando a releitura passa', async () => {
    await conclude({});

    expect(report).not.toHaveBeenCalled();
  });

  it('não avisa com a assistência desligada, que não relê nada', async () => {
    const { result } = renderRecheck({ enabled: false });

    await act(async () => {
      await result.current.beforeConclude();
    });

    expect(report).not.toHaveBeenCalled();
  });
});

describe('o que o aviso leva', () => {
  it('só o tipo, a rota, a etapa e o motivo, sem nada da tarefa', async () => {
    await insert({ task: { state: 'closed' } });

    const event = report.mock.calls[0]?.[0] ?? {};
    expect(Object.keys(event).sort()).toEqual([
      'kind',
      'reason',
      'route',
      'stage',
    ]);
    for (const content of CONTENT) {
      expect(JSON.stringify(event)).not.toContain(content);
    }
  });
});
