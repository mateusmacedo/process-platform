import { fireEvent, screen, waitFor, within } from '@testing-library/react';

import { failed } from '@/shared/api/api-result';
import { fakePartnerApi } from '@/shared/api/partner-api-fake';
import type { UsingProcess } from '@/shared/api/partner-contract';

import {
  COMPANY,
  openDialog,
  pressIn,
  ROLE,
  renderPartners,
} from './partners-test-kit';

const SHOW_USAGE = 'Onde é usado o parceiro Papelaria Aurora';
const REMOVE_COMPANY = 'Remover o parceiro Papelaria Aurora';
const USES: readonly UsingProcess[] = [
  { processId: 'process-1', name: 'Comprar', versions: [1, 2, 4] },
  { processId: 'process 7', name: 'Vender', versions: [3] },
];

function usedPartnerApi() {
  const api = fakePartnerApi([COMPANY, ROLE]);
  api.markUsed(COMPANY.partnerId, USES);
  return api;
}

/**
 * Faz toda leitura do parceiro falhar, até o `mockRestore`.
 *
 * WHY: o `CModal` monta o conteúdo duas vezes (o portal entra depois do primeiro desenho), e a falha de uma leitura só
 * (`failNext`) seria gasta pela montagem que é descartada.
 */
function failReads(api: ReturnType<typeof usedPartnerApi>) {
  return vi
    .spyOn(api, 'readPartner')
    .mockResolvedValue(failed({ kind: 'server', status: 500 }));
}

async function listedUses(dialog: HTMLElement): Promise<(string | null)[]> {
  const list = await within(dialog).findByRole('list', {
    name: 'Processos que usam o parceiro',
  });
  return within(list)
    .getAllByRole('listitem')
    .map((item) => item.textContent);
}

describe('PartnersScreen: onde o parceiro é usado', () => {
  it('lista os processos e as versões, com o caminho para cada um no editor', async () => {
    renderPartners({
      api: usedPartnerApi(),
      permissions: ['workspace:manage', 'processes:read'],
    });

    const dialog = await openDialog(SHOW_USAGE);

    expect(await listedUses(dialog)).toEqual([
      'Comprar, versões 1, 2 e 4',
      'Vender, versão 3',
    ]);
    const links = within(dialog).getAllByRole('link');
    expect(links.map((link) => link.getAttribute('href'))).toEqual([
      '/processos?processo=process-1&espaco=w-1',
      '/processos?processo=process+7&espaco=w-1',
    ]);
    pressIn(dialog, 'Fechar');
    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
  });

  it('sem a permissão de ler processos, mostra o nome sem o caminho', async () => {
    renderPartners({ api: usedPartnerApi() });

    const dialog = await openDialog(SHOW_USAGE);

    expect(await listedUses(dialog)).toHaveLength(2);
    expect(within(dialog).queryByRole('link')).toBeNull();
  });

  it('diz que nenhuma versão publicada o usa', async () => {
    renderPartners();

    const dialog = await openDialog(SHOW_USAGE);

    expect(
      await within(dialog).findByText(
        'Nenhuma versão publicada de processo usa este parceiro.',
      ),
    ).toBeTruthy();
  });

  it('mostra a espera pela leitura', async () => {
    const api = usedPartnerApi();
    vi.spyOn(api, 'readPartner').mockReturnValue(new Promise(() => undefined));
    renderPartners({ api });

    const dialog = await openDialog(SHOW_USAGE);

    expect(
      within(dialog).getByText('Lendo os processos que usam o parceiro…'),
    ).toBeTruthy();
  });

  it('mostra a falha da leitura, sem dizer que ninguém o usa, e lê de novo a pedido', async () => {
    const api = usedPartnerApi();
    const failingReads = failReads(api);
    renderPartners({ api });

    const dialog = await openDialog(SHOW_USAGE);
    const alert = await within(dialog).findByRole('alert');
    expect(alert.textContent).toContain(
      'Não foi possível ler os processos que usam o parceiro.',
    );
    failingReads.mockRestore();
    fireEvent.click(
      within(alert).getByRole('button', { name: 'Tentar de novo' }),
    );

    expect(await listedUses(dialog)).toHaveLength(2);
  });
});

describe('PartnersScreen: remover o parceiro em uso', () => {
  it('recusa com o motivo e a lista dos processos, e mantém o parceiro', async () => {
    const { api } = renderPartners({ api: usedPartnerApi() });

    const dialog = await openDialog(REMOVE_COMPANY);
    pressIn(dialog, 'Remover');

    expect((await within(dialog).findByRole('alert')).textContent).toBe(
      'Este parceiro não pode sair, porque versões publicadas de processos o usam.',
    );
    expect(await listedUses(dialog)).toEqual([
      'Comprar, versões 1, 2 e 4',
      'Vender, versão 3',
    ]);
    expect(api.partners()).toHaveLength(2);
  });

  it('outra recusa não mostra os processos', async () => {
    const api = usedPartnerApi();
    api.failNext('removePartner', failed({ kind: 'network' }));
    const read = vi.spyOn(api, 'readPartner');
    renderPartners({ api });

    const dialog = await openDialog(REMOVE_COMPANY);
    pressIn(dialog, 'Remover');

    expect(await within(dialog).findByRole('alert')).toBeTruthy();
    expect(read).not.toHaveBeenCalled();
  });
});
