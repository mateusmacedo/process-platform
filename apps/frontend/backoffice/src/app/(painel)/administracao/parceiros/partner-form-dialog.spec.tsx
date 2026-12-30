import { fireEvent, screen, waitFor, within } from '@testing-library/react';

import { fakePartnerApi } from '@/shared/api/partner-api-fake';
import { refusal } from '@/shared/api/process-api-fake';

import {
  COMPANY,
  fillIn,
  listedPartners,
  openDialog,
  pressIn,
  renderPartners,
} from './partners-test-kit';

const CREATE = 'Criar parceiro';
const SAVE = 'Salvar alterações';
const DESCRIPTION = 'Descrição';
const TAKEN_NAME = 'Já existe um parceiro do mesmo tipo com esse nome.';

function openCreation() {
  return openDialog('Novo parceiro');
}

function openEdition() {
  return openDialog('Editar o parceiro Papelaria Aurora');
}

describe('PartnerFormDialog: criar', () => {
  it('cria uma empresa com nome e descrição e a mostra na lista', async () => {
    const { api } = renderPartners({ api: fakePartnerApi() });

    const dialog = await openCreation();
    fillIn(dialog, 'Nome', '  Papelaria Aurora ');
    fillIn(dialog, DESCRIPTION, ' Fornecedora de papel ');
    pressIn(dialog, CREATE);

    expect(
      await screen.findByText('Parceiro "Papelaria Aurora" criado.'),
    ).toBeTruthy();
    await waitFor(() =>
      expect(listedPartners()).toEqual([
        ['Papelaria Aurora', 'Empresa', 'Fornecedora de papel'],
      ]),
    );
    expect(api.creations).toEqual([
      {
        workspaceId: 'w-1',
        type: 'entity',
        name: 'Papelaria Aurora',
        description: 'Fornecedora de papel',
        idempotencyKey: expect.any(String),
      },
    ]);
  });

  it('repete a chave na nova tentativa e troca quando o conteúdo muda', async () => {
    const api = fakePartnerApi();
    api.failNext('createPartner', refusal(503, 'service_unavailable'));
    renderPartners({ api });

    const dialog = await openCreation();
    fillIn(dialog, 'Nome', 'Papelaria Aurora');
    pressIn(dialog, CREATE);
    await within(dialog).findByRole('alert');
    api.failNext('createPartner', refusal(503, 'service_unavailable'));
    pressIn(dialog, CREATE);
    await waitFor(() => expect(api.creations).toHaveLength(2));
    await within(dialog).findByRole('alert');
    fillIn(dialog, 'Nome', 'Papelaria Boreal');
    pressIn(dialog, CREATE);
    await waitFor(() => expect(api.creations).toHaveLength(3));

    const [first, retry, other] = api.creations.map(
      (creation) => creation.idempotencyKey,
    );
    expect(retry).toBe(first);
    expect(other).not.toBe(first);
  });

  it('cria um papel sem descrição pelo Enter do formulário', async () => {
    const { api } = renderPartners({ api: fakePartnerApi() });

    const dialog = await openCreation();
    fillIn(dialog, 'Tipo', 'role');
    fillIn(dialog, 'Nome', 'Banco');
    const form = within(dialog).getByLabelText('Nome').closest('form');
    fireEvent.submit(form as HTMLFormElement);

    await waitFor(() =>
      expect(api.creations).toEqual([
        {
          workspaceId: 'w-1',
          type: 'role',
          name: 'Banco',
          description: undefined,
          idempotencyKey: expect.any(String),
        },
      ]),
    );
  });

  it('sem nome, mostra o motivo no campo e não chama o serviço', async () => {
    const { api } = renderPartners({ api: fakePartnerApi() });

    const dialog = await openCreation();
    expect(
      within(dialog).queryByText('Informe o nome do parceiro.'),
    ).toBeNull();
    pressIn(dialog, CREATE);

    expect(
      await within(dialog).findByText('Informe o nome do parceiro.'),
    ).toBeTruthy();
    expect(
      within(dialog).getByLabelText('Nome').getAttribute('aria-invalid'),
    ).toBe('true');
    expect(api.creations).toHaveLength(0);
  });

  it('com o nome repetido, mostra o motivo no campo até a pessoa mudar o nome', async () => {
    const { api } = renderPartners();

    const dialog = await openCreation();
    fillIn(dialog, 'Nome', 'papelaria aurora');
    pressIn(dialog, CREATE);

    expect(await within(dialog).findByText(TAKEN_NAME)).toBeTruthy();
    expect(within(dialog).getByRole('alert').textContent).toBe(
      'Já existe um parceiro do mesmo tipo com esse nome neste espaço.',
    );
    fillIn(dialog, DESCRIPTION, 'Outra');
    expect(within(dialog).getByText(TAKEN_NAME)).toBeTruthy();
    fillIn(dialog, 'Nome', 'Papelaria Boreal');
    expect(within(dialog).queryByText(TAKEN_NAME)).toBeNull();
    pressIn(dialog, CREATE);

    expect(
      await screen.findByText('Parceiro "Papelaria Boreal" criado.'),
    ).toBeTruthy();
    expect(api.partners()).toHaveLength(3);
  });

  it('aceita no outro tipo o nome que a empresa já tem', async () => {
    renderPartners({ api: fakePartnerApi([COMPANY]) });

    const dialog = await openCreation();
    fillIn(dialog, 'Nome', 'Papelaria Aurora');
    pressIn(dialog, CREATE);
    expect(await within(dialog).findByText(TAKEN_NAME)).toBeTruthy();
    fillIn(dialog, 'Tipo', 'role');
    expect(within(dialog).queryByText(TAKEN_NAME)).toBeNull();
    pressIn(dialog, CREATE);

    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
  });

  it('ignora um tipo que não é de parceiro', async () => {
    renderPartners({ api: fakePartnerApi() });

    const dialog = await openCreation();
    fillIn(dialog, 'Tipo', 'pessoa');

    expect(within(dialog).getByLabelText('Tipo')).toHaveProperty(
      'value',
      'entity',
    );
  });
});

describe('PartnerFormDialog: editar', () => {
  it('abre com os valores do parceiro e o tipo travado', async () => {
    renderPartners();

    const dialog = await openEdition();

    expect(within(dialog).getByLabelText('Nome')).toHaveProperty(
      'value',
      'Papelaria Aurora',
    );
    expect(within(dialog).getByLabelText(DESCRIPTION)).toHaveProperty(
      'value',
      'Fornecedora de papel',
    );
    expect(within(dialog).getByLabelText('Tipo')).toHaveProperty(
      'disabled',
      true,
    );
  });

  it('muda o nome e tira a descrição, com a revisão lida, e guarda as extensões', async () => {
    const { api } = renderPartners({ api: fakePartnerApi([COMPANY]) });

    const dialog = await openEdition();
    fillIn(dialog, 'Nome', 'Aurora Papéis');
    fillIn(dialog, DESCRIPTION, '');
    pressIn(dialog, SAVE);

    expect(
      await screen.findByText('Parceiro "Aurora Papéis" atualizado.'),
    ).toBeTruthy();
    expect(api.changes).toEqual([
      {
        workspaceId: 'w-1',
        partnerId: 'p-1',
        revision: 1,
        name: 'Aurora Papéis',
        description: '',
        idempotencyKey: expect.any(String),
      },
    ]);
    expect(api.partners()[0]).toMatchObject({
      description: null,
      extensionElements: COMPANY.extensionElements,
      revision: 2,
    });
  });

  it('com a revisão velha, explica o motivo e mantém o que a pessoa digitou', async () => {
    const api = fakePartnerApi([COMPANY]);
    api.failNext('changePartner', refusal(412, 'precondition_failed'));
    renderPartners({ api });

    const dialog = await openEdition();
    fillIn(dialog, 'Nome', 'Aurora Papéis');
    pressIn(dialog, SAVE);

    const alert = await within(dialog).findByRole('alert');
    expect(alert.textContent).toContain('mudou em outro lugar');
    expect(within(dialog).getByLabelText('Nome')).toHaveProperty(
      'value',
      'Aurora Papéis',
    );
  });
});
