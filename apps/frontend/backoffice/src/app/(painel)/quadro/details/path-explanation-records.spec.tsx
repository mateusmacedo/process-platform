import { act, fireEvent, render, screen, within } from '@testing-library/react';

import { SessionProvider } from '@/core/session/session-context';
import { withAccessFailures } from '@/shared/api/access-failures';
import {
  type ApiResult,
  SESSION_EXPIRED_MESSAGE,
  succeeded,
} from '@/shared/api/api-result';
import { apiResponse, clientAnswering } from '@/shared/api/api-test-kit';
import { createExplanationApi } from '@/shared/api/explanation-api';
import type {
  PathExplanation as Explanation,
  ExplanationStatement,
} from '@/shared/api/explanation-contract';
import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import {
  TEST_WORKSPACE_ID,
  testSession,
} from '@/shared/process/process-providers-test-kit';
import {
  type DirectorySource,
  WorkspaceDirectoryProvider,
} from '@/shared/process/workspace-directory';

import type { BoardLane } from '../model/board';
import { PathExplanation } from './path-explanation';

const DIRECTORY: DirectorySource = {
  workspaceId: TEST_WORKSPACE_ID,
  reader: {
    workspace: async () =>
      succeeded({
        members: [
          { personId: 'p-ana', name: 'Ana' },
          { personId: 'p-bia', name: 'Bia' },
        ],
        roles: [{ id: 'r-fin', name: 'Financeiro' }],
        groups: [{ kind: 'group', id: 'g-dir', name: 'Diretoria' }],
      }),
  },
};

function explanationOf(statements: readonly ExplanationStatement[]) {
  const explanation: Explanation = {
    cardId: 'c-1',
    runId: 'run-1',
    generatedAt: '2026-12-31T12:00:00Z',
    statements,
    limitations: [],
    linkedRuns: [],
    unreadable: [],
    actions: [],
  };
  return succeeded(explanation);
}

interface Setup {
  readonly answer: ApiResult<Explanation>;
  readonly lanes?: readonly BoardLane[];
  readonly withDirectory?: boolean;
}

async function explain({ answer, lanes, withDirectory = true }: Setup) {
  const api = {
    explanations: { explain: () => Promise.resolve(answer) },
    assistance: {
      readSettings: () =>
        Promise.resolve(succeeded({ enabled: true, revision: 1 })),
    },
  } as unknown as PanelApi;
  const explanation = (
    <PathExplanation
      workspaceId={TEST_WORKSPACE_ID}
      cardId="c-1"
      lanes={lanes}
    />
  );
  render(
    <SessionProvider value={testSession(TEST_WORKSPACE_ID, ['boards:read'])}>
      <PanelApiProvider value={api}>
        {withDirectory ? (
          <WorkspaceDirectoryProvider source={DIRECTORY}>
            {explanation}
          </WorkspaceDirectoryProvider>
        ) : (
          explanation
        )}
      </PanelApiProvider>
    </SessionProvider>,
  );
  const button = await screen.findByRole('button', {
    name: 'Explicar caminho',
  });
  await act(() => Promise.resolve(fireEvent.click(button)));
}

async function recorded(
  statement: ExplanationStatement,
  setup?: Partial<Setup>,
) {
  await explain({ answer: explanationOf([statement]), ...setup });
  const list = await screen.findByRole('list', { name: 'Caminho registrado' });
  return within(list).getByRole('listitem');
}

const WAITING: ExplanationStatement = {
  kind: 'waiting',
  step: 'aprovar',
  waiting: {
    taskId: 't-1',
    eligible: true,
    candidates: [
      { kind: 'person', id: 'p-ana' },
      { kind: 'role', id: 'r-fin' },
      { kind: 'group', id: 'g-dir' },
      { kind: 'person', id: 'p-saiu' },
    ],
    claimedBy: 'p-bia',
  },
  references: [{ kind: 'task', id: 't-1' }],
};

describe('PathExplanation: etapa em espera', () => {
  it('diz que a pessoa pode responder e dá os nomes pelo diretório', async () => {
    const item = await recorded(WAITING);

    await screen.findByText('Assumida por Bia');
    expect(item.textContent).toContain('Em espera: aprovar');
    expect(item.textContent).toContain('Você pode responder hoje.');
    expect(item.textContent).toContain(
      'Registrados na abertura: Ana, Financeiro, Diretoria, p-saiu',
    );
  });

  it('sem diretório, mostra os ids e diz que a pessoa não pode responder', async () => {
    const item = await recorded(
      { ...WAITING, waiting: { ...WAITING.waiting, eligible: false } },
      { withDirectory: false },
    );

    expect(item.textContent).toContain('Você não pode responder hoje.');
    expect(item.textContent).toContain(
      'Registrados na abertura: p-ana, r-fin, g-dir, p-saiu',
    );
    expect(item.textContent).toContain('Assumida por p-bia');
  });

  it('sem o que o serviço não informou, não afirma nada sobre quem responde', async () => {
    const item = await recorded({ ...WAITING, waiting: { taskId: 't-1' } });

    expect(item.textContent).not.toContain('responder hoje');
    expect(item.textContent).not.toContain('Registrados na abertura');
    expect(item.textContent).not.toContain('Assumida por');
  });
});

describe('PathExplanation: regra, observação e encerramento', () => {
  it('na regra manual, diz que a escolha é de uma pessoa e marca a saída padrão', async () => {
    const item = await recorded({
      kind: 'decision',
      stepName: 'Triagem',
      rule: {
        mode: 'manual',
        exits: [
          { id: 'ok', name: 'Aprovar', condition: null, isDefault: true },
        ],
      },
      takenExits: ['ok', 'removida'],
      references: [],
    });

    const rule = within(item).getByRole('group', { name: 'Regra' });
    expect(rule.textContent).toContain('Escolha de uma pessoa.');
    expect(rule.textContent).toContain('Aprovar (saída padrão)');
    expect(
      within(item).getByRole('group', { name: 'Saída tomada' }).textContent,
    ).toContain('Aprovar, removida');
  });

  it('mostra a observação da etapa', async () => {
    const item = await recorded({
      kind: 'step_completed',
      stepName: 'Conferir',
      note: 'Faltava o anexo.',
      references: [],
    });

    expect(item.textContent).toContain('Etapa concluída: Conferir');
    expect(item.textContent).toContain('Observação: Faltava o anexo.');
  });

  it.each([
    ['completed', 'o processo chegou ao fim.'],
    ['cancelled', 'a execução foi cancelada.'],
    ['failed', 'a execução falhou.'],
    ['migrated', 'o cartão passou para outra versão do processo.'],
  ])(
    'mostra em português a causa do encerramento (%s)',
    async (cause, text) => {
      const item = await recorded({
        kind: 'closing',
        closingCause: cause,
        references: [],
      });

      expect(item.textContent).toContain('Execução encerrada');
      expect(item.textContent).toContain(`Causa: ${text}`);
    },
  );

  it('não mostra uma causa que o painel não conhece', async () => {
    const item = await recorded({
      kind: 'closing',
      closingCause: 'archived',
      references: [],
    });

    expect(item.textContent).not.toContain('archived');
  });
});

describe('PathExplanation: valores e cartão', () => {
  it.each([
    [undefined, 'sem valor'],
    [null, 'sem valor'],
    [true, 'sim'],
    [false, 'não'],
    ['urgente', 'urgente'],
    [['a', 'b'], '["a","b"]'],
  ] as const)('escreve o valor %j como %s', async (value, text) => {
    const item = await recorded({
      kind: 'step_completed',
      data: [{ step: 'pedido', key: 'campo', value, lastRecord: false }],
      references: [],
    });

    expect(
      within(item).getByRole('group', { name: 'Valor registrado' }).textContent,
    ).toContain(`campo: ${text}`);
  });

  const CARD: ExplanationStatement = {
    kind: 'card',
    card: { columnId: 'col-1', typeId: 'tarefa' },
    references: [],
  };

  it('dá o título da coluna que o quadro tem', async () => {
    const item = await recorded(CARD, {
      lanes: [{ id: 'col-1', title: 'Em análise', cards: [] }],
    });

    expect(item.textContent).toContain('Coluna Em análise, tipo tarefa');
  });

  it('sem a coluna no quadro, mostra o id dela', async () => {
    const item = await recorded(CARD, { lanes: [] });

    expect(item.textContent).toContain('Coluna col-1, tipo tarefa');
  });

  it('não cita o tipo do cartão que não tem um', async () => {
    const item = await recorded({ ...CARD, card: { columnId: 'col-1' } });

    expect(item.textContent).toContain('Coluna col-1');
    expect(item.textContent).not.toContain('tipo');
  });
});

describe('PathExplanation: recusas de acesso e de endereço', () => {
  async function alertOf(status: number, code: string) {
    const { client } = clientAnswering(() =>
      apiResponse({ status, body: { error: { code, message: code } } }),
    );
    const api = createExplanationApi(withAccessFailures(client));
    const answer = await api.explain({
      workspaceId: TEST_WORKSPACE_ID,
      cardId: 'c-1',
    });
    await explain({ answer });
    return {
      alert: await screen.findByRole('alert'),
      message: answer.ok ? '' : answer.error.message,
    };
  }

  it('no 401, diz que a sessão expirou', async () => {
    const { alert } = await alertOf(401, 'unauthenticated');

    expect(alert.textContent).toContain(SESSION_EXPIRED_MESSAGE);
  });

  it('no 404, diz que não foi possível explicar e deixa tentar de novo', async () => {
    const { alert } = await alertOf(404, 'not_found');

    expect(alert.textContent).toContain('Não foi possível explicar o caminho.');
    expect(screen.getByRole('button', { name: 'Tentar de novo' })).toBeTruthy();
  });

  it('com o acesso indisponível, mostra a mensagem dele com o botão', async () => {
    const { alert, message } = await alertOf(503, 'access_unavailable');

    expect(message).toContain('conferir suas permissões');
    expect(alert.textContent).toContain(message);
    expect(alert.textContent).not.toContain(
      'A explicação do caminho está indisponível agora.',
    );
    expect(screen.getByRole('button', { name: 'Tentar de novo' })).toBeTruthy();
  });
});
