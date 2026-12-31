import {
  act,
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from '@testing-library/react';

import { SessionProvider } from '@/core/session/session-context';
import {
  type ApiResult,
  failed,
  kindOfStatus,
  succeeded,
} from '@/shared/api/api-result';
import type { ExplanationApi } from '@/shared/api/explanation-api';
import type { PathExplanation as Explanation } from '@/shared/api/explanation-contract';
import { toPathExplanation } from '@/shared/api/explanation-readers';
import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import {
  TEST_WORKSPACE_ID,
  testSession,
} from '@/shared/process/process-providers-test-kit';

import { PathExplanation } from './path-explanation';

const PERMISSIONS = ['boards:read', 'processes:update', 'tasks:read'];
const RECORDED = 'Caminho registrado';
const MISSING = 'O que os registros não dizem';

const RULE = {
  mode: 'automatic',
  exits: [
    {
      id: 'alto',
      name: 'Alto',
      condition: 'etapas.pedido.valor > 1000',
      isDefault: false,
    },
    { id: 'normal', name: 'Demais', condition: null, isDefault: true },
  ],
} as const;

const DATUM = {
  step: 'pedido',
  key: 'valor',
  label: 'Valor',
  value: 1000,
  lastRecord: false,
};

const DECISION = {
  kind: 'decision',
  step: 'alcada',
  stepName: 'Alçada',
  rule: RULE,
  data: [DATUM],
  takenExits: ['normal'],
  references: [
    { kind: 'run', id: 'run-1' },
    { kind: 'version', id: '3' },
    { kind: 'event', id: 'e-7' },
  ],
} as const;

const EXPLANATION: Explanation = {
  cardId: 'c-1',
  runId: 'run-1',
  processId: 'p-1',
  processVersion: 3,
  generatedAt: '2026-12-31T12:00:00Z',
  statements: [DECISION],
  limitations: [
    {
      code: 'condition_not_recorded',
      text: 'Os registros guardam a saída, não a avaliação.',
      step: 'alcada',
    },
  ],
  linkedRuns: [],
  unreadable: [],
  actions: [{ kind: 'proposeAdjustment', processId: 'p-1', stepId: 'alcada' }],
};

interface Setup {
  readonly answer?: ApiResult<Explanation>;
  readonly enabled?: boolean;
  readonly permissions?: readonly string[];
  readonly runId?: string;
}

function setup({
  answer = succeeded(EXPLANATION),
  enabled = true,
  permissions = PERMISSIONS,
  runId = 'run-1',
}: Setup = {}) {
  const explain = vi.fn<ExplanationApi['explain']>(() =>
    Promise.resolve(answer),
  );
  const readSettings = vi.fn(() =>
    Promise.resolve(succeeded({ enabled, revision: 1 })),
  );
  const api = {
    explanations: { explain },
    assistance: { readSettings },
  } as unknown as PanelApi;
  render(
    <SessionProvider value={testSession(TEST_WORKSPACE_ID, permissions)}>
      <PanelApiProvider value={api}>
        <PathExplanation
          workspaceId={TEST_WORKSPACE_ID}
          cardId="c-1"
          runId={runId}
        />
      </PanelApiProvider>
    </SessionProvider>,
  );
  return { explain, readSettings };
}

function refusal(status: number, code: string, message?: string) {
  const failure = failed({
    kind: kindOfStatus(status),
    status,
    problem: { type: code, title: message ?? code, status },
  });
  return message === undefined
    ? failure
    : { ...failure, error: { ...failure.error, message } };
}

async function ask() {
  const button = await screen.findByRole('button', {
    name: 'Explicar caminho',
  });
  button.focus();
  await act(() => Promise.resolve(fireEvent.click(button)));
  return button;
}

async function region() {
  return screen.findByRole('region', { name: 'Explicação do caminho' });
}

async function statements() {
  const list = within(await region()).getByRole('list', { name: RECORDED });
  return within(list).getAllByRole('listitem');
}

function group(scope: HTMLElement, name: string) {
  return within(scope).getByRole('group', { name });
}

describe('PathExplanation: quando pode explicar', () => {
  it('só lê a explicação quando a pessoa pede', async () => {
    const { explain } = setup();
    await screen.findByRole('button', { name: 'Explicar caminho' });

    expect(explain).not.toHaveBeenCalled();
    await ask();
    expect(explain).toHaveBeenCalledWith({
      workspaceId: TEST_WORKSPACE_ID,
      cardId: 'c-1',
      runId: 'run-1',
    });
  });

  it('com a chave desligada, não oferece o botão nem lê nada', async () => {
    const { explain, readSettings } = setup({ enabled: false });
    await waitFor(() => expect(readSettings).toHaveBeenCalled());
    await act(() => Promise.resolve());

    expect(
      screen.queryByRole('button', { name: 'Explicar caminho' }),
    ).toBeNull();
    expect(explain).not.toHaveBeenCalled();
  });

  it('diz que está montando enquanto a resposta não chega', async () => {
    const { explain } = setup();
    explain.mockReturnValue(new Promise(() => undefined));

    await ask();

    expect(
      await screen.findByText('Montando a explicação do caminho…'),
    ).toBeTruthy();
  });

  it('anuncia que ficou pronta e deixa o foco onde a pessoa o pôs', async () => {
    setup();

    const button = await ask();
    await region();

    expect(screen.getByRole('status').textContent).toContain(
      'Explicação pronta.',
    );
    expect(document.activeElement).toBe(button);
  });

  it('sem execução, mostra o cartão e diz que ainda não há execução', async () => {
    const card = {
      kind: 'card',
      card: { columnId: 'col-1', typeId: 'bug' },
      references: [{ kind: 'card', id: 'c-1' }],
    } as const;
    setup({
      answer: succeeded({
        cardId: 'c-1',
        generatedAt: EXPLANATION.generatedAt,
        statements: [card],
        limitations: [],
        linkedRuns: [],
        unreadable: [],
        actions: [],
      }),
    });

    await ask();

    expect((await region()).textContent).toContain(
      'Este cartão ainda não tem execução.',
    );
    expect(await statements()).toHaveLength(1);
  });

  it.each([
    ['execution', 'A leitura da execução não se completou.', false],
    ['tasks', 'A leitura das tarefas não se completou.', true],
  ])(
    'com a fonte %s sem resposta e sem execução',
    async (source, text, noRun) => {
      const read = toPathExplanation({
        cardId: 'c-1',
        generatedAt: EXPLANATION.generatedAt,
        statements: [],
        limitations: [{ code: 'source_unavailable', text, source }],
        linkedRuns: [],
        unreadable: [],
        actions: [],
      });
      setup({ answer: succeeded(read as Explanation) });

      await ask();

      const shown = (await region()).textContent;
      expect(shown).toContain(text);
      expect(shown?.includes('Este cartão ainda não tem execução.')).toBe(
        noRun,
      );
    },
  );
});

describe('PathExplanation: falhas', () => {
  it.each([
    [
      refusal(403, 'forbidden', 'Você não pode ver este quadro.'),
      'Você não pode ver este quadro.',
      false,
    ],
    [
      refusal(503, 'board_unavailable'),
      'A explicação do caminho está indisponível agora.',
      true,
    ],
    [
      refusal(409, 'assistance_disabled'),
      'A operação assistida foi desligada neste espaço.',
      false,
    ],
    [refusal(500, 'internal'), 'Não foi possível explicar o caminho.', true],
  ] as const)('mostra o motivo da recusa %#', async (answer, text, retry) => {
    setup({ answer });

    await ask();

    expect((await screen.findByRole('alert')).textContent).toContain(text);
    const again = screen.queryByRole('button', { name: 'Tentar de novo' });
    expect(again !== null).toBe(retry);
  });

  it('tenta de novo e mostra a explicação', async () => {
    const { explain } = setup();
    explain.mockResolvedValueOnce(refusal(503, 'board_unavailable'));

    await ask();
    fireEvent.click(
      await screen.findByRole('button', { name: 'Tentar de novo' }),
    );

    expect((await region()).textContent).toContain('Alçada');
    expect(explain).toHaveBeenCalledTimes(2);
  });
});

describe('PathExplanation: o que foi registrado', () => {
  it('separa valor registrado, regra, saída tomada e referências', async () => {
    setup();

    await ask();
    const [decision] = (await statements()) as [HTMLElement];

    expect(group(decision, 'Valor registrado').textContent).toMatch(
      /Valor.*1\.?000/,
    );
    expect(group(decision, 'Regra da versão 3').textContent).toContain(
      'etapas.pedido.valor > 1000',
    );
    expect(group(decision, 'Saída tomada').textContent).toContain('Demais');
    const references = group(decision, 'Referências');
    expect(references.textContent).toContain('run-1');
    expect(references.textContent).toContain('e-7');
  });

  it('deixa a limitação numa lista própria, fora das afirmações', async () => {
    setup();

    await ask();

    const scope = within(await region());
    const missing = scope.getByRole('list', { name: MISSING });
    expect(missing.textContent).toContain('não a avaliação');
    expect(
      scope.getByRole('list', { name: RECORDED }).textContent,
    ).not.toContain('não a avaliação');
  });

  it('na etapa repetida, só a última passagem leva o dado, como último registro', async () => {
    const first = { ...DECISION, data: [] };
    const last = { ...DECISION, data: [{ ...DATUM, lastRecord: true }] };
    setup({
      answer: succeeded({ ...EXPLANATION, statements: [first, last] }),
    });

    await ask();
    const [earlier, latest] = (await statements()) as HTMLElement[];

    expect(
      within(earlier as HTMLElement).queryByRole('group', {
        name: 'Valor registrado',
      }),
    ).toBeNull();
    expect(
      group(latest as HTMLElement, 'Valor registrado').textContent,
    ).toContain('último registro');
  });

  it('diz o que não pôde ler e a permissão que falta', async () => {
    setup({
      answer: succeeded({
        ...EXPLANATION,
        unreadable: [{ source: 'tasks', permission: 'tasks:read' }],
      }),
    });

    await ask();

    expect((await region()).textContent).toMatch(/tarefas.*tasks:read/);
  });

  it('explica a execução filha pela ação dela', async () => {
    const { explain } = setup({
      answer: succeeded({
        ...EXPLANATION,
        linkedRuns: [{ kind: 'child', runId: 'run-2', step: 'sub' }],
        actions: [{ kind: 'explainRun', runId: 'run-2' }],
      }),
    });

    await ask();
    fireEvent.click(
      await screen.findByRole('button', { name: 'Explicar a execução filha' }),
    );

    await waitFor(() =>
      expect(explain).toHaveBeenLastCalledWith({
        workspaceId: TEST_WORKSPACE_ID,
        cardId: 'c-1',
        runId: 'run-2',
      }),
    );
  });
});

describe('PathExplanation: ações', () => {
  it('leva ao processo, no bloco e na versão explicados', async () => {
    setup();

    await ask();
    const link = await screen.findByRole('link', {
      name: 'Propor ajuste no processo',
    });

    const url = new URL(link.getAttribute('href') ?? '', 'http://painel');
    expect(url.pathname).toBe('/processos');
    expect(Object.fromEntries(url.searchParams)).toMatchObject({
      processo: 'p-1',
      etapa: 'alcada',
      ajuste: '1',
      versao: '3',
    });
  });

  it('não oferece o ajuste a quem não atualiza processo', async () => {
    setup({ permissions: ['boards:read'] });

    await ask();
    await region();

    expect(
      screen.queryByRole('link', { name: 'Propor ajuste no processo' }),
    ).toBeNull();
  });

  it('abre a caixa de tarefas pela ação da tarefa em espera', async () => {
    setup({
      answer: succeeded({
        ...EXPLANATION,
        actions: [{ kind: 'openTask', taskId: 't-1' }],
      }),
    });

    await ask();
    const link = await screen.findByRole('link', { name: 'Abrir a tarefa' });

    expect(link.getAttribute('href')).toContain('/processos/tarefas');
  });
});
