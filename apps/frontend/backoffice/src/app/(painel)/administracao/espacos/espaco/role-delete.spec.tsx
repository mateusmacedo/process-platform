import {
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from '@testing-library/react';

import { type ApiResult, succeeded } from '@/shared/api/api-result';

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
  useRouter: () => ({ push: vi.fn() }),
}));

const CANNOT_MANAGE_ROLES = {
  ...LEGAL_DETAILS,
  permissions: ['members:manage'],
};

function renderRoles(api: ReturnType<typeof fakeAccessApi>) {
  render(
    <AdminProviders session={sessionWith()}>
      <WorkspaceScreen api={api} />
    </AdminProviders>,
  );
}

async function openDeleteDialogOfReader() {
  fireEvent.click(await screen.findByRole('tab', { name: 'Papéis' }));
  fireEvent.click(
    await screen.findByRole('button', { name: 'Excluir o papel Leitor' }),
  );
  return screen.findByRole('dialog');
}

function confirm(dialog: HTMLElement) {
  fireEvent.click(
    within(dialog).getByRole('button', { name: /Excluir papel|Excluindo/ }),
  );
}

describe('excluir o papel', () => {
  it('não oferece excluir a quem não tem roles:manage', async () => {
    renderRoles(
      fakeAccessApi({
        workspace: vi.fn(() => Promise.resolve(succeeded(CANNOT_MANAGE_ROLES))),
      }),
    );

    fireEvent.click(await screen.findByRole('tab', { name: 'Papéis' }));

    expect(await screen.findByText('Leitor')).toBeTruthy();
    expect(
      screen.queryByRole('button', { name: /Excluir o papel/ }),
    ).toBeNull();
  });

  it('pede a confirmação citando o papel', async () => {
    renderRoles(fakeAccessApi());

    const dialog = await openDeleteDialogOfReader();

    expect(within(dialog).getByText('Leitor')).toBeTruthy();
    expect(dialog.textContent).toContain('nenhum membro tem');
  });

  it('exclui o papel, fecha a confirmação e recarrega o espaço', async () => {
    const api = fakeAccessApi();
    renderRoles(api);

    confirm(await openDeleteDialogOfReader());

    await waitFor(() =>
      expect(api.deleteRole).toHaveBeenCalledWith({
        idempotencyKey: expect.any(String),
        workspaceId: 'w-1',
        roleId: 'r-reader',
        revision: 2,
      }),
    );
    await waitFor(() => expect(api.workspace).toHaveBeenCalledTimes(2));
    expect(screen.queryByRole('dialog')).toBeNull();
  });

  it('mostra o estado de excluindo enquanto o access responde', async () => {
    let finish: () => void = () => undefined;
    const api = fakeAccessApi({
      deleteRole: vi.fn(
        () =>
          new Promise<ApiResult<void>>((resolve) => {
            finish = () => resolve(succeeded(undefined));
          }),
      ),
    });
    renderRoles(api);

    const dialog = await openDeleteDialogOfReader();
    confirm(dialog);

    const busy = await within(dialog).findByRole('button', {
      name: 'Excluindo…',
    });
    expect((busy as HTMLButtonElement).disabled).toBe(true);
    finish();
    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
  });

  it.each([
    ['role_in_use', 'O papel está atribuído a membros.'],
    ['last_admin_role', 'Este é o último papel que administra papéis.'],
  ])('mostra a recusa %s e mantém o papel na lista', async (_code, message) => {
    const api = fakeAccessApi({
      deleteRole: vi.fn(() => Promise.resolve(accessFailure(409, message))),
    });
    renderRoles(api);

    const dialog = await openDeleteDialogOfReader();
    confirm(dialog);

    expect((await within(dialog).findByRole('alert')).textContent).toBe(
      message,
    );
    expect(api.workspace).toHaveBeenCalledTimes(1);
    expect(screen.getByRole('dialog')).toBe(dialog);
    expect(screen.getAllByText('Leitor').length).toBeGreaterThan(0);
  });

  it('mostra a mensagem padrão quando o access recusa sem permissão', async () => {
    const api = fakeAccessApi({
      deleteRole: vi.fn(() =>
        Promise.resolve(
          accessFailure(403, 'Você não tem a permissão roles:manage'),
        ),
      ),
    });
    renderRoles(api);

    const dialog = await openDeleteDialogOfReader();
    confirm(dialog);

    expect((await within(dialog).findByRole('alert')).textContent).toContain(
      'roles:manage',
    );
  });
});
