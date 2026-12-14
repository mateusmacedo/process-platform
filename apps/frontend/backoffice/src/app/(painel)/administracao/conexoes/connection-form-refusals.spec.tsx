import { screen, within } from '@testing-library/react';

import {
  connectionRefusal,
  fakeConnectionApi,
} from '@/shared/api/connection-api-fake';

import {
  clickIn,
  fillField,
  openCreation,
  openEdition,
  renderConnections,
  CONNECTION_WITH_SECRET as WITH_SECRET,
} from './connections-test-kit';

describe('ConnectionFormDialog: recusas do serviço', () => {
  function describedBy(input: HTMLElement): string {
    const id = input.getAttribute('aria-describedby') ?? '';
    return document.getElementById(id)?.textContent ?? '';
  }

  it('mostra o aviso geral e, junto do campo, o motivo que o serviço deu em fields; o motivo some quando o campo é editado', async () => {
    const connections = fakeConnectionApi();
    connections.failNext(
      'createConnection',
      connectionRefusal({
        status: 400,
        code: 'invalid_input',
        fields: [{ name: 'capacity', message: 'deve ser de 1 a 100' }],
      }),
    );
    renderConnections({ connections });
    const dialog = await openCreation();
    fillField(dialog, 'Nome', 'Pagamentos');
    fillField(dialog, 'URL de destino', 'https://pagamentos.exemplo.com');

    clickIn(dialog, 'Criar conexão');

    const alert = await within(dialog).findByRole('alert');
    expect(alert.textContent).toBe(
      'O serviço recusou os dados da conexão. Confira os campos e tente de novo.',
    );
    const capacity = within(dialog).getByLabelText('Capacidade');
    expect(capacity.getAttribute('aria-invalid')).toBe('true');
    expect(describedBy(capacity)).toBe('deve ser de 1 a 100');
    fillField(dialog, 'Capacidade', '9');
    expect(capacity.getAttribute('aria-invalid')).toBeNull();
    expect(within(dialog).queryByText('deve ser de 1 a 100')).toBeNull();
    expect(screen.queryByText('Conexão "Pagamentos" criada.')).toBeNull();
  });

  it('mostra a mensagem do serviço quando o invalid_input vem sem fields', async () => {
    const connections = fakeConnectionApi();
    connections.failNext(
      'createConnection',
      connectionRefusal({
        status: 400,
        code: 'invalid_input',
        message: 'O prefixo do cabeçalho não é aceito.',
      }),
    );
    renderConnections({ connections });
    const dialog = await openCreation();
    fillField(dialog, 'Nome', 'Pagamentos');
    fillField(dialog, 'URL de destino', 'https://pagamentos.exemplo.com');

    clickIn(dialog, 'Criar conexão');

    const alert = await within(dialog).findByRole('alert');
    expect(alert.textContent).toBe(
      'O serviço recusou os dados da conexão. Confira os campos e tente de novo. O prefixo do cabeçalho não é aceito.',
    );
    expect(
      within(dialog).getByLabelText('Nome').getAttribute('aria-invalid'),
    ).toBeNull();
  });

  it('aponta o campo do destino quando o serviço recusa o destino sem listar campos', async () => {
    const connections = fakeConnectionApi();
    connections.failNext(
      'createConnection',
      connectionRefusal({ status: 422, code: 'invalid_destination' }),
    );
    renderConnections({ connections });
    const dialog = await openCreation();
    fillField(dialog, 'Nome', 'Pagamentos');
    fillField(dialog, 'URL de destino', 'ftp://pagamentos');

    clickIn(dialog, 'Criar conexão');

    const alert = await within(dialog).findByRole('alert');
    expect(alert.textContent).toContain('O destino não vale para o tipo');
    const destination = within(dialog).getByLabelText('URL de destino');
    expect(describedBy(destination)).toBe(
      'Destino inválido para o tipo da conexão.',
    );
  });

  it('acrescenta o motivo do serviço ao aviso quando o destino é recusado por porta ou por segredo sem https', async () => {
    const connections = fakeConnectionApi();
    connections.failNext(
      'createConnection',
      connectionRefusal({
        status: 422,
        code: 'invalid_destination',
        message: 'O destino da conexão HTTP usa a porta 80 ou a 443.',
      }),
    );
    renderConnections({ connections });
    const dialog = await openCreation();
    fillField(dialog, 'Nome', 'Pagamentos');
    fillField(dialog, 'URL de destino', 'https://pagamentos.exemplo.com:8443');

    clickIn(dialog, 'Criar conexão');

    const alert = await within(dialog).findByRole('alert');
    expect(alert.textContent).toContain(
      'O destino da conexão HTTP usa a porta 80 ou a 443.',
    );
  });

  it('mostra junto do campo Segredo a recusa 400 com fields secret, e o motivo some quando a pessoa digita o segredo', async () => {
    const connections = fakeConnectionApi([WITH_SECRET]);
    renderConnections({ connections });
    const dialog = await openEdition('API de pedidos');
    connections.failNext(
      'changeConnection',
      connectionRefusal({
        status: 400,
        code: 'invalid_input',
        fields: [
          {
            name: 'secret',
            message:
              'Ao trocar o servidor do destino, informe o segredo de novo ou tire-o.',
          },
        ],
      }),
    );

    clickIn(dialog, 'Salvar alterações');

    const alert = await within(dialog).findByRole('alert');
    expect(alert.textContent).toContain(
      'O serviço recusou os dados da conexão',
    );
    const secret = within(dialog).getByLabelText('Segredo');
    expect(secret.getAttribute('aria-invalid')).toBe('true');
    expect(describedBy(secret)).toBe(
      'Ao trocar o servidor do destino, informe o segredo de novo ou tire-o.',
    );
    fillField(dialog, 'Segredo', 'novo');
    expect(secret.getAttribute('aria-invalid')).toBeNull();
  });

  it('aponta o campo do nome quando já existe uma conexão com ele', async () => {
    renderConnections({ connections: fakeConnectionApi([WITH_SECRET]) });
    const dialog = await openCreation();
    fillField(dialog, 'Nome', 'API de pedidos');
    fillField(dialog, 'URL de destino', 'https://outro.exemplo.com');

    clickIn(dialog, 'Criar conexão');

    const alert = await within(dialog).findByRole('alert');
    expect(alert.textContent).toBe(
      'Já existe uma conexão com esse nome neste espaço.',
    );
    expect(describedBy(within(dialog).getByLabelText('Nome'))).toBe(
      'Já existe uma conexão com esse nome.',
    );
  });

  it('avisa que outra pessoa alterou a conexão ao mesmo tempo no 409 conflict', async () => {
    const connections = fakeConnectionApi([WITH_SECRET]);
    renderConnections({ connections });
    const dialog = await openEdition('API de pedidos');
    connections.failNext(
      'changeConnection',
      connectionRefusal({ status: 409, code: 'conflict' }),
    );

    clickIn(dialog, 'Salvar alterações');

    const alert = await within(dialog).findByRole('alert');
    expect(alert.textContent).toContain('alterada ao mesmo tempo');
  });

  it('avisa que a conexão mudou em outro lugar quando a revisão lida ficou para trás', async () => {
    const connections = fakeConnectionApi([WITH_SECRET]);
    renderConnections({ connections });
    const dialog = await openEdition('API de pedidos');
    connections.failNext(
      'changeConnection',
      connectionRefusal({ status: 412, code: 'precondition_failed' }),
    );

    clickIn(dialog, 'Salvar alterações');

    const alert = await within(dialog).findByRole('alert');
    expect(alert.textContent).toContain('mudou em outro lugar');
    expect(connections.connections()[0]?.revision).toBe(1);
  });
});
