import { fireEvent, render, screen, waitFor } from '@testing-library/react';

import type { WorkspaceMember } from '@/shared/api/access-contract';
import { type ApiResult, succeeded } from '@/shared/api/api-result';

import {
  AdminProviders,
  accessFailure,
  fakeAccessApi,
  LEGAL_DETAILS,
} from '../../access-test-kit';
import { InvitePerson } from './invite-person';

function renderInvite(
  api: ReturnType<typeof fakeAccessApi>,
  onInvited = vi.fn(),
) {
  render(
    <AdminProviders>
      <InvitePerson api={api} onInvited={onInvited} workspace={LEGAL_DETAILS} />
    </AdminProviders>,
  );
  fireEvent.click(screen.getByRole('button', { name: 'Convidar pessoa' }));
  return onInvited;
}

function fill(email: string, role: string) {
  fireEvent.change(screen.getByLabelText('E-mail'), {
    target: { value: email },
  });
  fireEvent.change(screen.getByLabelText('Papel'), { target: { value: role } });
}

function send() {
  fireEvent.click(screen.getByRole('button', { name: 'Enviar convite' }));
}

describe('InvitePerson', () => {
  it('começa fechado e abre o formulário com os papéis do espaço', () => {
    render(
      <AdminProviders>
        <InvitePerson
          api={fakeAccessApi()}
          onInvited={vi.fn()}
          workspace={LEGAL_DETAILS}
        />
      </AdminProviders>,
    );
    expect(screen.queryByLabelText('E-mail')).toBeNull();

    fireEvent.click(screen.getByRole('button', { name: 'Convidar pessoa' }));

    expect(screen.getByLabelText('E-mail')).toBeTruthy();
    expect(screen.getByRole('option', { name: 'Leitor' })).toBeTruthy();
    expect(screen.getByRole('option', { name: 'Gestor' })).toBeTruthy();
  });

  it('só deixa enviar com e-mail e papel, e o nome é opcional', () => {
    renderInvite(fakeAccessApi());
    const button = screen.getByRole('button', {
      name: 'Enviar convite',
    }) as HTMLButtonElement;

    expect(button.disabled).toBe(true);
    fill('nova@example.com', '');
    expect(button.disabled).toBe(true);
    fill('  ', 'r-reader');
    expect(button.disabled).toBe(true);
    fill('nova@example.com', 'r-reader');
    expect(button.disabled).toBe(false);
  });

  it('envia o convite com os textos aparados, confirma e fecha o formulário', async () => {
    const api = fakeAccessApi();
    const onInvited = renderInvite(api);
    fill(' nova@example.com ', 'r-reader');
    fireEvent.change(screen.getByLabelText('Nome (opcional)'), {
      target: { value: ' Nova ' },
    });

    send();

    await waitFor(() => expect(onInvited).toHaveBeenCalledTimes(1));
    expect(api.inviteMember).toHaveBeenCalledWith({
      idempotencyKey: expect.any(String),
      workspaceId: 'w-1',
      email: 'nova@example.com',
      name: 'Nova',
      roleId: 'r-reader',
    });
    expect(
      await screen.findByText('Convite enviado a nova@example.com.'),
    ).toBeTruthy();
    expect(screen.queryByLabelText('E-mail')).toBeNull();
  });

  it.each([
    [409, 'already_member', 'A pessoa já participa deste workspace'],
    [409, 'identity_exists', 'A pessoa já existe no provedor de identidade.'],
    [503, 'identity_unavailable', 'O provedor de identidade não respondeu.'],
  ])(
    'mostra o problema do %s %s e mantém o formulário preenchido',
    async (status, code, message) => {
      const inviteMember = vi.fn(async () =>
        accessFailure(status, message, code),
      );
      const onInvited = renderInvite(fakeAccessApi({ inviteMember }));
      fill('nova@example.com', 'r-reader');

      send();

      expect((await screen.findByRole('alert')).textContent).toBe(message);
      expect(onInvited).not.toHaveBeenCalled();
      expect((screen.getByLabelText('E-mail') as HTMLInputElement).value).toBe(
        'nova@example.com',
      );
    },
  );

  it('não envia duas vezes enquanto espera a resposta', async () => {
    let finish: () => void = () => undefined;
    const inviteMember = vi.fn(
      () =>
        new Promise<ApiResult<WorkspaceMember>>((resolve) => {
          finish = () =>
            resolve(
              succeeded({
                personId: 'p-1',
                name: '',
                email: 'nova@example.com',
                roles: ['r-reader'],
                status: 'pending' as const,
                groups: [],
                attributes: {},
                revision: 1,
              }),
            );
        }),
    );
    renderInvite(fakeAccessApi({ inviteMember }));
    fill('nova@example.com', 'r-reader');

    send();
    send();

    expect(inviteMember).toHaveBeenCalledTimes(1);
    finish();
    await waitFor(() => expect(screen.queryByLabelText('E-mail')).toBeNull());
  });

  it('põe os botões em uma linha própria que quebra em vez de cortar', () => {
    renderInvite(fakeAccessApi());

    const actions = screen.getByRole('button', {
      name: 'Cancelar',
    }).parentElement;

    expect(actions?.className).toContain('col-12');
    expect(actions?.className).toContain('flex-wrap');
    expect(
      actions?.contains(screen.getByRole('button', { name: 'Enviar convite' })),
    ).toBe(true);
  });

  it('cancela e fecha o formulário sem chamar o access', () => {
    const api = fakeAccessApi();
    renderInvite(api);

    fireEvent.click(screen.getByRole('button', { name: 'Cancelar' }));

    expect(screen.queryByLabelText('E-mail')).toBeNull();
    expect(api.inviteMember).not.toHaveBeenCalled();
  });
});
