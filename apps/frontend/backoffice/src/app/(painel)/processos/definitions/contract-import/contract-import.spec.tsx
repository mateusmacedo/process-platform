/** A importação pela janela de definições: arquivo, operações, prévia e o processo depois de aplicar. */
import { fireEvent, screen, waitFor } from '@testing-library/react';

import { browserWouldAsk } from '@/core/session/leaving-test-kit';
import { failed, succeeded } from '@/shared/api/api-result';
import type { ContractReading } from '@/shared/api/contract-reading-contract';

import { EMPTY_DECLARATIONS } from '../../model/declarations';
import {
  button,
  chooseFile,
  fakeReader,
  importOperations,
  openImport,
  preview,
} from './contract-import-test-kit';
import { POSTMAN_WARNING } from './operations-step';

describe('importar um contrato', () => {
  it('lista, mostra a prévia e só muda o processo em "Usar no processo"', async () => {
    const seen = openImport();

    await importOperations('Reservar');
    fireEvent.change(
      screen.getByRole('combobox', { name: 'Conexão do serviço' }),
      { target: { value: 'con-1' } },
    );
    await preview();

    expect(screen.getByText('POST /reservas')).toBeDefined();
    expect(screen.getByText('Avisos: Reservar')).toBeDefined();
    expect(seen.current.serviceContracts).toEqual([]);

    fireEvent.click(button('Usar no processo'));

    expect(seen.current.serviceContracts).toHaveLength(1);
    expect(seen.current.endPoints[0]?.connectionId).toBe('con-1');
    expect(
      screen.getByRole('region', { name: 'Contrato Estoque' }),
    ).toBeDefined();
    expect(screen.getByText('Transporte: POST /reservas')).toBeDefined();
    expect(
      screen.getByRole('table', { name: 'Para onde vai cada campo' }),
    ).toBeDefined();
    await waitFor(() =>
      expect(document.activeElement).toBe(button('Importar contrato')),
    );
  });

  it('filtra pela busca e diz quando nada casa', async () => {
    openImport();
    await importOperations();

    fireEvent.change(screen.getByRole('searchbox'), {
      target: { value: 'xyz' },
    });

    expect(screen.queryByRole('checkbox', { name: 'Reservar' })).toBeNull();
    expect(screen.getByText('Nenhuma operação com esse texto.')).toBeDefined();
  });

  it('mostra o motivo, sem caixa, na operação que não pode ser importada', async () => {
    openImport({ contractReader: fakeReader({ refused: true }) });
    await importOperations();

    expect(
      screen.getByText('Não pode ser importada: Corpo binário.'),
    ).toBeDefined();
    expect(screen.queryByRole('checkbox', { name: 'Enviar foto' })).toBeNull();
  });

  it('aceita o arquivo do WSDL', () => {
    openImport();

    fireEvent.click(button('Importar contrato'));

    const field = screen.getByLabelText('Arquivo do contrato');
    expect(field.getAttribute('accept')).toContain('.wsdl');
    expect(screen.getByText(/WSDL 1\.1/)).toBeDefined();
  });

  it('avisa sobre o caminho só na coleção do Postman', async () => {
    openImport({ contractReader: fakeReader({ format: 'postman' }) });
    await importOperations();

    expect(screen.getByText(POSTMAN_WARNING)).toBeDefined();
  });

  it('não mostra o aviso do caminho no OpenAPI e avisa título repetido', async () => {
    openImport();
    await importOperations('Reservar');
    await preview();
    fireEvent.click(button('Usar no processo'));

    await importOperations();

    expect(screen.queryByText(POSTMAN_WARNING)).toBeNull();
    expect(
      screen.getByText(/Já existe um contrato com este título/),
    ).toBeDefined();
  });

  it('volta da prévia para as operações com a escolha', async () => {
    openImport();
    await importOperations('Reservar');
    await preview();

    fireEvent.click(button('Voltar'));

    const chosen = screen.getByRole<HTMLInputElement>('checkbox', {
      name: 'Reservar',
    });
    expect(chosen.checked).toBe(true);
    fireEvent.click(button('Voltar'));
    expect(screen.getByLabelText('Arquivo do contrato')).toBeDefined();
  });

  it('recusa no navegador o arquivo maior que 2 MiB, sem enviar', async () => {
    const reader = fakeReader();
    openImport({ contractReader: reader });
    fireEvent.click(button('Importar contrato'));

    chooseFile('Arquivo do contrato', 'x', 2 * 1024 * 1024 + 1);

    expect((await screen.findByRole('alert')).textContent).toContain('2 MiB');
    expect(reader).not.toHaveBeenCalled();
  });

  it('recusa o arquivo vazio', async () => {
    openImport();
    fireEvent.click(button('Importar contrato'));

    chooseFile('Arquivo do contrato', '   ');

    expect((await screen.findByRole('alert')).textContent).toContain('vazio');
  });

  it.each([
    ['contract_too_large', 'O arquivo passa de 2 MiB.'],
    ['payload_too_large', 'O arquivo é grande demais para enviar.'],
  ])('mostra o texto do 413 %s', async (code, text) => {
    const contractReader = vi.fn(async () =>
      failed({
        kind: 'invalid',
        status: 413,
        problem: { type: code } as never,
      }),
    );
    openImport({ contractReader });
    fireEvent.click(button('Importar contrato'));

    chooseFile('Arquivo do contrato');

    expect((await screen.findByRole('alert')).textContent).toContain(text);
  });

  it('oferece tentar de novo na falha de rede e segue quando dá certo', async () => {
    const contractReader = fakeReader();
    contractReader.mockImplementationOnce(
      async () => failed({ kind: 'network' }) as never,
    );
    openImport({ contractReader });
    fireEvent.click(button('Importar contrato'));
    chooseFile('Arquivo do contrato');

    fireEvent.click(
      await screen.findByRole('button', { name: 'Tentar de novo' }),
    );

    expect(await screen.findByRole('searchbox')).toBeDefined();
  });

  it('mostra o envelope e o nome da mensagem no exemplo de JSON', async () => {
    const contractReader = vi.fn(async () =>
      succeeded<ContractReading>({
        source: { format: 'json-example', title: 'pedido.json', version: null },
        operations: [],
        declarations: {
          itemDefinitions: [{ id: 'item', structure: { type: 'object' } }],
          messages: [{ id: 'message', name: 'pedido', itemRef: 'item' }],
        },
        notices: [],
      }),
    );
    const seen = openImport({ contractReader });
    fireEvent.click(button('Importar contrato'));
    fireEvent.click(screen.getByRole('radio', { name: 'Exemplo de JSON' }));
    chooseFile('Arquivo do exemplo', '{"valor": 10}');

    const name = await screen.findByRole('textbox', {
      name: 'Nome da mensagem',
    });
    fireEvent.change(name, { target: { value: 'Pedido pago' } });
    const envelope = screen.getByRole<HTMLTextAreaElement>('textbox', {
      name: 'Envelope para enviar a mensagem',
    });

    expect(JSON.parse(envelope.value)).toEqual({
      messageName: 'Pedido pago',
      values: { valor: 10 },
    });
    fireEvent.click(button('Usar no processo'));
    expect(seen.current.messages[0]?.name).toBe('Pedido pago');
  });

  it('recusa a proposta que o leitor do documento não entende', async () => {
    const reader = fakeReader();
    const listing = fakeReader();
    reader.mockImplementation(async (query) => {
      const answer = await listing(query);
      return query.operations && answer.ok
        ? succeeded({ ...answer.value, declarations: { messages: [3] } })
        : answer;
    });
    openImport({ contractReader: reader });
    await importOperations('Reservar');

    fireEvent.click(button('Ver a prévia'));

    expect(await screen.findByRole('alert')).toBeDefined();
    expect(button('Usar no processo').getAttribute('disabled')).not.toBeNull();
  });

  it('fecha sem mudar nada em "Cancelar"', async () => {
    const seen = openImport();
    await importOperations('Reservar');

    fireEvent.click(button('Cancelar'));

    expect(seen.current).toEqual(EMPTY_DECLARATIONS);
  });

  it('não oferece a importação a quem só lê', () => {
    openImport({ readOnly: true });

    expect(
      screen.queryByRole('button', { name: 'Importar contrato' }),
    ).toBeNull();
  });
});

describe('importar um contrato: saída', () => {
  it('o arquivo escolhido avisa antes de se perder', async () => {
    openImport();
    await screen.findByRole('button', { name: 'Importar contrato' });
    fireEvent.click(button('Importar contrato'));
    expect(browserWouldAsk()).toBe(false);

    chooseFile('Arquivo do contrato');

    await waitFor(() => expect(browserWouldAsk()).toBe(true));
  });
});
