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
} from '../access-test-kit';
import { ANA, CAIO } from './people-test-kit';
import { PersonActions } from './person-actions';

function renderActions(
  api: ReturnType<typeof fakeAccessApi>,
  administers: boolean,
  person = ANA,
) {
  const onChanged = vi.fn();
  render(
    <AdminProviders>
      <PersonActions
        administers={administers}
        api={api}
        onChanged={onChanged}
        person={person}
      />
    </AdminProviders>,
  );
  return onChanged;
}

describe('PersonActions: conceder a administração', () => {
  it('concede sem pedir confirmação, avisa e recarrega', async () => {
    const api = fakeAccessApi();
    const onChanged = renderActions(api, false);

    fireEvent.click(
      screen.getByRole('button', {
        name: 'Conceder a administração da plataforma a Ana',
      }),
    );

    await waitFor(() => expect(onChanged).toHaveBeenCalledTimes(1));
    expect(api.grantPlatformAdmin).toHaveBeenCalledWith({
      personId: 'p-ana',
      idempotencyKey: expect.any(String),
    });
    expect(
      await screen.findByText('Ana agora administra a plataforma.'),
    ).toBeTruthy();
    expect(screen.queryByRole('dialog')).toBeNull();
  });

  it('usa o e-mail como nome de quem veio sem nome', async () => {
    renderActions(fakeAccessApi(), false, CAIO);

    expect(
      screen.getByRole('button', {
        name: 'Conceder a administração da plataforma a caio@example.com',
      }),
    ).toBeTruthy();
  });

  it('avisa a falha com a mensagem do problema e não recarrega', async () => {
    const api = fakeAccessApi({
      grantPlatformAdmin: vi.fn(() =>
        Promise.resolve(accessFailure(404, 'Pessoa não encontrada')),
      ),
    });
    const onChanged = renderActions(api, false);

    fireEvent.click(
      screen.getByRole('button', {
        name: 'Conceder a administração da plataforma a Ana',
      }),
    );

    expect(await screen.findByText('Pessoa não encontrada')).toBeTruthy();
    expect(onChanged).not.toHaveBeenCalled();
  });
});

describe('PersonActions: retirar a administração', () => {
  async function openDialog() {
    fireEvent.click(
      screen.getByRole('button', {
        name: 'Retirar a administração da plataforma de Ana',
      }),
    );
    return screen.findByRole('dialog');
  }

  it('pede a confirmação citando a pessoa antes de retirar', async () => {
    const api = fakeAccessApi();
    renderActions(api, true);

    const dialog = await openDialog();

    expect(within(dialog).getByText('Ana')).toBeTruthy();
    expect(api.revokePlatformAdmin).not.toHaveBeenCalled();
  });

  it('cancela sem retirar', async () => {
    const api = fakeAccessApi();
    renderActions(api, true);

    const dialog = await openDialog();
    fireEvent.click(within(dialog).getByRole('button', { name: 'Cancelar' }));

    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
    expect(api.revokePlatformAdmin).not.toHaveBeenCalled();
  });

  it('retira, fecha a confirmação, avisa e recarrega', async () => {
    const api = fakeAccessApi();
    const onChanged = renderActions(api, true);

    const dialog = await openDialog();
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Retirar administração' }),
    );

    await waitFor(() => expect(onChanged).toHaveBeenCalledTimes(1));
    expect(api.revokePlatformAdmin).toHaveBeenCalledWith({
      personId: 'p-ana',
      idempotencyKey: expect.any(String),
    });
    expect(
      await screen.findByText('Ana não administra mais a plataforma.'),
    ).toBeTruthy();
    expect(screen.queryByRole('dialog')).toBeNull();
  });

  it('mostra o estado de retirando enquanto o access responde', async () => {
    let finish: () => void = () => undefined;
    const api = fakeAccessApi({
      revokePlatformAdmin: vi.fn(
        () =>
          new Promise<ApiResult<void>>((resolve) => {
            finish = () => resolve(succeeded(undefined));
          }),
      ),
    });
    renderActions(api, true);

    const dialog = await openDialog();
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Retirar administração' }),
    );

    const busy = await within(dialog).findByRole('button', {
      name: 'Retirando…',
    });
    expect((busy as HTMLButtonElement).disabled).toBe(true);
    finish();
    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
  });

  it('mostra a mensagem de último administrador e mantém a confirmação aberta', async () => {
    const message = 'Esta é a última pessoa que administra a plataforma';
    const api = fakeAccessApi({
      revokePlatformAdmin: vi.fn(() =>
        Promise.resolve(accessFailure(409, message)),
      ),
    });
    const onChanged = renderActions(api, true);

    const dialog = await openDialog();
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Retirar administração' }),
    );

    expect((await within(dialog).findByRole('alert')).textContent).toBe(
      message,
    );
    expect(screen.getByRole('dialog')).toBe(dialog);
    expect(onChanged).not.toHaveBeenCalled();
  });

  it('mostra a indisponibilidade do provedor como veio do access', async () => {
    const message =
      'O provedor de identidade não respondeu. Tente de novo em instantes.';
    const api = fakeAccessApi({
      revokePlatformAdmin: vi.fn(() =>
        Promise.resolve(accessFailure(503, message)),
      ),
    });
    renderActions(api, true);

    const dialog = await openDialog();
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Retirar administração' }),
    );

    expect((await within(dialog).findByRole('alert')).textContent).toBe(
      message,
    );
  });
});
