import { fireEvent, render, screen } from '@testing-library/react';

import { SessionProvider } from '@/core/session/session-context';
import { succeeded } from '@/shared/api/api-result';
import { createFakeAssistanceApi } from '@/shared/api/assistance-api-fake';
import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import { fakeTask, fakeTaskApi } from '@/shared/api/task-api-fake';
import type { TaskData } from '@/shared/api/task-contract';

import { testSession } from './process-providers-test-kit';
import { TaskDecisionDialog } from './task-decision-dialog';

const TASK = fakeTask({
  taskId: 'run-1.a-1',
  stepName: 'Justificar compra',
  fields: [{ id: 'f-1', label: 'Motivo', type: 'long-text', required: false }],
});

const PERMISSIONS = ['tasks:read', 'tasks:complete'];
const SESSION_ROUTE = '/auth/session';
const CONCLUDE = 'Concluir etapa';
const TYPED = 'Escrito por mim.';
const SUGGESTED = 'Comprar notebook.';
const SLOW = { timeout: 3000 };

interface Allowed {
  readonly active: readonly string[];
  readonly other: readonly string[];
}

const ALL_ALLOWED: Allowed = { active: PERMISSIONS, other: PERMISSIONS };

const CHANGES: ReadonlyArray<readonly [string, Partial<TaskData>]> = [
  ['a tarefa saiu de aberta', { state: 'closed' }],
  ['a pessoa deixou de responder por ela', { eligible: false }],
  [
    'outra pessoa a assumiu',
    { claim: { personId: 'p-2', claimedAt: '2026-12-30T10:00:00Z' } },
  ],
  ['o prazo venceu', { dueAt: '2020-01-01T00:00:00Z' }],
  ['o campo saiu da tarefa', { fields: [] }],
];

/** A sessão que o BFF devolve na releitura, com o espaço ativo (`w-1`) e outro. */
function stubSessionRead(allowed: Allowed) {
  const read = vi.fn(async (input: RequestInfo | URL) => {
    const body = String(input).endsWith(SESSION_ROUTE)
      ? {
          user: { displayName: 'Ana', personId: 'p-1' },
          platformAdmin: false,
          workspaces: [
            { id: 'w-1', name: 'Operações', permissions: allowed.active },
            { id: 'w-2', name: 'Financeiro', permissions: allowed.other },
          ],
        }
      : {};
    return new Response(JSON.stringify(body), {
      status: 200,
      headers: { 'content-type': 'application/json' },
    });
  });
  vi.stubGlobal('fetch', read);
  return read;
}

function sessionReads(read: ReturnType<typeof stubSessionRead>): number {
  return read.mock.calls.filter(([input]) =>
    String(input).endsWith(SESSION_ROUTE),
  ).length;
}

interface Setup {
  readonly enabled?: boolean;
  readonly allowed?: Allowed;
}

async function open(setup: Setup = {}) {
  const sessionRead = stubSessionRead(setup.allowed ?? ALL_ALLOWED);
  const fakeTasks = fakeTaskApi([TASK]);
  let current: TaskData = TASK;
  const viewTask = vi.fn(async () => succeeded(current));
  const tasks = { ...fakeTasks, viewTask };

  const fake = createFakeAssistanceApi();
  if (setup.enabled ?? true) {
    fake.enable('w-1');
  }
  const resolveSuggestion = vi.fn(fake.resolveSuggestion);
  const requestSuggestion: typeof fake.requestSuggestion = async (creation) => {
    const result = await fake.requestSuggestion(creation);
    if (result.ok) {
      const { id } = result.value;
      fake.addPart(id, {
        kind: 'explanation',
        explained: true,
        content: {
          operations: [],
          openQuestions: [],
          examples: [],
          explanation: {
            text: '',
            references: [],
            limitations: [],
            fieldSuggestion: { fieldId: 'f-1', value: SUGGESTED },
          },
        },
      });
      fake.finish(id, { status: 'ready' });
    }
    return result;
  };
  const assistance = {
    ...fake,
    resolveSuggestion,
    requestSuggestion,
  };

  const session = testSession('w-1', PERMISSIONS);
  render(
    <SessionProvider
      value={{ ...session, user: { displayName: 'Ana', personId: 'p-1' } }}
    >
      <PanelApiProvider value={{ tasks, assistance } as unknown as PanelApi}>
        <TaskDecisionDialog
          task={TASK}
          workspaceId="w-1"
          onClose={vi.fn()}
          onDecided={vi.fn()}
        />
      </PanelApiProvider>
    </SessionProvider>,
  );
  await screen.findByRole('dialog');
  return {
    fake,
    fakeTasks,
    viewTask,
    sessionRead,
    resolveSuggestion,
    changeTask: (change: Partial<TaskData>) => {
      current = { ...TASK, ...change };
    },
  };
}

function field(): HTMLTextAreaElement {
  return screen.getByLabelText('Motivo') as HTMLTextAreaElement;
}

async function press(name: string): Promise<void> {
  fireEvent.click(await screen.findByRole('button', { name }, SLOW));
}

async function type(): Promise<void> {
  fireEvent.change(field(), { target: { value: TYPED } });
}

async function suggest(): Promise<void> {
  await press('Ajudar a preencher: Motivo');
  await press('Gerar sugestão');
  await screen.findByRole('button', { name: 'Inserir no formulário' }, SLOW);
}

afterEach(() => {
  vi.unstubAllGlobals();
});

describe('inserir a sugestão: releitura da tarefa', () => {
  it.each(CHANGES)(
    'não insere quando %s, diz o motivo e registra obsoleta',
    async (_name, change) => {
      const api = await open();
      await suggest();
      api.changeTask(change);

      await press('Inserir no formulário');

      await screen.findByRole('alert', {}, SLOW);
      expect(field().value).toBe('');
      await vi.waitFor(() =>
        expect(api.resolveSuggestion.mock.calls[0]?.[0].body).toEqual({
          resolution: 'obsolete',
        }),
      );
    },
  );

  it('não insere quando a chave foi desligada, e diz que está desligada', async () => {
    const api = await open();
    await suggest();
    await api.fake.changeSettings({
      workspaceId: 'w-1',
      enabled: false,
      provider: 'anthropic',
      revision: 1,
      idempotencyKey: 'k-off',
    });

    await press('Inserir no formulário');

    const alert = await screen.findByRole('alert', {}, SLOW);
    expect(alert.textContent).toContain('desligada');
    expect(field().value).toBe('');
  });
});

describe('concluir: releitura com a assistência ligada', () => {
  it.each(CHANGES)(
    'não envia quando %s e mantém o que foi digitado',
    async (_name, change) => {
      const api = await open();
      await screen.findByRole('button', { name: /Ajudar a preencher/ });
      await type();
      api.changeTask(change);

      await press(CONCLUDE);

      await screen.findByRole('alert', {}, SLOW);
      expect(api.fakeTasks.decisions).toHaveLength(0);
      if (change.fields === undefined) {
        expect(field().value).toBe(TYPED);
      }
    },
  );

  it('não envia quando a permissão de concluir caiu no espaço ativo', async () => {
    const api = await open({
      allowed: { active: ['tasks:read'], other: PERMISSIONS },
    });
    await screen.findByRole('button', { name: /Ajudar a preencher/ });
    await type();

    await press(CONCLUDE);

    await screen.findByRole('alert', {}, SLOW);
    expect(api.fakeTasks.decisions).toHaveLength(0);
    expect(field().value).toBe(TYPED);
    expect(sessionReads(api.sessionRead)).toBe(1);
  });

  it('relê a sessão e a tarefa e envia quando nada mudou, mesmo que a permissão caia em outro espaço', async () => {
    const api = await open({
      allowed: { active: PERMISSIONS, other: ['tasks:read'] },
    });
    await screen.findByRole('button', { name: /Ajudar a preencher/ });
    await type();
    const before = api.viewTask.mock.calls.length;

    await press(CONCLUDE);

    await vi.waitFor(() => expect(api.fakeTasks.decisions).toHaveLength(1));
    expect(sessionReads(api.sessionRead)).toBe(1);
    expect(api.viewTask.mock.calls).toHaveLength(before + 1);
  });

  it('com a assistência desligada, envia como hoje, sem releitura', async () => {
    const api = await open({ enabled: false });
    await vi.waitFor(() => expect(api.viewTask).toHaveBeenCalled());
    await type();
    const before = api.viewTask.mock.calls.length;

    await press(CONCLUDE);

    await vi.waitFor(() => expect(api.fakeTasks.decisions).toHaveLength(1));
    expect(api.viewTask.mock.calls).toHaveLength(before);
    expect(sessionReads(api.sessionRead)).toBe(0);
  });
});
