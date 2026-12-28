import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { renderToString } from 'react-dom/server';

import {
  FakeAppConfigProvider,
  fakeAppConfig,
} from '@/core/config/app-config-fake';
import { reportRequestFailure } from '@/shared/api/client-events';

import { SignInCard } from './sign-in-card';
import { type FakeBff, fakeBff, refusal } from './sign-in-test-kit';

vi.mock('@/shared/api/client-events', () => ({
  reportRequestFailure: vi.fn(),
}));

vi.mock('next/navigation', () => ({
  useSearchParams: () => new URLSearchParams(window.location.search),
}));

const ACCOUNT = 'conta.sigilosa';

function renderAt(address: string, bff: FakeBff = fakeBff({})) {
  window.history.replaceState({}, '', address);
  const navigate = vi.fn();
  render(<SignInCard api={bff.api} navigate={navigate} />, {
    wrapper: FakeAppConfigProvider,
  });
  return { navigate, sent: bff.sent };
}

async function typeCredentials() {
  const account = await screen.findByLabelText('Usuário ou e-mail');
  fireEvent.change(account, { target: { value: ACCOUNT } });
  fireEvent.change(screen.getByLabelText('Senha'), {
    target: { value: 'Segredo-1' },
  });
  fireEvent.click(screen.getByRole('button', { name: 'Entrar' }));
}

afterEach(() => {
  window.history.replaceState({}, '', '/');
});

describe('SignInCard no HTML do servidor', () => {
  it('ainda não tem os campos, que o React não ouviria', () => {
    const html = renderToString(
      <FakeAppConfigProvider>
        <SignInCard api={fakeBff({}).api} />
      </FakeAppConfigProvider>,
    );

    expect(html).toContain('Carregando…');
    expect(html).not.toContain('<input');
  });
});

describe('SignInCard pela tela do painel', () => {
  it('mostra o formulário com o foco no usuário e os campos identificados', async () => {
    renderAt('/entrar');

    const account = await screen.findByLabelText('Usuário ou e-mail');

    await waitFor(() => expect(document.activeElement).toBe(account));
    expect(account.getAttribute('autocomplete')).toBe('username');
    expect(screen.getByLabelText('Senha').getAttribute('autocomplete')).toBe(
      'current-password',
    );
    expect(
      screen
        .getByRole('link', { name: 'Esqueci a senha' })
        .getAttribute('href'),
    ).toBe('/entrar/recuperar-senha');
    expect(
      screen.getByRole('heading', { level: 1, name: fakeAppConfig.appName }),
    ).toBeTruthy();
  });

  it('mostra o formulário sem ler nada do BFF antes', () => {
    const { sent } = renderAt('/entrar');

    expect(screen.getByRole('button', { name: 'Entrar' })).toBeTruthy();
    expect(sent).toEqual([]);
  });

  it('mostra e esconde a senha', async () => {
    renderAt('/entrar');
    const password = await screen.findByLabelText('Senha');
    const toggle = screen.getByRole('button', {
      name: 'Mostrar o campo Senha',
    });

    fireEvent.click(toggle);

    expect(password.getAttribute('type')).toBe('text');
    expect(toggle.getAttribute('aria-pressed')).toBe('true');
  });

  it('entra e carrega a página pedida, só se ela for do painel', async () => {
    const bff = fakeBff({
      'POST /auth/sign-in': [
        {
          status: 200,
          body: { status: 'signed_in', returnTo: '//evil.example' },
        },
      ],
    });
    const { navigate, sent } = renderAt(
      '/entrar?returnTo=%2Fquadro%3Fcard%3D1',
      bff,
    );

    await typeCredentials();

    await waitFor(() => expect(navigate).toHaveBeenCalledWith('/'));
    expect(sent.at(-1)?.body).toEqual({
      account: ACCOUNT,
      password: 'Segredo-1',
      returnTo: '/quadro?card=1',
    });
    expect(screen.getByRole('button', { name: /Entrando/ })).toHaveProperty(
      'disabled',
      true,
    );
  });

  it('com a senha temporária, leva à senha nova com o caminho de volta', async () => {
    const bff = fakeBff({
      'POST /auth/sign-in': [
        { status: 200, body: { status: 'new_password_required' } },
      ],
    });
    const { navigate } = renderAt('/entrar?returnTo=%2Fquadro', bff);

    await typeCredentials();

    await waitFor(() =>
      expect(navigate).toHaveBeenCalledWith(
        '/entrar/nova-senha?returnTo=%2Fquadro',
      ),
    );
  });

  it('na recusa, leva o foco ao erro, guarda o usuário e apaga a senha', async () => {
    const bff = fakeBff({
      'POST /auth/sign-in': [
        refusal({ status: 401, code: 'invalid_credentials' }),
      ],
    });
    const { navigate } = renderAt('/entrar', bff);

    await typeCredentials();

    const alert = await screen.findByRole('alert');
    expect(alert.textContent).toContain('Usuário ou senha incorretos.');
    await waitFor(() => expect(document.activeElement).toBe(alert));
    expect(screen.getByLabelText('Usuário ou e-mail')).toHaveProperty(
      'value',
      ACCOUNT,
    );
    expect(screen.getByLabelText('Senha')).toHaveProperty('value', '');
    expect(navigate).not.toHaveBeenCalled();
  });

  it.each([
    ['account_inactive', 403, 'Esta conta está desativada.'],
    ['temporary_password_expired', 403, 'A senha temporária venceu.'],
    ['password_reset_required', 403, 'é preciso recuperar a senha'],
    ['too_many_attempts', 429, 'Houve tentativas demais.'],
    ['identity_unavailable', 502, 'O serviço de identidade não respondeu.'],
    ['forbidden', 403, 'O pedido foi recusado.'],
    ['invalid_input', 400, 'fora do limite'],
    ['payload_too_large', 413, 'fora do limite'],
    ['outro', 500, 'O servidor encontrou um problema.'],
  ])('explica a recusa %s', async (code, status, text) => {
    renderAt(
      '/entrar',
      fakeBff({ 'POST /auth/sign-in': [refusal({ status, code })] }),
    );

    await typeCredentials();

    expect((await screen.findByRole('alert')).textContent).toContain(text);
  });

  it('avisa quando a resposta vem fora do formato', async () => {
    renderAt(
      '/entrar',
      fakeBff({ 'POST /auth/sign-in': [{ status: 200, body: {} }] }),
    );

    await typeCredentials();

    expect((await screen.findByRole('alert')).textContent).toBe(
      'O servidor deu uma resposta inesperada.',
    );
  });

  it('avisa quando a rede cai', async () => {
    renderAt('/entrar', fakeBff({ 'POST /auth/sign-in': [] }));

    await typeCredentials();

    expect((await screen.findByRole('alert')).textContent).toContain(
      'Confira a conexão',
    );
  });

  it.each([
    ['entra', [{ status: 200, body: { status: 'signed_in', returnTo: '/' } }]],
    ['fica sem rede', []],
  ])(
    'não deixa conta nem senha fora do corpo quando %s',
    async (_, answers) => {
      const stored = vi.spyOn(Storage.prototype, 'setItem');
      const logged = (['log', 'info', 'warn', 'error', 'debug'] as const).map(
        (level) => vi.spyOn(console, level),
      );
      const { sent, navigate } = renderAt(
        '/entrar',
        fakeBff({ 'POST /auth/sign-in': answers }),
      );

      await typeCredentials();
      await waitFor(() =>
        expect(
          navigate.mock.calls.length + screen.queryAllByRole('alert').length,
        ).toBeGreaterThan(0),
      );

      const told = JSON.stringify([
        sent.map(({ url }) => url),
        navigate.mock.calls,
        vi.mocked(reportRequestFailure).mock.calls,
        stored.mock.calls,
        logged.flatMap((spy) => spy.mock.calls),
        window.location.href,
      ]);
      expect(told).not.toContain(ACCOUNT);
      expect(told).not.toContain('Segredo-1');
      vi.restoreAllMocks();
    },
  );
});
