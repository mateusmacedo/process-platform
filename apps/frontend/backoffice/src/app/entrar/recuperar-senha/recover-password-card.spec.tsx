import { fireEvent, render, screen, waitFor } from '@testing-library/react';

import { FakeAppConfigProvider } from '@/core/config/app-config-fake';
import { reportRequestFailure } from '@/shared/api/client-events';

import {
  type FakeAnswer,
  type FakeBff,
  fakeBff,
  GOOD_PASSWORD,
  refusal,
  SIGN_IN_OPTIONS,
} from '../sign-in-test-kit';
import RecoverPasswordPage, { metadata } from './page';
import { RecoverPasswordCard } from './recover-password-card';

vi.mock('@/shared/api/client-events', () => ({
  reportRequestFailure: vi.fn(),
}));

vi.mock('@/app/entrar/sign-in-api-default', async () => {
  const { fakeBff } = await import('@/app/entrar/sign-in-test-kit');
  return { defaultSignInApi: fakeBff({}).api };
});

const CODE_ROUTE = 'POST /auth/password-reset/code';
const RESET_ROUTE = 'POST /auth/password-reset';
const ACCOUNT = 'conta.sigilosa';
const SENT: FakeAnswer = { status: 204 };
const CHANGED: FakeAnswer = {
  status: 200,
  body: { otherSessionsEnded: true },
};

function renderCard(bff: FakeBff) {
  render(<RecoverPasswordCard api={bff.api} />, {
    wrapper: FakeAppConfigProvider,
  });
  return bff.sent;
}

async function askCode() {
  const account = await screen.findByLabelText('Usuário ou e-mail');
  fireEvent.change(account, { target: { value: ACCOUNT } });
  fireEvent.click(screen.getByRole('button', { name: 'Enviar o código' }));
}

async function submitReset(code = '123456') {
  const field = await screen.findByLabelText('Código');
  fireEvent.change(field, { target: { value: code } });
  fireEvent.change(screen.getByLabelText('Senha nova'), {
    target: { value: GOOD_PASSWORD },
  });
  fireEvent.change(screen.getByLabelText('Repita a senha nova'), {
    target: { value: GOOD_PASSWORD },
  });
  fireEvent.click(screen.getByRole('button', { name: 'Trocar a senha' }));
}

describe('RecoverPasswordCard', () => {
  it('pede o código sem dizer se a conta existe e leva o foco a ele', async () => {
    renderCard(fakeBff({ [CODE_ROUTE]: [SENT] }));

    await askCode();

    const code = await screen.findByLabelText('Código');
    await waitFor(() => expect(document.activeElement).toBe(code));
    expect(code.getAttribute('autocomplete')).toBe('one-time-code');
    expect(screen.getByText(/Se houver uma conta/)).toBeTruthy();
  });

  it('troca a senha, avisa das sessões e leva ao login', async () => {
    const sent = renderCard(
      fakeBff({ [CODE_ROUTE]: [SENT], [RESET_ROUTE]: [CHANGED] }),
    );

    await askCode();
    await submitReset();

    const alert = await screen.findByRole('alert');
    expect(alert.textContent).toContain('outras sessões foram encerradas');
    await waitFor(() => expect(document.activeElement).toBe(alert));
    expect(
      screen
        .getByRole('link', { name: 'Entrar com a senha nova' })
        .getAttribute('href'),
    ).toBe('/entrar');
    expect(sent.at(-1)?.body).toEqual({
      account: ACCOUNT,
      code: '123456',
      password: GOOD_PASSWORD,
    });
    expect(window.location.href).not.toContain('123456');
  });

  it('avisa quando o fim das outras sessões não foi confirmado', async () => {
    renderCard(
      fakeBff({
        [CODE_ROUTE]: [SENT],
        [RESET_ROUTE]: [{ status: 200, body: { otherSessionsEnded: false } }],
      }),
    );

    await askCode();
    await submitReset();

    expect((await screen.findByRole('alert')).textContent).toContain(
      'não houve confirmação',
    );
  });

  it('não deixa conta, código nem senha fora do corpo quando a rede cai', async () => {
    const stored = vi.spyOn(Storage.prototype, 'setItem');
    const logged = vi.spyOn(console, 'error');
    renderCard(fakeBff({ [CODE_ROUTE]: [SENT], [RESET_ROUTE]: [] }));

    await askCode();
    await submitReset();
    await screen.findByRole('alert');

    const told = JSON.stringify([
      vi.mocked(reportRequestFailure).mock.calls,
      stored.mock.calls,
      logged.mock.calls,
      window.location.href,
    ]);
    expect(reportRequestFailure).toHaveBeenCalled();
    for (const secret of [ACCOUNT, '123456', GOOD_PASSWORD]) {
      expect(told).not.toContain(secret);
    }
    vi.restoreAllMocks();
  });

  it.each([
    [
      'o servidor responde 502',
      [refusal({ status: 502, code: 'identity_unavailable' })],
    ],
    ['a rede cai', []],
  ])('quando %s, avisa que a senha pode já ter trocado', async (_, answers) => {
    renderCard(fakeBff({ [CODE_ROUTE]: [SENT], [RESET_ROUTE]: answers }));

    await askCode();
    await submitReset();

    expect((await screen.findByRole('alert')).textContent).toContain(
      'Não sabemos se a senha foi trocada.',
    );
    expect(
      screen
        .getByRole('link', { name: 'Ir para o login' })
        .getAttribute('href'),
    ).toBe('/entrar');
  });

  it('aceita o código com espaço e diz o que vale para o convite', async () => {
    const sent = renderCard(
      fakeBff({ [CODE_ROUTE]: [SENT], [RESET_ROUTE]: [CHANGED] }),
    );

    await askCode();
    await screen.findByLabelText('Código');
    expect(screen.getByText(/Quem recebeu um convite/)).toBeTruthy();
    await submitReset('123 456');
    await screen.findByRole('alert');

    expect(sent.at(-1)?.body).toMatchObject({ code: '123 456' });
  });

  it('não envia sem o código', async () => {
    const sent = renderCard(fakeBff({ [CODE_ROUTE]: [SENT] }));

    await askCode();
    await submitReset('');

    expect(screen.getByRole('alert').textContent).toContain('Digite o código');
    expect(sent.filter(({ url }) => url === '/auth/password-reset')).toEqual(
      [],
    );
  });

  it.each([
    ['invalid_reset_code', 'O código não confere.'],
    ['reset_code_expired', 'O código venceu.'],
  ])('na recusa %s guarda o código e apaga a senha', async (code, text) => {
    renderCard(
      fakeBff({
        [CODE_ROUTE]: [SENT],
        [RESET_ROUTE]: [refusal({ status: 422, code })],
      }),
    );

    await askCode();
    await submitReset();

    expect((await screen.findByRole('alert')).textContent).toContain(text);
    expect(screen.getByLabelText('Código')).toHaveProperty('value', '123456');
    expect(screen.getByLabelText('Senha nova')).toHaveProperty('value', '');
  });

  it('reenvia o código e conta o que aconteceu', async () => {
    const sent = renderCard(
      fakeBff({
        [CODE_ROUTE]: [
          SENT,
          SENT,
          refusal({ status: 429, code: 'too_many_attempts' }),
        ],
      }),
    );
    await askCode();
    const resend = await screen.findByRole('button', {
      name: 'Reenviar o código',
    });

    fireEvent.click(resend);
    expect(await screen.findByText(/Pedimos um novo código/)).toBeTruthy();
    fireEvent.click(resend);

    expect((await screen.findByRole('alert')).textContent).toContain(
      'tentativas demais',
    );
    expect(screen.queryByText(/Pedimos um novo código/)).toBeNull();
    expect(sent.filter(({ url }) => url.endsWith('/code'))).toHaveLength(3);
  });

  it('mostra a falha ao ler a regra e lê de novo quando a pessoa pede', async () => {
    renderCard(
      fakeBff({
        'GET /auth/sign-in': [
          refusal({ status: 502, code: 'identity_unavailable' }),
          { status: 200, body: SIGN_IN_OPTIONS },
        ],
      }),
    );

    fireEvent.click(
      await screen.findByRole('button', { name: 'Tentar de novo' }),
    );

    expect(await screen.findByLabelText('Usuário ou e-mail')).toBeTruthy();
  });

  it('avisa quando as opções vêm fora do formato', async () => {
    renderCard(fakeBff({ 'GET /auth/sign-in': [{ status: 200, body: {} }] }));

    expect((await screen.findByRole('alert')).textContent).toContain(
      'resposta inesperada',
    );
  });

  it('a página tem título e uma só h1', () => {
    render(<RecoverPasswordPage />, { wrapper: FakeAppConfigProvider });

    expect(metadata.title).toBe('Recuperar a senha');
    expect(screen.getAllByRole('heading', { level: 1 })).toHaveLength(1);
  });
});
