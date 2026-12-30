import { screen, within } from '@testing-library/react';

import {
  fakeConnection,
  fakeConnectionApi,
} from '@/shared/api/connection-api-fake';

import {
  clickIn,
  fieldValue,
  fillField,
  openEdition,
  renderConnections,
  CONNECTION_WITH_SECRET as WITH_SECRET,
} from './connections-test-kit';

describe('ConnectionFormDialog: editar', () => {
  it('abre com os valores da conexão, o tipo travado e o segredo vazio', async () => {
    renderConnections({ connections: fakeConnectionApi([WITH_SECRET]) });

    const dialog = await openEdition('API de pedidos');

    expect(fieldValue(dialog, 'Nome')).toBe('API de pedidos');
    expect(fieldValue(dialog, 'URL de destino')).toBe(
      'https://api.exemplo.com',
    );
    expect(fieldValue(dialog, 'Chamadas por minuto')).toBe('60');
    expect(fieldValue(dialog, 'Cabeçalho de idempotência')).toBe(
      'Idempotency-Key',
    );
    expect(fieldValue(dialog, 'Cabeçalho do segredo')).toBe('Authorization');
    const secret = within(dialog).getByLabelText('Segredo');
    expect((secret as HTMLInputElement).value).toBe('');
    expect(secret.getAttribute('type')).toBe('password');
    expect(
      within(dialog).getByText(/Há um segredo configurado\. Deixe vazio/),
    ).toBeTruthy();
    expect(
      (within(dialog).getByLabelText('Tipo') as HTMLSelectElement).disabled,
    ).toBe(true);
  });

  it('salva sem trocar o segredo: com o campo vazio, o pedido não leva segredo e a conexão continua configurada', async () => {
    const connections = fakeConnectionApi([WITH_SECRET]);
    renderConnections({ connections });
    const dialog = await openEdition('API de pedidos');

    fillField(dialog, 'Nome', 'API de pedidos v2');
    clickIn(dialog, 'Salvar alterações');

    expect(
      await screen.findByText('Conexão "API de pedidos v2" atualizada.'),
    ).toBeTruthy();
    const [change] = connections.changes;
    expect(change).toMatchObject({
      workspaceId: 'w-1',
      connectionId: 'c-1',
      revision: 1,
      name: 'API de pedidos v2',
    });
    expect(change?.secret).toBeUndefined();
    expect(connections.secrets().size).toBe(0);
    const row = (await screen.findByText('API de pedidos v2')).closest('tr');
    expect(within(row as HTMLElement).getByText('Configurado')).toBeTruthy();
  });

  it('troca o segredo quando a pessoa digita um novo, sem mostrá-lo na tela', async () => {
    const connections = fakeConnectionApi([WITH_SECRET]);
    renderConnections({ connections });
    const dialog = await openEdition('API de pedidos');

    fillField(dialog, 'Segredo', 'novo-segredo');
    clickIn(dialog, 'Salvar alterações');

    await screen.findByText('Conexão "API de pedidos" atualizada.');
    expect(connections.changes[0]?.secret).toBe('novo-segredo');
    expect([...connections.secrets().values()]).toEqual(['novo-segredo']);
    expect(document.body.textContent).not.toContain('novo-segredo');
  });

  it('configura o segredo de uma conexão que não tinha, com o texto de ajuda certo', async () => {
    const connections = fakeConnectionApi([
      fakeConnection({ name: 'Sem segredo' }),
    ]);
    renderConnections({ connections });
    const dialog = await openEdition('Sem segredo');

    expect(
      within(dialog).getByText(
        'Nenhum segredo configurado. Digite um valor para configurá-lo.',
      ),
    ).toBeTruthy();
    fillField(dialog, 'Cabeçalho do segredo', 'Authorization');
    fillField(dialog, 'Segredo', 'primeiro');
    clickIn(dialog, 'Salvar alterações');

    await screen.findByText('Conexão "Sem segredo" atualizada.');
    expect(connections.changes[0]).toMatchObject({
      authHeader: 'Authorization',
      secret: 'primeiro',
    });
    const row = (await screen.findByText('Sem segredo')).closest('tr');
    expect(within(row as HTMLElement).getByText('Configurado')).toBeTruthy();
  });

  it('não deixa configurar um segredo sem o cabeçalho que o leva, nem o cabeçalho sem segredo', async () => {
    const connections = fakeConnectionApi([
      fakeConnection({ name: 'Sem segredo' }),
    ]);
    renderConnections({ connections });
    const dialog = await openEdition('Sem segredo');

    fillField(dialog, 'Segredo', 'primeiro');
    clickIn(dialog, 'Salvar alterações');
    expect(
      within(dialog).getByText(
        'Informe o nome do cabeçalho que vai levar o segredo.',
      ),
    ).toBeTruthy();
    fillField(dialog, 'Segredo', '');
    fillField(dialog, 'Cabeçalho do segredo', 'Authorization');

    expect(
      within(dialog).getByText('Informe o segredo que o cabeçalho vai levar.'),
    ).toBeTruthy();
    expect(connections.changes).toHaveLength(0);
  });

  it('tira o segredo e o cabeçalho dele juntos quando a pessoa apaga o cabeçalho e deixa o segredo vazio', async () => {
    const connections = fakeConnectionApi([WITH_SECRET]);
    connections.setSecret('c-1', 'antigo');
    renderConnections({ connections });
    const dialog = await openEdition('API de pedidos');

    expect(
      within(dialog).getByText(/Apagar o cabeçalho e deixar o segredo vazio/),
    ).toBeTruthy();
    fillField(dialog, 'Cabeçalho do segredo', '');
    clickIn(dialog, 'Salvar alterações');

    await screen.findByText('Conexão "API de pedidos" atualizada.');
    expect(connections.changes[0]).toMatchObject({
      authHeader: '',
      secret: '',
    });
    expect(connections.secrets().size).toBe(0);
    const row = (await screen.findByText('API de pedidos')).closest('tr');
    expect(
      within(row as HTMLElement).getByText('Não configurado'),
    ).toBeTruthy();
  });

  it('envia texto vazio no cabeçalho que a pessoa apagou, para o serviço limpá-lo', async () => {
    const connections = fakeConnectionApi([WITH_SECRET]);
    renderConnections({ connections });
    const dialog = await openEdition('API de pedidos');

    fillField(dialog, 'Cabeçalho de idempotência', '');
    clickIn(dialog, 'Salvar alterações');

    await screen.findByText('Conexão "API de pedidos" atualizada.');
    expect(connections.changes[0]?.idempotencyHeader).toBe('');
    expect(connections.changes[0]?.secret).toBeUndefined();
    expect(connections.connections()[0]?.idempotencyHeader).toBeNull();
    expect(connections.connections()[0]?.authHeader).toBe('Authorization');
  });

  it('pede o segredo de novo antes de enviar quando o servidor do destino muda, e envia com o segredo novo', async () => {
    const connections = fakeConnectionApi([WITH_SECRET]);
    renderConnections({ connections });
    const dialog = await openEdition('API de pedidos');

    fillField(dialog, 'URL de destino', 'https://outro.exemplo.com');
    clickIn(dialog, 'Salvar alterações');

    expect(
      await within(dialog).findByText(
        'Ao trocar o servidor do destino, digite o segredo de novo ou apague o cabeçalho do segredo para tirá-lo.',
      ),
    ).toBeTruthy();
    expect(
      within(dialog).getByLabelText('Segredo').getAttribute('aria-invalid'),
    ).toBe('true');
    expect(connections.changes).toHaveLength(0);
    fillField(dialog, 'Segredo', 'do-servidor-novo');
    clickIn(dialog, 'Salvar alterações');

    await screen.findByText('Conexão "API de pedidos" atualizada.');
    expect(connections.changes[0]).toMatchObject({
      destination: 'https://outro.exemplo.com',
      secret: 'do-servidor-novo',
    });
  });

  it('deixa trocar o servidor do destino quando a pessoa tira o segredo, apagando o cabeçalho dele', async () => {
    const connections = fakeConnectionApi([WITH_SECRET]);
    renderConnections({ connections });
    const dialog = await openEdition('API de pedidos');

    fillField(dialog, 'URL de destino', 'https://outro.exemplo.com');
    fillField(dialog, 'Cabeçalho do segredo', '');
    clickIn(dialog, 'Salvar alterações');

    await screen.findByText('Conexão "API de pedidos" atualizada.');
    expect(connections.changes[0]).toMatchObject({
      destination: 'https://outro.exemplo.com',
      authHeader: '',
      secret: '',
    });
  });

  it('não pede o segredo de novo quando só o caminho do destino muda', async () => {
    const connections = fakeConnectionApi([WITH_SECRET]);
    renderConnections({ connections });
    const dialog = await openEdition('API de pedidos');

    fillField(dialog, 'URL de destino', 'https://api.exemplo.com/v2');
    clickIn(dialog, 'Salvar alterações');

    await screen.findByText('Conexão "API de pedidos" atualizada.');
    expect(connections.changes[0]?.secret).toBeUndefined();
  });

  it('edita uma conexão de e-mail sem os campos de HTTP, com os domínios e as chamadas por minuto dela', async () => {
    const connections = fakeConnectionApi([
      fakeConnection({
        name: 'Avisos',
        type: 'email',
        destination: 'respostas@exemplo.com',
        ratePerMinute: 30,
        allowedRecipientDomains: ['exemplo.com', 'outro.com.br'],
      }),
    ]);
    renderConnections({ connections });
    const dialog = await openEdition('Avisos');

    expect(within(dialog).queryByLabelText('Segredo')).toBeNull();
    expect(fieldValue(dialog, 'Endereço para respostas')).toBe(
      'respostas@exemplo.com',
    );
    expect(fieldValue(dialog, 'Chamadas por minuto')).toBe('30');
    expect(fieldValue(dialog, 'Domínios de destinatário permitidos')).toBe(
      'exemplo.com\noutro.com.br',
    );
    fillField(dialog, 'Capacidade', '20');
    fillField(dialog, 'Chamadas por minuto', '90');
    fillField(dialog, 'Domínios de destinatário permitidos', 'exemplo.com');
    clickIn(dialog, 'Salvar alterações');

    await screen.findByText('Conexão "Avisos" atualizada.');
    expect(connections.changes[0]).toEqual({
      workspaceId: 'w-1',
      connectionId: 'conn-1',
      revision: 1,
      name: 'Avisos',
      destination: 'respostas@exemplo.com',
      capacity: 20,
      ratePerMinute: 90,
      allowedRecipientDomains: ['exemplo.com'],
      idempotencyKey: expect.any(String),
    });
  });

  it('esvazia a lista de domínios quando a pessoa a apaga, para a conexão aceitar qualquer destinatário', async () => {
    const connections = fakeConnectionApi([
      fakeConnection({
        name: 'Avisos',
        type: 'email',
        destination: 'respostas@exemplo.com',
        allowedRecipientDomains: ['exemplo.com'],
      }),
    ]);
    renderConnections({ connections });
    const dialog = await openEdition('Avisos');

    fillField(dialog, 'Domínios de destinatário permitidos', '');
    clickIn(dialog, 'Salvar alterações');

    await screen.findByText('Conexão "Avisos" atualizada.');
    expect(connections.changes[0]?.allowedRecipientDomains).toEqual([]);
    expect(connections.connections()[0]?.allowedRecipientDomains).toEqual([]);
  });
});
