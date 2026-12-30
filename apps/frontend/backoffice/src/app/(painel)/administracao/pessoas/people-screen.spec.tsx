import {
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from '@testing-library/react';

import { API_ERROR_MESSAGES, failed, succeeded } from '@/shared/api/api-result';

import {
  AdminProviders,
  accessFailure,
  fakeAccessApi,
} from '../access-test-kit';
import PeoplePage from './page';
import { PeopleScreen } from './people-screen';
import { ANA, BIA, CAIO } from './people-test-kit';

function renderScreen(api: ReturnType<typeof fakeAccessApi>) {
  render(
    <AdminProviders>
      <PeopleScreen api={api} />
    </AdminProviders>,
  );
}

function withAdministrators(...people: (typeof ANA)[]) {
  return fakeAccessApi({
    platformAdmins: vi.fn(() => Promise.resolve(succeeded(people))),
  });
}

function searchFor(text: string) {
  fireEvent.change(screen.getByLabelText('Buscar pessoa por nome ou e-mail'), {
    target: { value: text },
  });
  fireEvent.click(screen.getByRole('button', { name: 'Buscar' }));
}

describe('PeopleScreen: quem administra a plataforma', () => {
  it('mostra o carregamento e depois a tabela com o selo de administrador', async () => {
    renderScreen(withAdministrators(ANA, CAIO));

    expect(
      screen.getByText('Carregando quem administra a plataforma…'),
    ).toBeTruthy();
    const table = await screen.findByRole('table', {
      name: 'Pessoas que administram a plataforma',
    });
    expect(within(table).getByText('Ana')).toBeTruthy();
    expect(within(table).getByText('ana@example.com')).toBeTruthy();
    expect(within(table).getAllByText('Administra a plataforma')).toHaveLength(
      2,
    );
    expect(
      within(table).getByRole('button', {
        name: 'Retirar a administração da plataforma de Ana',
      }),
    ).toBeTruthy();
    expect(
      within(table).getByRole('button', {
        name: 'Retirar a administração da plataforma de caio@example.com',
      }),
    ).toBeTruthy();
  });

  it('mostra o estado vazio quando ninguém administra', async () => {
    renderScreen(withAdministrators());

    expect(
      await screen.findByText('Nenhuma pessoa administra a plataforma ainda.'),
    ).toBeTruthy();
    expect(screen.queryByRole('table')).toBeNull();
  });

  it('mostra o erro com a mensagem pronta e carrega de novo ao tentar', async () => {
    const platformAdmins = vi
      .fn()
      .mockResolvedValueOnce(failed({ kind: 'network' }))
      .mockResolvedValueOnce(succeeded([ANA]));
    renderScreen(fakeAccessApi({ platformAdmins }));

    expect((await screen.findByRole('alert')).textContent).toContain(
      API_ERROR_MESSAGES.network,
    );
    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }));

    expect(await screen.findByRole('table')).toBeTruthy();
    expect(platformAdmins).toHaveBeenCalledTimes(2);
  });

  it('mostra a recusa do access quando a sessão não pode listar', async () => {
    renderScreen(
      fakeAccessApi({
        platformAdmins: vi.fn(() =>
          Promise.resolve(
            accessFailure(
              403,
              'Só quem administra a plataforma pode fazer isso',
            ),
          ),
        ),
      }),
    );

    expect((await screen.findByRole('alert')).textContent).toContain(
      'Só quem administra a plataforma pode fazer isso',
    );
  });

  it('monta a página com o título', async () => {
    render(
      <AdminProviders>
        <PeoplePage />
      </AdminProviders>,
    );

    expect(
      screen.getByRole('heading', { name: 'Pessoas', level: 1 }),
    ).toBeTruthy();
    expect(screen.getByRole('heading', { name: 'Criar pessoa' })).toBeTruthy();
  });
});

describe('PeopleScreen: busca de pessoas', () => {
  it('mostra quem a busca achou, com Conceder para quem não administra e Retirar para quem administra', async () => {
    const api = {
      ...withAdministrators(ANA),
      searchPeople: vi.fn(() =>
        Promise.resolve(succeeded({ items: [ANA, BIA], nextCursor: null })),
      ),
    };
    renderScreen(api);
    await screen.findByRole('table');

    searchFor(' a ');

    const table = await screen.findByRole('table', {
      name: 'Resultado da busca',
    });
    expect(api.searchPeople).toHaveBeenCalledWith({
      query: 'a',
      cursor: undefined,
    });
    expect(
      within(table).getByRole('button', {
        name: 'Retirar a administração da plataforma de Ana',
      }),
    ).toBeTruthy();
    expect(
      within(table).getByRole('button', {
        name: 'Conceder a administração da plataforma a Bia Lima',
      }),
    ).toBeTruthy();
  });

  it('avisa quando ninguém foi encontrado e volta aos administradores', async () => {
    renderScreen(withAdministrators(ANA));
    await screen.findByRole('table');

    searchFor('zzz');

    expect(await screen.findByText('Ninguém encontrado.')).toBeTruthy();
    fireEvent.click(
      screen.getByRole('button', { name: 'Voltar aos administradores' }),
    );
    expect(
      await screen.findByRole('table', {
        name: 'Pessoas que administram a plataforma',
      }),
    ).toBeTruthy();
  });

  it('acumula as páginas ao mostrar mais', async () => {
    const searchPeople = vi
      .fn()
      .mockResolvedValueOnce(succeeded({ items: [ANA], nextCursor: 'c-2' }))
      .mockResolvedValueOnce(succeeded({ items: [BIA], nextCursor: null }));
    renderScreen(fakeAccessApi({ searchPeople }));
    await screen.findByText('Nenhuma pessoa administra a plataforma ainda.');

    searchFor('example');
    fireEvent.click(
      await screen.findByRole('button', { name: 'Carregar mais' }),
    );

    expect(await screen.findByText('Bia Lima')).toBeTruthy();
    expect(screen.getByText('Ana')).toBeTruthy();
    expect(searchPeople).toHaveBeenLastCalledWith({
      query: 'example',
      cursor: 'c-2',
    });
    expect(screen.queryByRole('button', { name: 'Carregar mais' })).toBeNull();
  });

  it('mostra o erro da busca sem trocar a tabela', async () => {
    const api = {
      ...withAdministrators(ANA),
      searchPeople: vi.fn(() =>
        Promise.resolve(accessFailure(403, 'Sem permissão para buscar')),
      ),
    };
    renderScreen(api);
    await screen.findByRole('table');

    searchFor('ana');

    expect((await screen.findByRole('alert')).textContent).toBe(
      'Sem permissão para buscar',
    );
    expect(
      screen.getByRole('table', {
        name: 'Pessoas que administram a plataforma',
      }),
    ).toBeTruthy();
  });

  it('atualiza o selo da pessoa depois de conceder a administração', async () => {
    const platformAdmins = vi
      .fn()
      .mockResolvedValueOnce(succeeded([ANA]))
      .mockResolvedValueOnce(succeeded([ANA, BIA]));
    const api = fakeAccessApi({
      platformAdmins,
      searchPeople: vi.fn(() =>
        Promise.resolve(succeeded({ items: [BIA], nextCursor: null })),
      ),
    });
    renderScreen(api);
    await screen.findByRole('table');
    searchFor('bia');

    fireEvent.click(
      await screen.findByRole('button', {
        name: 'Conceder a administração da plataforma a Bia Lima',
      }),
    );

    await waitFor(() =>
      expect(api.grantPlatformAdmin).toHaveBeenCalledWith({
        personId: 'p-bia',
        idempotencyKey: expect.any(String),
      }),
    );
    expect(
      await screen.findByRole('button', {
        name: 'Retirar a administração da plataforma de Bia Lima',
      }),
    ).toBeTruthy();
    expect(platformAdmins).toHaveBeenCalledTimes(2);
  });

  it('mostra o selo Inativa na linha da busca depois de desativar, e o tira ao reativar', async () => {
    const api = fakeAccessApi({
      platformAdmins: vi.fn(() => Promise.resolve(succeeded([ANA]))),
      searchPeople: vi.fn(() =>
        Promise.resolve(succeeded({ items: [BIA], nextCursor: null })),
      ),
    });
    renderScreen(api);
    await screen.findByRole('table');
    searchFor('bia');

    fireEvent.click(
      await screen.findByRole('button', { name: 'Desativar Bia Lima' }),
    );
    const dialog = await screen.findByRole('dialog');
    fireEvent.click(within(dialog).getByRole('button', { name: 'Desativar' }));

    expect(
      await screen.findByRole('button', { name: 'Reativar Bia Lima' }),
    ).toBeTruthy();
    expect(screen.getByText('Inativa')).toBeTruthy();
    expect(api.searchPeople).toHaveBeenCalledTimes(1);

    fireEvent.click(screen.getByRole('button', { name: 'Reativar Bia Lima' }));

    expect(
      await screen.findByRole('button', { name: 'Desativar Bia Lima' }),
    ).toBeTruthy();
    expect(screen.queryByText('Inativa')).toBeNull();
  });
});
