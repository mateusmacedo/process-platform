import { fireEvent, render, screen, within } from '@testing-library/react';

import { succeeded } from '@/shared/api/api-result';

import {
  AdminProviders,
  DIRECTORY_DETAILS,
  LEGAL_DETAILS,
  sessionWith,
} from '../access-test-kit';
import {
  accessWithFailingWrites,
  keysSentByRetry,
  SOME_KEY,
} from '../wire-access-test-kit';
import { InvitePerson } from './espaco/invite-person';
import { WorkspaceScreen } from './espaco/workspace-screen';
import { WorkspacesScreen } from './workspaces-screen';

vi.mock('next/navigation', () => ({
  useSearchParams: () => new URLSearchParams('id=w-1'),
  useRouter: () => ({ push: () => undefined }),
}));

const CAIO = {
  id: 'p-caio',
  name: 'Caio',
  email: 'caio@example.com',
  active: true,
};

const EVERYTHING = {
  ...DIRECTORY_DETAILS,
  permissions: ['workspace:manage', 'members:manage', 'roles:manage'],
};

async function renderWorkspace() {
  const wire = accessWithFailingWrites({
    workspace: vi.fn(async () => succeeded(EVERYTHING)),
    searchPeople: vi.fn(async () =>
      succeeded({ items: [CAIO], nextCursor: null }),
    ),
  });
  render(
    <AdminProviders session={sessionWith()}>
      <WorkspaceScreen api={wire.api} />
    </AdminProviders>,
  );
  await screen.findByRole('heading', { name: 'Jurídico' });
  return wire;
}

function click(name: string | RegExp): void {
  fireEvent.click(screen.getByRole('button', { name }));
}

function openTab(name: string): void {
  fireEvent.click(screen.getByRole('tab', { name }));
}

async function openDialog(opener: string): Promise<HTMLElement> {
  click(opener);
  return screen.findByRole('dialog');
}

function inside(dialog: HTMLElement, name: string | RegExp) {
  return () => within(dialog).getByRole('button', { name });
}

function type(dialog: HTMLElement, label: string, value: string): void {
  fireEvent.change(within(dialog).getByLabelText(label), {
    target: { value },
  });
}

describe('espaços: a nova tentativa repete a chave', () => {
  it('ao criar o espaço', async () => {
    const wire = accessWithFailingWrites();
    render(
      <AdminProviders session={sessionWith({ platformAdmin: true })}>
        <WorkspacesScreen api={wire.api} />
      </AdminProviders>,
    );
    fireEvent.change(screen.getByLabelText('Novo espaço de trabalho'), {
      target: { value: 'Vendas' },
    });

    const keys = await keysSentByRetry({
      button: () => screen.getByRole('button', { name: /^Cria/ }),
      sentKeys: wire.sentKeys,
    });
    expect(keys).toEqual([SOME_KEY, keys[0]]);
  });

  it('ao renomear o espaço', async () => {
    const { sentKeys } = await renderWorkspace();
    const dialog = await openDialog('Renomear espaço');
    type(dialog, 'Nome do espaço', 'Contencioso');

    const keys = await keysSentByRetry({
      button: inside(dialog, /Salvar nome|Salvando/),
      sentKeys,
    });
    expect(keys).toEqual([SOME_KEY, keys[0]]);
  });

  it('ao excluir o espaço', async () => {
    const { sentKeys } = await renderWorkspace();
    const dialog = await openDialog('Excluir espaço');

    const keys = await keysSentByRetry({
      button: inside(dialog, /Excluir espaço|Excluindo/),
      sentKeys,
    });
    expect(keys).toEqual([SOME_KEY, keys[0]]);
  });

  it('ao incluir um membro', async () => {
    const { sentKeys } = await renderWorkspace();
    fireEvent.change(
      screen.getByLabelText('Buscar pessoa por nome ou e-mail'),
      { target: { value: 'caio' } },
    );
    click('Buscar');
    const found = await screen.findByRole('list', {
      name: 'Pessoas encontradas',
    });
    fireEvent.click(within(found).getByRole('button', { name: /Caio/ }));
    fireEvent.click(screen.getByLabelText('Leitor'));

    const keys = await keysSentByRetry({
      button: () =>
        screen.getByRole('button', { name: /Adicionar ao espaço|Adicionando/ }),
      sentKeys,
    });
    expect(keys).toEqual([SOME_KEY, keys[0]]);
  });

  it('ao remover um membro', async () => {
    const { sentKeys } = await renderWorkspace();
    const dialog = await openDialog('Remover Ana');

    const keys = await keysSentByRetry({
      button: inside(dialog, /^Remov/),
      sentKeys,
    });
    expect(keys).toEqual([SOME_KEY, keys[0]]);
  });

  it('ao gravar os atributos de um membro', async () => {
    const { sentKeys } = await renderWorkspace();
    const dialog = await openDialog('Editar os atributos de Ana');
    type(dialog, 'Valor do atributo 1', 'Norte');

    const keys = await keysSentByRetry({
      button: inside(dialog, /Salvar atributos|Salvando/),
      sentKeys,
    });
    expect(keys).toEqual([SOME_KEY, keys[0]]);
  });

  it('ao criar um papel', async () => {
    const { sentKeys } = await renderWorkspace();
    openTab('Papéis');
    const dialog = await openDialog('Novo papel');
    fireEvent.change(await within(dialog).findByLabelText('Nome do papel'), {
      target: { value: 'Auditor' },
    });
    fireEvent.click(within(dialog).getByLabelText('Ver quadros'));

    const keys = await keysSentByRetry({
      button: inside(dialog, /Salvar papel|Salvando/),
      sentKeys,
    });
    expect(keys).toEqual([SOME_KEY, keys[0]]);
  });

  it('ao alterar um papel', async () => {
    const { sentKeys } = await renderWorkspace();
    openTab('Papéis');
    const dialog = await openDialog('Editar o papel Leitor');
    fireEvent.click(within(dialog).getByLabelText('Gerenciar papéis'));

    const keys = await keysSentByRetry({
      button: inside(dialog, /Salvar papel|Salvando/),
      sentKeys,
    });
    expect(keys).toEqual([SOME_KEY, keys[0]]);
  });

  it('ao excluir um papel', async () => {
    const { sentKeys } = await renderWorkspace();
    openTab('Papéis');
    const dialog = await openDialog('Excluir o papel Leitor');

    const keys = await keysSentByRetry({
      button: inside(dialog, /Excluir papel|Excluindo/),
      sentKeys,
    });
    expect(keys).toEqual([SOME_KEY, keys[0]]);
  });

  it('ao criar um agrupamento', async () => {
    const { sentKeys } = await renderWorkspace();
    openTab('Diretório');
    const dialog = await openDialog('Novo grupo, cargo ou unidade');
    type(dialog, 'Nome', 'Norte');

    const keys = await keysSentByRetry({
      button: inside(dialog, /^(Criar|Criando)/),
      sentKeys,
    });
    expect(keys).toEqual([SOME_KEY, keys[0]]);
  });

  it('ao alterar um agrupamento', async () => {
    const { sentKeys } = await renderWorkspace();
    openTab('Diretório');
    const dialog = await openDialog('Editar o grupo Compras');
    type(dialog, 'Nome', 'Suprimentos');

    const keys = await keysSentByRetry({
      button: inside(dialog, /Salvar alterações|Salvando/),
      sentKeys,
    });
    expect(keys).toEqual([SOME_KEY, keys[0]]);
  });

  it('ao excluir um agrupamento', async () => {
    const { sentKeys } = await renderWorkspace();
    openTab('Diretório');
    const dialog = await openDialog('Excluir a unidade Sul');

    const keys = await keysSentByRetry({
      button: inside(dialog, /Excluir unidade|Excluindo/),
      sentKeys,
    });
    expect(keys).toEqual([SOME_KEY, keys[0]]);
  });

  it('ao convidar uma pessoa', async () => {
    const wire = accessWithFailingWrites();
    render(
      <AdminProviders>
        <InvitePerson
          api={wire.api}
          onInvited={() => undefined}
          workspace={LEGAL_DETAILS}
        />
      </AdminProviders>,
    );
    click('Convidar pessoa');
    fireEvent.change(screen.getByLabelText('E-mail'), {
      target: { value: 'nova@example.com' },
    });
    fireEvent.change(screen.getByLabelText('Papel'), {
      target: { value: 'r-reader' },
    });

    const keys = await keysSentByRetry({
      button: () =>
        screen.getByRole('button', { name: /Enviar convite|Enviando/ }),
      sentKeys: wire.sentKeys,
    });
    expect(keys).toEqual([SOME_KEY, keys[0]]);
  });
});
