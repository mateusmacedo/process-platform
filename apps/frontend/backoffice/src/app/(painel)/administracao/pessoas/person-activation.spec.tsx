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
import { ANA, DORA } from './people-test-kit';
import { PersonActivation } from './person-activation';

function renderActivation(api: ReturnType<typeof fakeAccessApi>, person = ANA) {
  const onChanged = vi.fn();
  render(
    <AdminProviders>
      <PersonActivation api={api} onChanged={onChanged} person={person} />
    </AdminProviders>,
  );
  return onChanged;
}

function pendingRequest() {
  let release: (result: ApiResult<void>) => void = () => undefined;
  const promise = new Promise<ApiResult<void>>((resolve) => {
    release = resolve;
  });
  return { promise, release: (result: ApiResult<void>) => release(result) };
}

describe('PersonActivation: desativar', () => {
  async function openDialog() {
    fireEvent.click(screen.getByRole('button', { name: 'Desativar Ana' }));
    return screen.findByRole('dialog');
  }

  it('oferece desativar, e não reativar, a quem está ativa', () => {
    renderActivation(fakeAccessApi());

    expect(screen.getByRole('button', { name: 'Desativar Ana' })).toBeTruthy();
    expect(screen.queryByRole('button', { name: /Reativar/ })).toBeNull();
  });

  it('pede a confirmação citando a pessoa e avisa que as sessões são encerradas', async () => {
    const api = fakeAccessApi();
    renderActivation(api);

    const dialog = await openDialog();

    expect(within(dialog).getByText('Ana')).toBeTruthy();
    expect(
      within(dialog).getByText(/sessões abertas dela são encerradas/),
    ).toBeTruthy();
    expect(api.deactivatePerson).not.toHaveBeenCalled();
  });

  it('cancela sem desativar', async () => {
    const api = fakeAccessApi();
    const onChanged = renderActivation(api);

    const dialog = await openDialog();
    fireEvent.click(within(dialog).getByRole('button', { name: 'Cancelar' }));

    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
    expect(api.deactivatePerson).not.toHaveBeenCalled();
    expect(onChanged).not.toHaveBeenCalled();
  });

  it('desativa, avisa, fecha o diálogo e recarrega', async () => {
    const api = fakeAccessApi();
    const onChanged = renderActivation(api);

    const dialog = await openDialog();
    fireEvent.click(within(dialog).getByRole('button', { name: 'Desativar' }));

    await waitFor(() => expect(onChanged).toHaveBeenCalledTimes(1));
    expect(api.deactivatePerson).toHaveBeenCalledWith({
      personId: 'p-ana',
      idempotencyKey: expect.any(String),
    });
    expect(await screen.findByText('Ana foi desativada.')).toBeTruthy();
    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
  });

  it('mostra que está desativando enquanto o pedido não volta', async () => {
    const request = pendingRequest();
    const api = fakeAccessApi({
      deactivatePerson: vi.fn(() => request.promise),
    });
    renderActivation(api);

    const dialog = await openDialog();
    fireEvent.click(within(dialog).getByRole('button', { name: 'Desativar' }));

    expect(
      await within(dialog).findByRole('button', { name: 'Desativando…' }),
    ).toBeTruthy();
    request.release(succeeded(undefined));
    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
  });

  it.each([
    [
      409,
      'Esta é a última pessoa que administra a plataforma',
      'last_platform_admin',
    ],
    [503, 'O provedor de identidade não respondeu.', 'identity_unavailable'],
  ])(
    'mantém o diálogo aberto com o motivo do %i',
    async (status, message, code) => {
      const api = fakeAccessApi({
        deactivatePerson: vi.fn(() =>
          Promise.resolve(accessFailure(status, message, code)),
        ),
      });
      const onChanged = renderActivation(api);

      const dialog = await openDialog();
      fireEvent.click(
        within(dialog).getByRole('button', { name: 'Desativar' }),
      );

      expect(await within(dialog).findByRole('alert')).toBeTruthy();
      expect(within(dialog).getByText(message)).toBeTruthy();
      expect(onChanged).not.toHaveBeenCalled();
    },
  );

  it('trata o "já estava desativada" como pedido cumprido', async () => {
    const api = fakeAccessApi({
      deactivatePerson: vi.fn(() =>
        Promise.resolve(
          accessFailure(409, 'A pessoa já está desativada', 'already_inactive'),
        ),
      ),
    });
    const onChanged = renderActivation(api);

    const dialog = await openDialog();
    fireEvent.click(within(dialog).getByRole('button', { name: 'Desativar' }));

    await waitFor(() => expect(onChanged).toHaveBeenCalledTimes(1));
    expect(await screen.findByText('Ana foi desativada.')).toBeTruthy();
  });
});

describe('PersonActivation: reativar', () => {
  it('oferece reativar, e não desativar, a quem está inativa', () => {
    renderActivation(fakeAccessApi(), DORA);

    expect(
      screen.getByRole('button', { name: 'Reativar Dora Souza' }),
    ).toBeTruthy();
    expect(screen.queryByRole('button', { name: /Desativar/ })).toBeNull();
  });

  it('reativa sem pedir confirmação, avisa e recarrega', async () => {
    const api = fakeAccessApi();
    const onChanged = renderActivation(api, DORA);

    fireEvent.click(
      screen.getByRole('button', { name: 'Reativar Dora Souza' }),
    );

    await waitFor(() => expect(onChanged).toHaveBeenCalledTimes(1));
    expect(api.reactivatePerson).toHaveBeenCalledWith({
      personId: 'p-dora',
      idempotencyKey: expect.any(String),
    });
    expect(
      await screen.findByText(
        'Dora Souza foi reativada e pode entrar de novo.',
      ),
    ).toBeTruthy();
    expect(screen.queryByRole('dialog')).toBeNull();
  });

  it('desabilita o botão enquanto o pedido não volta', async () => {
    const request = pendingRequest();
    const api = fakeAccessApi({
      reactivatePerson: vi.fn(() => request.promise),
    });
    renderActivation(api, DORA);
    const button = screen.getByRole('button', { name: 'Reativar Dora Souza' });

    fireEvent.click(button);

    await waitFor(() => expect(button.hasAttribute('disabled')).toBe(true));
    request.release(succeeded(undefined));
    await waitFor(() => expect(button.hasAttribute('disabled')).toBe(false));
  });

  it('avisa a falha do provedor e não recarrega', async () => {
    const api = fakeAccessApi({
      reactivatePerson: vi.fn(() =>
        Promise.resolve(
          accessFailure(
            503,
            'O provedor de identidade não respondeu.',
            'identity_unavailable',
          ),
        ),
      ),
    });
    const onChanged = renderActivation(api, DORA);

    fireEvent.click(
      screen.getByRole('button', { name: 'Reativar Dora Souza' }),
    );

    expect(
      await screen.findByText('O provedor de identidade não respondeu.'),
    ).toBeTruthy();
    expect(onChanged).not.toHaveBeenCalled();
  });

  it('trata o "já estava ativa" como pedido cumprido', async () => {
    const api = fakeAccessApi({
      reactivatePerson: vi.fn(() =>
        Promise.resolve(
          accessFailure(409, 'A pessoa já está ativa', 'already_active'),
        ),
      ),
    });
    const onChanged = renderActivation(api, DORA);

    fireEvent.click(
      screen.getByRole('button', { name: 'Reativar Dora Souza' }),
    );

    await waitFor(() => expect(onChanged).toHaveBeenCalledTimes(1));
  });
});
