import {
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from '@testing-library/react';
import type { Session } from '@/core/session/session';

import { type ApiResult, succeeded } from '@/shared/api/api-result';

import {
  AdminProviders,
  accessFailure,
  fakeAccessApi,
  LEGAL_DETAILS,
  sessionWith,
} from '../../access-test-kit';
import { WorkspaceScreen } from './workspace-screen';

const push = vi.fn();

vi.mock('next/navigation', () => ({
  useSearchParams: () => new URLSearchParams('id=w-1'),
  useRouter: () => ({ push }),
}));

const EMPTY = {
  ...LEGAL_DETAILS,
  permissions: ['workspace:manage'],
  roles: [],
  members: [],
};
const WITH_DATA = {
  ...LEGAL_DETAILS,
  permissions: ['workspace:manage', 'members:manage'],
};
const CANNOT_DELETE = { ...LEGAL_DETAILS, permissions: ['members:manage'] };

function renderScreen(
  api: ReturnType<typeof fakeAccessApi>,
  session: Partial<Session> = {},
) {
  render(
    <AdminProviders session={sessionWith(session)}>
      <WorkspaceScreen api={api} />
    </AdminProviders>,
  );
}

async function openDeleteDialog() {
  fireEvent.click(
    await screen.findByRole('button', { name: 'Excluir espaço' }),
  );
  return screen.findByRole('dialog');
}

function confirm(dialog: HTMLElement) {
  fireEvent.click(
    within(dialog).getByRole('button', { name: /Excluir espaço|Excluindo/ }),
  );
}

describe('excluir o espaço', () => {
  beforeEach(() => {
    push.mockClear();
  });

  it('não oferece excluir a quem não tem workspace:manage', async () => {
    renderScreen(
      fakeAccessApi({
        workspace: vi.fn(() => Promise.resolve(succeeded(CANNOT_DELETE))),
      }),
    );

    await screen.findByRole('heading', { name: 'Jurídico' });
    expect(screen.queryByRole('button', { name: 'Excluir espaço' })).toBeNull();
  });

  it('pede a confirmação citando o espaço e avisando do cancelamento das execuções', async () => {
    renderScreen(
      fakeAccessApi({
        workspace: vi.fn(() => Promise.resolve(succeeded(EMPTY))),
      }),
    );

    const dialog = await openDeleteDialog();

    expect(within(dialog).getByText('Jurídico')).toBeTruthy();
    expect(dialog.textContent).toContain(
      'As execuções abertas do espaço serão canceladas',
    );
    expect(dialog.textContent).toContain('não pode ser desfeita');
  });

  it('exclui um espaço vazio, vai para a lista de espaços e só depois relê a sessão, sem recarregar a página', async () => {
    const reload = vi.fn();
    const recheck = vi.fn();
    const api = fakeAccessApi({
      workspace: vi.fn(() => Promise.resolve(succeeded(EMPTY))),
    });
    renderScreen(api, { reload, recheck });

    confirm(await openDeleteDialog());

    await waitFor(() =>
      expect(api.deleteWorkspace).toHaveBeenCalledWith({
        workspaceId: 'w-1',
        idempotencyKey: expect.any(String),
        revision: 5,
      }),
    );
    await waitFor(() =>
      expect(push).toHaveBeenCalledWith('/administracao/espacos'),
    );
    expect(recheck).toHaveBeenCalledTimes(1);
    expect(push.mock.invocationCallOrder[0]).toBeLessThan(
      recheck.mock.invocationCallOrder[0],
    );
    expect(reload).not.toHaveBeenCalled();
    expect(screen.queryByRole('dialog')).toBeNull();
  });

  it('exclui um espaço com papéis e membros do mesmo jeito', async () => {
    const reload = vi.fn();
    const recheck = vi.fn();
    const api = fakeAccessApi({
      workspace: vi.fn(() => Promise.resolve(succeeded(WITH_DATA))),
    });
    renderScreen(api, { reload, recheck });
    expect(await screen.findByText('Ana')).toBeTruthy();

    confirm(await openDeleteDialog());

    await waitFor(() =>
      expect(api.deleteWorkspace).toHaveBeenCalledWith({
        workspaceId: 'w-1',
        idempotencyKey: expect.any(String),
        revision: 5,
      }),
    );
    await waitFor(() =>
      expect(push).toHaveBeenCalledWith('/administracao/espacos'),
    );
    expect(recheck).toHaveBeenCalledTimes(1);
  });

  it('mostra o estado de excluindo enquanto o access responde', async () => {
    let finish: () => void = () => undefined;
    const api = fakeAccessApi({
      workspace: vi.fn(() => Promise.resolve(succeeded(EMPTY))),
      deleteWorkspace: vi.fn(
        () =>
          new Promise<ApiResult<void>>((resolve) => {
            finish = () => resolve(succeeded(undefined));
          }),
      ),
    });
    renderScreen(api);

    const dialog = await openDeleteDialog();
    confirm(dialog);

    const busy = await within(dialog).findByRole('button', {
      name: 'Excluindo…',
    });
    expect((busy as HTMLButtonElement).disabled).toBe(true);
    finish();
    await waitFor(() => expect(push).toHaveBeenCalled());
  });

  it('mostra a mensagem do access quando recusa e mantém o diálogo aberto', async () => {
    const reload = vi.fn();
    const recheck = vi.fn();
    const api = fakeAccessApi({
      workspace: vi.fn(() => Promise.resolve(succeeded(EMPTY))),
      deleteWorkspace: vi.fn(() =>
        Promise.resolve(
          accessFailure(403, 'Você não tem a permissão workspace:manage'),
        ),
      ),
    });
    renderScreen(api, { reload, recheck });

    const dialog = await openDeleteDialog();
    confirm(dialog);

    expect((await within(dialog).findByRole('alert')).textContent).toBe(
      'Você não tem a permissão workspace:manage',
    );
    expect(push).not.toHaveBeenCalled();
    expect(recheck).not.toHaveBeenCalled();
    expect(reload).not.toHaveBeenCalled();
  });

  it('fecha o diálogo ao cancelar, sem excluir', async () => {
    const api = fakeAccessApi({
      workspace: vi.fn(() => Promise.resolve(succeeded(EMPTY))),
    });
    renderScreen(api);

    const dialog = await openDeleteDialog();
    fireEvent.click(within(dialog).getByRole('button', { name: 'Cancelar' }));

    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
    expect(api.deleteWorkspace).not.toHaveBeenCalled();
  });
});
