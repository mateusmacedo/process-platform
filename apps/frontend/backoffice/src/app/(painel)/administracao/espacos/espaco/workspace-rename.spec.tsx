import {
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from '@testing-library/react';
import type { Session } from '@/core/session/session';

import { succeeded } from '@/shared/api/api-result';

import {
  AdminProviders,
  accessFailure,
  fakeAccessApi,
  LEGAL_DETAILS,
  sessionWith,
} from '../../access-test-kit';
import { WorkspaceScreen } from './workspace-screen';

vi.mock('next/navigation', () => ({
  useSearchParams: () => new URLSearchParams('id=w-1'),
}));

const CAN_RENAME = {
  ...LEGAL_DETAILS,
  permissions: ['workspace:manage', 'members:manage'],
};
const CANNOT_RENAME = { ...LEGAL_DETAILS, permissions: ['members:manage'] };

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

async function openRenameDialog() {
  fireEvent.click(
    await screen.findByRole('button', { name: 'Renomear espaço' }),
  );
  return screen.findByRole('dialog');
}

function typeName(dialog: HTMLElement, name: string) {
  fireEvent.change(within(dialog).getByLabelText('Nome do espaço'), {
    target: { value: name },
  });
}

function save(dialog: HTMLElement) {
  fireEvent.click(within(dialog).getByRole('button', { name: 'Salvar nome' }));
}

describe('renomear o espaço', () => {
  it('não oferece renomear a quem não tem workspace:manage', async () => {
    renderScreen(
      fakeAccessApi({
        workspace: vi.fn(() => Promise.resolve(succeeded(CANNOT_RENAME))),
      }),
    );

    await screen.findByRole('heading', { name: 'Jurídico' });
    expect(
      screen.queryByRole('button', { name: 'Renomear espaço' }),
    ).toBeNull();
  });

  it('abre o diálogo com o nome atual e renomeia, relendo o espaço e a sessão sem recarregar a página e mostrando o aviso', async () => {
    const reload = vi.fn();
    const recheck = vi.fn();
    const api = fakeAccessApi({
      workspace: vi.fn(() => Promise.resolve(succeeded(CAN_RENAME))),
    });
    renderScreen(api, { reload, recheck });

    const dialog = await openRenameDialog();
    const field = within(dialog).getByLabelText('Nome do espaço');
    expect((field as HTMLInputElement).value).toBe('Jurídico');
    typeName(dialog, '  Contencioso ');
    save(dialog);

    await waitFor(() =>
      expect(api.renameWorkspace).toHaveBeenCalledWith({
        idempotencyKey: expect.any(String),
        workspaceId: 'w-1',
        name: 'Contencioso',
        revision: 5,
      }),
    );
    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
    expect(api.workspace).toHaveBeenCalledTimes(2);
    expect(await screen.findByText(/Espaço renomeado para/)).toBeTruthy();
    expect(recheck).toHaveBeenCalledTimes(1);
    expect(reload).not.toHaveBeenCalled();
  });

  it('não deixa salvar com o nome em branco', async () => {
    const api = fakeAccessApi({
      workspace: vi.fn(() => Promise.resolve(succeeded(CAN_RENAME))),
    });
    renderScreen(api);

    const dialog = await openRenameDialog();
    typeName(dialog, '   ');

    const saveButton = within(dialog).getByRole('button', {
      name: 'Salvar nome',
    });
    expect((saveButton as HTMLButtonElement).disabled).toBe(true);
    expect(api.renameWorkspace).not.toHaveBeenCalled();
  });

  it('mostra a mensagem do access quando recusa o nome e mantém o diálogo aberto', async () => {
    const api = fakeAccessApi({
      workspace: vi.fn(() => Promise.resolve(succeeded(CAN_RENAME))),
      renameWorkspace: vi.fn(() =>
        Promise.resolve(accessFailure(400, 'Entrada inválida')),
      ),
    });
    renderScreen(api);

    const dialog = await openRenameDialog();
    typeName(dialog, 'Contencioso');
    save(dialog);

    expect(await within(dialog).findByRole('alert')).toBeTruthy();
    expect(within(dialog).getByRole('alert').textContent).toBe(
      'Entrada inválida',
    );
    expect(api.workspace).toHaveBeenCalledTimes(1);
  });

  it('no conflito mostra a mensagem e recarrega o espaço', async () => {
    const api = fakeAccessApi({
      workspace: vi.fn(() => Promise.resolve(succeeded(CAN_RENAME))),
      renameWorkspace: vi.fn(() =>
        Promise.resolve(
          accessFailure(409, 'O workspace mudou desde a leitura'),
        ),
      ),
    });
    renderScreen(api);

    const dialog = await openRenameDialog();
    typeName(dialog, 'Contencioso');
    save(dialog);

    expect((await within(dialog).findByRole('alert')).textContent).toBe(
      'O workspace mudou desde a leitura',
    );
    await waitFor(() => expect(api.workspace).toHaveBeenCalledTimes(2));
  });

  it('cancelar fecha o diálogo sem chamar o access', async () => {
    const api = fakeAccessApi({
      workspace: vi.fn(() => Promise.resolve(succeeded(CAN_RENAME))),
    });
    renderScreen(api);

    const dialog = await openRenameDialog();
    fireEvent.click(within(dialog).getByRole('button', { name: 'Cancelar' }));

    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
    expect(api.renameWorkspace).not.toHaveBeenCalled();
  });
});
