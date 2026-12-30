import { fireEvent, screen, within } from '@testing-library/react';

import {
  ASKS_ONLY_AFTER,
  askingAroundFilling,
} from '@/core/session/leaving-test-kit';
import { succeeded } from '@/shared/api/api-result';
import { fakeAdHocActivation } from '@/shared/api/run-ad-hoc-fake';
import { fakeRun, fakeRunApi } from '@/shared/api/run-api-fake';
import { fakePending, runRefusal } from '@/shared/api/run-api-fake-rules';
import type { RunData } from '@/shared/api/run-contract';
import { TEST_WORKSPACE_ID } from '@/shared/process/process-providers-test-kit';
import type { WorkspaceDetailsReader } from '@/shared/process/workspace-directory';

import { AdHocActivities } from './ad-hoc-activities';
import { renderRunScreen } from './run-screen-test-kit';

const ADD = { name: 'Adicionar atividade avulsa' };
const CANCEL = { name: 'Cancelar a atividade Ligar para o fornecedor' };
const PEOPLE: WorkspaceDetailsReader = {
  workspace: async () =>
    succeeded({
      roles: [{ id: 'r-buyer', name: 'Comprador' }],
      groups: [{ id: 'g-1', name: 'Compras', kind: 'group' }],
      members: [{ personId: 'person-2', name: 'Bruno' }],
    }),
};

const withAdHoc = (overrides: Partial<RunData> = {}) =>
  fakeRun({
    activations: [fakeAdHocActivation({ dueAt: '2026-12-28T21:00:00Z' })],
    ...overrides,
  });

function renderActivities(run: RunData, canManage = true) {
  const runs = fakeRunApi([run]);
  const onChanged = vi.fn();
  renderRunScreen({
    runs,
    children: (
      <AdHocActivities
        run={run}
        workspaceId={TEST_WORKSPACE_ID}
        canManage={canManage}
        onChanged={onChanged}
        people={PEOPLE}
      />
    ),
  });
  return { runs, onChanged };
}

async function openAdding(): Promise<HTMLElement> {
  fireEvent.click(screen.getByRole('button', ADD));
  return screen.findByRole('dialog', ADD);
}

function fill(dialog: HTMLElement, label: string, value: string) {
  fireEvent.change(within(dialog).getByLabelText(label), {
    target: { value },
  });
}

const addIn = (dialog: HTMLElement) =>
  within(dialog).getByRole('button', { name: 'Adicionar' });

describe('AdHocActivities: adicionar', () => {
  it('pede a atividade com o nome, as instruções, o prazo e quem a faz', async () => {
    const { runs, onChanged } = renderActivities(fakeRun());

    const dialog = await openAdding();
    expect(addIn(dialog).hasAttribute('disabled')).toBe(true);
    expect(within(dialog).getByText(/^Sem ninguém escolhido/)).toBeTruthy();
    fill(dialog, 'O que fazer', '  Ligar para o fornecedor ');
    fill(dialog, 'Instruções (opcional)', 'Confirmar o prazo.');
    fill(dialog, 'Prazo (opcional)', '2999-12-28T18:00');
    fireEvent.click(
      await within(dialog).findByRole('checkbox', { name: 'Comprador' }),
    );
    expect(within(dialog).queryByText(/^Sem ninguém escolhido/)).toBeNull();
    fireEvent.click(addIn(dialog));

    await vi.waitFor(() =>
      expect(onChanged).toHaveBeenCalledWith(
        expect.stringMatching(/^Atividade avulsa pedida/),
      ),
    );
    expect(runs.adHoc.openings).toEqual([
      {
        workspaceId: TEST_WORKSPACE_ID,
        runId: 'run-1',
        idempotencyKey: expect.any(String),
        name: 'Ligar para o fornecedor',
        instructions: 'Confirmar o prazo.',
        dueAt: new Date('2999-12-28T18:00').toISOString(),
        candidates: [{ kind: 'role', id: 'r-buyer' }],
      },
    ]);
    expect(screen.queryByRole('dialog', ADD)).toBeNull();
  });

  it('pede só com o nome e repete a chave quando a pessoa tenta de novo', async () => {
    const { runs, onChanged } = renderActivities(fakeRun());
    runs.failNext('openAdHoc', runRefusal({ status: 409, code: 'conflict' }));

    const dialog = await openAdding();
    fill(dialog, 'O que fazer', 'Ligar');
    fireEvent.click(addIn(dialog));
    expect((await within(dialog).findByRole('alert')).textContent).toMatch(
      /Outro pedido mudava esta execução/,
    );
    expect(onChanged).not.toHaveBeenCalled();
    fireEvent.click(addIn(dialog));

    await vi.waitFor(() => expect(onChanged).toHaveBeenCalledOnce());
    expect(runs.adHoc.openings).toEqual([
      {
        workspaceId: TEST_WORKSPACE_ID,
        runId: 'run-1',
        idempotencyKey: expect.any(String),
        name: 'Ligar',
        instructions: undefined,
        dueAt: undefined,
        candidates: [],
      },
    ]);
  });
});

describe('AdHocActivities: as abertas', () => {
  it('mostra a atividade com o prazo e a cancela depois da confirmação', async () => {
    const { runs, onChanged } = renderActivities(withAdHoc());

    const section = screen.getByRole('region', { name: 'Atividades avulsas' });
    expect(within(section).getByText('Ligar para o fornecedor')).toBeTruthy();
    expect(within(section).getByText(/^Prazo: /)).toBeTruthy();
    fireEvent.click(within(section).getByRole('button', CANCEL));
    const dialog = await screen.findByRole('dialog');
    expect(runs.adHoc.cancellations).toEqual([]);
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Cancelar atividade' }),
    );

    await vi.waitFor(() =>
      expect(onChanged).toHaveBeenCalledWith(
        expect.stringMatching(/^Cancelamento da atividade avulsa pedido/),
      ),
    );
    expect(runs.adHoc.cancellations).toMatchObject([
      { runId: 'run-1', activationId: 'ad-hoc-1' },
    ]);
  });

  it('diz por que o cancelamento foi recusado e mantém a janela', async () => {
    const { runs, onChanged } = renderActivities(withAdHoc());
    runs.put(fakeRun());

    fireEvent.click(screen.getByRole('button', CANCEL));
    const dialog = await screen.findByRole('dialog');
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Cancelar atividade' }),
    );

    expect((await within(dialog).findByRole('alert')).textContent).toMatch(
      /já foi concluída ou cancelada/,
    );
    expect(onChanged).not.toHaveBeenCalled();
  });

  it.each([
    ['sem a permissão', withAdHoc(), false],
    ['com a execução pausada', withAdHoc({ lifecycle: 'paused' }), true],
    [
      'com um pedido pendente',
      withAdHoc({ pending: fakePending('pause') }),
      true,
    ],
  ])('só informa as abertas %s', (_when, run, canManage) => {
    renderActivities(run, canManage);

    expect(screen.getByText('Ligar para o fornecedor')).toBeTruthy();
    expect(screen.queryAllByRole('button')).toEqual([]);
  });

  it('sem nenhuma aberta, é só o botão, com o título para o leitor de tela', () => {
    renderActivities(fakeRun());

    const title = screen.getByRole('heading', { name: 'Atividades avulsas' });
    expect(title.className).toBe('visually-hidden');
    expect(screen.getByRole('button', ADD)).toBeTruthy();
  });

  it('não aparece sem nenhuma aberta para quem não pode adicionar', () => {
    renderActivities(fakeRun(), false);

    expect(
      screen.queryByRole('region', { name: 'Atividades avulsas' }),
    ).toBeNull();
  });
});

describe('AdHocActivities: saída', () => {
  it('o rascunho da atividade avisa antes de se perder', async () => {
    renderActivities(fakeRun());
    const dialog = await openAdding();

    expect(
      askingAroundFilling(
        within(dialog).getByLabelText('O que fazer'),
        'Ligar para o fornecedor',
      ),
    ).toEqual(ASKS_ONLY_AFTER);
  });
});
