import { fireEvent, render, screen, waitFor } from '@testing-library/react';

import { FakeAppConfigProvider } from '@/core/config/app-config-fake';
import { reportRequestFailure } from '@/shared/api/client-events';

import {
  type FakeBff,
  fakeBff,
  GOOD_PASSWORD,
  RULE,
  refusal,
} from '../sign-in-test-kit';
import { NewPasswordCard } from './new-password-card';
import NewPasswordPage, { metadata } from './page';

vi.mock('@/app/entrar/sign-in-api-default', async () => {
  const { fakeBff } = await import('@/app/entrar/sign-in-test-kit');
  return { defaultSignInApi: fakeBff({}).api };
});

vi.mock('@/shared/api/client-events', () => ({
  reportRequestFailure: vi.fn(),
}));

vi.mock('next/navigation', () => ({
  useSearchParams: () => new URLSearchParams('returnTo=%2Fquadro'),
}));

const ROUTE = 'POST /auth/sign-in/new-password';

function renderCard(bff: FakeBff = fakeBff({})) {
  const navigate = vi.fn();
  render(<NewPasswordCard api={bff.api} navigate={navigate} />, {
    wrapper: FakeAppConfigProvider,
  });
  return { navigate, sent: bff.sent };
}

async function submitPasswords(password: string, repeated = password) {
  const field = await screen.findByLabelText('Senha nova');
  fireEvent.change(field, { target: { value: password } });
  fireEvent.change(screen.getByLabelText('Repita a senha nova'), {
    target: { value: repeated },
  });
  fireEvent.click(
    screen.getByRole('button', { name: 'Definir a senha e entrar' }),
  );
}

describe('NewPasswordCard', () => {
  it('marca a regra item a item enquanto a pessoa digita', async () => {
    renderCard();
    const field = await screen.findByLabelText('Senha nova');
    await waitFor(() => expect(document.activeElement).toBe(field));
    const items = () =>
      screen
        .getAllByRole('listitem')
        .map((item) => item.textContent?.replace(/^[✓○]/, ''));

    fireEvent.change(field, { target: { value: 'abc' } });

    expect(items()).toEqual([
      'Pelo menos 8 caracteres: falta',
      'Uma letra minúscula: atendido',
      'Uma letra maiúscula: falta',
      'Um número: falta',
      'Um símbolo, como ! ou @: falta',
    ]);
    expect(field.getAttribute('autocomplete')).toBe('new-password');
  });

  it.each([
    ['fora da regra', 'curta', 'curta', 'ainda não cumpre a regra'],
    ['repetida errado', GOOD_PASSWORD, 'Outra-senha1', 'não são iguais'],
  ])('não envia a senha %s', async (_case, password, repeated, text) => {
    const { sent } = renderCard();

    await submitPasswords(password, repeated);

    expect(screen.getByRole('alert').textContent).toContain(text);
    expect(sent.filter(({ method }) => method === 'POST')).toEqual([]);
  });

  it('define a senha e entra no caminho pedido', async () => {
    const { navigate, sent } = renderCard(
      fakeBff({
        [ROUTE]: [
          { status: 200, body: { status: 'signed_in', returnTo: '/quadro' } },
        ],
      }),
    );

    await submitPasswords(GOOD_PASSWORD);

    await waitFor(() => expect(navigate).toHaveBeenCalledWith('/quadro'));
    expect(sent.at(-1)?.body).toEqual({
      password: GOOD_PASSWORD,
      returnTo: '/quadro',
    });
  });

  it('volta ao login se o servidor pedir a senha nova de novo', async () => {
    const { navigate } = renderCard(
      fakeBff({
        [ROUTE]: [{ status: 200, body: { status: 'new_password_required' } }],
      }),
    );

    await submitPasswords(GOOD_PASSWORD);

    await waitFor(() =>
      expect(navigate).toHaveBeenCalledWith('/entrar?returnTo=%2Fquadro'),
    );
  });

  it.each([
    [
      refusal({ status: 401, code: 'password_step_expired' }),
      'entre de novo com a senha temporária',
    ],
    [
      refusal({
        status: 422,
        code: 'password_rule_not_met',
        message: 'A senha repete a anterior.',
      }),
      'A senha repete a anterior.',
    ],
  ])('mostra a recusa e apaga a senha', async (answer, text) => {
    renderCard(fakeBff({ [ROUTE]: [answer] }));

    await submitPasswords(GOOD_PASSWORD);

    expect((await screen.findByRole('alert')).textContent).toContain(text);
    expect(screen.getByLabelText('Senha nova')).toHaveProperty('value', '');
    expect(screen.getByRole('link', { name: 'Voltar ao login' })).toBeTruthy();
  });

  it('com o login no provedor, aponta para a página dele', async () => {
    renderCard(
      fakeBff({
        'GET /auth/sign-in': [
          { status: 200, body: { mode: 'provider', passwordRule: RULE } },
        ],
      }),
    );

    const link = await screen.findByRole('link', {
      name: 'Abrir a página do provedor de identidade',
    });

    expect(link.getAttribute('href')).toBe('/auth/login');
  });

  it('não deixa a senha fora do corpo quando a rede cai', async () => {
    const logged = vi.spyOn(console, 'error');
    renderCard(fakeBff({ [ROUTE]: [] }));

    await submitPasswords(GOOD_PASSWORD);
    await screen.findByRole('alert');

    const told = JSON.stringify([
      vi.mocked(reportRequestFailure).mock.calls,
      logged.mock.calls,
      window.location.href,
    ]);
    expect(reportRequestFailure).toHaveBeenCalled();
    expect(told).not.toContain(GOOD_PASSWORD);
    vi.restoreAllMocks();
  });

  it.each([
    [
      'o servidor responde 502',
      [refusal({ status: 502, code: 'identity_unavailable' })],
    ],
    ['a rede cai', []],
  ])('quando %s, avisa que a senha pode já ter trocado', async (_, answers) => {
    renderCard(fakeBff({ [ROUTE]: answers }));

    await submitPasswords(GOOD_PASSWORD);

    expect((await screen.findByRole('alert')).textContent).toContain(
      'Não sabemos se a senha foi trocada.',
    );
    expect(
      screen
        .getByRole('link', { name: 'Ir para o login' })
        .getAttribute('href'),
    ).toBe('/entrar?returnTo=%2Fquadro');
  });

  it('a página tem título e uma só h1', () => {
    render(<NewPasswordPage />, { wrapper: FakeAppConfigProvider });

    expect(metadata.title).toBe('Definir a senha nova');
    expect(screen.getAllByRole('heading', { level: 1 })).toHaveLength(1);
  });
});
