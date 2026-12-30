import { fireEvent, render, screen, waitFor } from '@testing-library/react';

import type { Person } from '@/shared/api/access-contract';
import { type ApiResult, succeeded } from '@/shared/api/api-result';

import {
  AdminProviders,
  accessFailure,
  fakeAccessApi,
} from '../access-test-kit';
import { PersonCreateForm } from './person-create-form';

function renderForm(
  api: ReturnType<typeof fakeAccessApi>,
  onCreated = vi.fn(),
) {
  render(
    <AdminProviders>
      <PersonCreateForm api={api} onCreated={onCreated} />
    </AdminProviders>,
  );
  return onCreated;
}

function fill(email: string, name: string) {
  fireEvent.change(screen.getByLabelText('E-mail'), {
    target: { value: email },
  });
  fireEvent.change(screen.getByLabelText('Nome'), { target: { value: name } });
}

function submit() {
  fireEvent.click(screen.getByRole('button', { name: 'Criar pessoa' }));
}

describe('PersonCreateForm', () => {
  it('só deixa criar com o e-mail e o nome preenchidos', () => {
    renderForm(fakeAccessApi());
    const button = screen.getByRole('button', {
      name: 'Criar pessoa',
    }) as HTMLButtonElement;

    expect(button.disabled).toBe(true);
    fill('bia@example.com', '  ');
    expect(button.disabled).toBe(true);
    fill('bia@example.com', 'Bia');
    expect(button.disabled).toBe(false);
  });

  it('cria a pessoa com os textos aparados, avisa o convite, limpa o formulário e entrega a pessoa', async () => {
    const api = fakeAccessApi();
    const onCreated = renderForm(api);

    fill(' bia@example.com ', ' Bia Lima ');
    submit();

    await waitFor(() =>
      expect(onCreated).toHaveBeenCalledWith({
        id: 'p-new',
        name: 'Bia Lima',
        email: 'bia@example.com',
        active: true,
      }),
    );
    expect(api.createPerson).toHaveBeenCalledWith({
      idempotencyKey: expect.any(String),
      email: 'bia@example.com',
      name: 'Bia Lima',
    });
    expect(
      await screen.findByText(
        'Pessoa "Bia Lima" criada. O convite foi enviado para bia@example.com.',
      ),
    ).toBeTruthy();
    expect((screen.getByLabelText('E-mail') as HTMLInputElement).value).toBe(
      '',
    );
    expect((screen.getByLabelText('Nome') as HTMLInputElement).value).toBe('');
  });

  it('mostra o estado de salvando enquanto o access responde e não cria duas vezes', async () => {
    let finish: () => void = () => undefined;
    const api = fakeAccessApi({
      createPerson: vi.fn(
        () =>
          new Promise<ApiResult<Person>>((resolve) => {
            finish = () =>
              resolve(
                succeeded({
                  id: 'p-1',
                  name: 'Bia',
                  email: 'bia@example.com',
                  active: true,
                }),
              );
          }),
      ),
    });
    renderForm(api);
    fill('bia@example.com', 'Bia');

    submit();
    submit();

    const saving = screen.getByRole('button', {
      name: 'Criar pessoa',
    }) as HTMLButtonElement;
    expect(saving.disabled).toBe(true);
    finish();
    await waitFor(() => expect(saving.disabled).toBe(true));
    expect(api.createPerson).toHaveBeenCalledTimes(1);
  });

  it.each([
    [409, 'A pessoa já existe no provedor.'],
    [503, 'O provedor de identidade não respondeu.'],
    [400, 'O e-mail informado não é válido'],
    [403, 'Só quem administra a plataforma pode fazer isso'],
  ])(
    'mostra a mensagem do problema %s e mantém o que foi digitado',
    async (status, message) => {
      const onCreated = renderForm(
        fakeAccessApi({
          createPerson: vi.fn(() =>
            Promise.resolve(accessFailure(status, message)),
          ),
        }),
      );
      fill('bia@example.com', 'Bia');

      submit();

      expect((await screen.findByRole('alert')).textContent).toBe(message);
      expect((screen.getByLabelText('E-mail') as HTMLInputElement).value).toBe(
        'bia@example.com',
      );
      expect(onCreated).not.toHaveBeenCalled();
    },
  );
});
