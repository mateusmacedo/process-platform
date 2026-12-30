import { fireEvent, screen, waitFor } from '@testing-library/react';

import { failed } from '@/shared/api/api-result';
import { fakePartnerApi } from '@/shared/api/partner-api-fake';
import { refusal } from '@/shared/api/process-api-fake';

import {
  COMPANY,
  listedPartners,
  openDialog,
  pressIn,
  ROLE,
  renderPartners,
} from './partners-test-kit';

const NEW_PARTNER = 'Novo parceiro';
const COMPANY_ROW = ['Papelaria Aurora', 'Empresa', 'Fornecedora de papel'];
const ROLE_ROW = ['Banco', 'Papel', 'Sem descrição'];

function filterBy(type: string) {
  fireEvent.change(screen.getByLabelText('Filtrar por tipo'), {
    target: { value: type },
  });
}

describe('PartnersScreen', () => {
  it('lista os parceiros do espaço com nome, tipo e descrição', async () => {
    renderPartners();

    await waitFor(() =>
      expect(listedPartners()).toEqual([COMPANY_ROW, ROLE_ROW]),
    );
  });

  it('filtra a lista por tipo e volta a mostrar todos', async () => {
    renderPartners();
    await screen.findByRole('table');

    filterBy('role');
    await waitFor(() => expect(listedPartners()).toEqual([ROLE_ROW]));
    filterBy('');

    await waitFor(() =>
      expect(listedPartners()).toEqual([COMPANY_ROW, ROLE_ROW]),
    );
  });

  it('pede só os parceiros do workspace ativo, com o tipo escolhido', async () => {
    const api = fakePartnerApi([COMPANY]);
    const list = vi.spyOn(api, 'listPartners');
    renderPartners({ api });
    await screen.findByRole('table');

    filterBy('entity');

    await waitFor(() =>
      expect(list).toHaveBeenLastCalledWith({
        workspaceId: 'w-1',
        type: 'entity',
      }),
    );
    expect(list).toHaveBeenNthCalledWith(1, {
      workspaceId: 'w-1',
      type: undefined,
    });
  });

  it('mostra o carregamento enquanto a lista não chega', () => {
    const api = fakePartnerApi();
    vi.spyOn(api, 'listPartners').mockReturnValue(new Promise(() => undefined));
    renderPartners({ api });

    expect(screen.getByText('Carregando os parceiros…')).toBeTruthy();
    expect(screen.queryByRole('button', { name: NEW_PARTNER })).toBeNull();
  });

  it('sem parceiros, diz que não há nenhum e oferece criar o primeiro', async () => {
    renderPartners({ api: fakePartnerApi() });

    expect(await screen.findByText('Nenhum parceiro cadastrado.')).toBeTruthy();
    expect(screen.getAllByRole('button', { name: NEW_PARTNER })).toHaveLength(
      1,
    );
  });

  it('sem parceiros do tipo escolhido, diz isso e mantém o filtro', async () => {
    renderPartners({ api: fakePartnerApi([COMPANY]) });
    await screen.findByRole('table');

    filterBy('role');

    expect(await screen.findByText('Nenhum parceiro deste tipo.')).toBeTruthy();
    expect(screen.getByLabelText('Filtrar por tipo')).toHaveProperty(
      'value',
      'role',
    );
  });

  it('mostra a falha da leitura e lê de novo com "Tentar de novo"', async () => {
    const api = fakePartnerApi([COMPANY]);
    api.failNext('listPartners', failed({ kind: 'server', status: 500 }));
    renderPartners({ api });

    const alert = await screen.findByRole('alert');
    expect(alert.textContent).toContain('O servidor encontrou um problema.');
    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }));

    await waitFor(() => expect(listedPartners()).toEqual([COMPANY_ROW]));
  });

  it('sem workspace ativo, pede para escolher um e não lê nada', () => {
    const api = fakePartnerApi([COMPANY]);
    const list = vi.spyOn(api, 'listPartners');
    renderPartners({ api, workspaceId: null });

    expect(
      screen.getByText('Escolha um espaço de trabalho para ver os parceiros.'),
    ).toBeTruthy();
    expect(list).not.toHaveBeenCalled();
  });
});

describe('PartnersScreen: remover', () => {
  const REMOVE_COMPANY = 'Remover o parceiro Papelaria Aurora';

  it('remove o parceiro com a revisão lida e tira a linha da lista', async () => {
    const { api } = renderPartners();

    const dialog = await openDialog(REMOVE_COMPANY);
    expect(dialog.textContent).toContain('sairá do espaço');
    pressIn(dialog, 'Remover');

    expect(
      await screen.findByText('Parceiro "Papelaria Aurora" removido.'),
    ).toBeTruthy();
    await waitFor(() => expect(listedPartners()).toEqual([ROLE_ROW]));
    expect(api.removals).toEqual([
      {
        workspaceId: 'w-1',
        partnerId: 'p-1',
        revision: 1,
        idempotencyKey: expect.any(String),
      },
    ]);
  });

  it('recusada, explica o motivo e mantém a janela aberta e o parceiro na lista', async () => {
    const api = fakePartnerApi([COMPANY, ROLE]);
    api.failNext('removePartner', refusal(412, 'precondition_failed'));
    renderPartners({ api });

    const dialog = await openDialog(REMOVE_COMPANY);
    pressIn(dialog, 'Remover');

    const alert = await screen.findByRole('alert');
    expect(alert.textContent).toBe(
      'Este parceiro mudou em outro lugar depois que você o abriu. Feche e abra de novo.',
    );
    expect(screen.getByRole('dialog')).toBeTruthy();
    expect(api.partners()).toHaveLength(2);
  });

  it('repete a chave quando a pessoa tenta remover de novo', async () => {
    const { api } = renderPartners();
    api.failNext('removePartner', refusal(503, 'service_unavailable'));

    const dialog = await openDialog(REMOVE_COMPANY);
    pressIn(dialog, 'Remover');
    await screen.findByRole('alert');
    pressIn(dialog, 'Remover');
    await waitFor(() => expect(api.removals).toHaveLength(2));

    const [first, retry] = api.removals;
    expect(retry?.idempotencyKey).toBe(first?.idempotencyKey);
  });

  it('cancelar não remove nada', async () => {
    const { api } = renderPartners();

    pressIn(await openDialog(REMOVE_COMPANY), 'Cancelar');

    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
    expect(api.removals).toHaveLength(0);
  });
});
