import { fireEvent, render, screen } from '@testing-library/react';

import type { Me } from '@/shared/api/access-contract';
import { type ApiResult, failed, succeeded } from '@/shared/api/api-result';

import {
  AdminProviders,
  accessFailure,
  fakeAccessApi,
  LEGAL,
  ME,
} from '../administracao/access-test-kit';
import ProfilePage from './page';
import { ProfileScreen } from './profile-screen';

function apiAnswering(me: Me) {
  return fakeAccessApi({ me: vi.fn(async () => succeeded(me)) });
}

describe('ProfileScreen', () => {
  it('mostra o carregando enquanto o perfil não chega', () => {
    const api = fakeAccessApi({
      me: vi.fn(() => new Promise<ApiResult<Me>>(() => {})),
    });

    render(
      <AdminProviders>
        <ProfileScreen api={api} />
      </AdminProviders>,
    );

    expect(screen.getByText('Carregando seu perfil…')).toBeTruthy();
  });

  it('mostra nome, e-mail e as permissões em cada espaço', async () => {
    const me: Me = {
      ...ME,
      workspaces: [
        { ...LEGAL, permissions: ['boards:read', 'members:manage'] },
        { id: 'w-2', name: 'Vendas', permissions: [] },
      ],
    };

    render(
      <AdminProviders>
        <ProfileScreen api={apiAnswering(me)} />
      </AdminProviders>,
    );

    expect(await screen.findByText('ana@example.com')).toBeTruthy();
    expect(screen.getByText('Ana')).toBeTruthy();
    expect(screen.getByText('Jurídico')).toBeTruthy();
    expect(screen.getByText('Ver quadros, Gerenciar membros')).toBeTruthy();
    expect(screen.getByText('Vendas')).toBeTruthy();
    expect(screen.getByText('Sem permissões neste espaço.')).toBeTruthy();
    expect(screen.queryByText('Administra a plataforma')).toBeNull();
  });

  it('avisa quando a pessoa administra a plataforma', async () => {
    render(
      <AdminProviders>
        <ProfileScreen api={apiAnswering({ ...ME, platformAdmin: true })} />
      </AdminProviders>,
    );

    expect(await screen.findByText('Administra a plataforma')).toBeTruthy();
  });

  it('sem nome usa o e-mail e sem e-mail diz que não foi informado', async () => {
    render(
      <AdminProviders>
        <ProfileScreen api={apiAnswering({ ...ME, name: '', email: '' })} />
      </AdminProviders>,
    );

    expect(await screen.findByText('Pessoa sem nome')).toBeTruthy();
    expect(screen.getByText('Não informado')).toBeTruthy();
  });

  it('sem espaços, diz que a pessoa não participa de nenhum', async () => {
    render(
      <AdminProviders>
        <ProfileScreen api={apiAnswering({ ...ME, workspaces: [] })} />
      </AdminProviders>,
    );

    expect(
      await screen.findByText(
        'Você ainda não participa de nenhum espaço de trabalho.',
      ),
    ).toBeTruthy();
    expect(screen.getByText('ana@example.com')).toBeTruthy();
  });

  it('mostra a mensagem do erro e tenta de novo', async () => {
    const me = vi
      .fn()
      .mockResolvedValueOnce(accessFailure(403, 'Sem permissão'))
      .mockResolvedValueOnce(succeeded(ME));
    render(
      <AdminProviders>
        <ProfileScreen api={fakeAccessApi({ me })} />
      </AdminProviders>,
    );

    expect((await screen.findByRole('alert')).textContent).toContain(
      'Sem permissão',
    );
    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }));

    expect(await screen.findByText('ana@example.com')).toBeTruthy();
    expect(me).toHaveBeenCalledTimes(2);
  });

  it('mostra a mensagem padrão numa falha de rede', async () => {
    const api = fakeAccessApi({
      me: vi.fn(async () => failed({ kind: 'network' })),
    });

    render(
      <AdminProviders>
        <ProfileScreen api={api} />
      </AdminProviders>,
    );

    expect((await screen.findByRole('alert')).textContent).toContain(
      'Não foi possível',
    );
  });

  it('leva à tela do painel que troca a senha', async () => {
    render(
      <AdminProviders>
        <ProfileScreen api={apiAnswering(ME)} />
      </AdminProviders>,
    );

    const link = await screen.findByRole('link', { name: 'Trocar a senha' });

    expect(link.getAttribute('href')).toBe('/entrar/recuperar-senha');
    expect(screen.queryByText(/provedor de identidade/)).toBeNull();
  });
});

describe('ProfilePage', () => {
  it('tem o título da página', () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(async () => new Response('{}', { status: 200 })),
    );

    render(
      <AdminProviders>
        <ProfilePage />
      </AdminProviders>,
    );

    expect(screen.getByRole('heading', { name: 'Perfil' })).toBeTruthy();
    vi.unstubAllGlobals();
  });
});
