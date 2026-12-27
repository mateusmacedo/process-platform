import { expect } from '@playwright/test';

import { ERP_CONNECTION } from './support/connection-seeds';
import {
  chooseContract,
  closeDefinitions,
  contractCard,
  openImport,
} from './support/contract-import-screen';
import {
  IMPORTED_DECLARATIONS,
  OPERATION_ACTIVITY,
  RESERVE_OPERATION_ID,
} from './support/process-contracts';
import { MAIN_PROCESS_ID } from './support/process-documents';
import { openBlock } from './support/process-editor-screen';
import { processWithEvents } from './support/process-events';
import {
  BROKEN_CONTRACT,
  LOOKUP,
  ORDER_EXAMPLE,
  RESERVE,
  SEND_PHOTO,
  STOCK_COLLECTION,
  STOCK_TITLE,
  STOCK_VERSION,
  SWAGGER_CONTRACT,
  stockContract,
  UNREAD_VERSION_CONTRACT,
} from './support/process-service/contract-samples';
import {
  CONFIRM_ORDER,
  STOCK_WSDL,
} from './support/process-service/contract-soap-samples';
import type { JsonObject } from './support/process-service/records';
import { saveDraft } from './support/process-workspace-screen';
import { test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

const CALL_ID = 'call';
const CALL_BLOCK = 'Reservar no estoque';
const PREVIEW_BUTTON = 'Ver a prévia';
const USE_BUTTON = 'Usar no processo';
const ORDER_MESSAGE = 'Pedido recebido';

test.describe('processos: importar o contrato de um serviço', () => {
  test('as operações escolhidas entram no processo com a conexão, e só depois de "Usar no processo"', async ({
    page,
    processes,
  }) => {
    processes.connections.seed(ERP_CONNECTION);
    processes.seed(processWithEvents({}));
    const declarations = () =>
      JSON.parse(processes.draftText(MAIN_PROCESS_ID)).declarations;
    const window = await openImport(page);
    await chooseContract({ window, file: stockContract() });

    await window.getByRole('checkbox', { name: LOOKUP.name }).check();
    await window.getByRole('checkbox', { name: RESERVE.name }).check();
    await window
      .getByRole('combobox', { name: 'Conexão do serviço' })
      .selectOption({ label: ERP_CONNECTION.name });
    await window.getByRole('button', { name: PREVIEW_BUTTON }).click();
    const preview = window.getByRole('region', { name: 'Prévia do contrato' });
    await expect(preview).toContainText(RESERVE.name);
    await expect(preview).toContainText('Reservar produto: Sem estoque');
    expect(declarations().serviceContracts ?? []).toEqual([]);
    await window.getByRole('button', { name: USE_BUTTON }).click();

    const services = page.getByRole('dialog', {
      name: 'Definições do processo',
    });
    await expect(contractCard(services, STOCK_TITLE)).toContainText(
      STOCK_VERSION,
    );
    await closeDefinitions(services);
    await saveDraft(page);
    await expect
      .poll(() => declarations().serviceContracts)
      .toMatchObject([
        {
          source: { format: 'openapi', title: STOCK_TITLE },
          bindings: [
            { sourceKey: LOOKUP.sourceKey },
            { sourceKey: RESERVE.sourceKey },
          ],
        },
      ]);
    expect(declarations().endPoints).toMatchObject([
      { connectionId: ERP_CONNECTION.connectionId },
    ]);
    const [service] = declarations().interfaces;
    const names = service.operations.map(({ name }: JsonObject) => name);
    expect(names).toEqual([LOOKUP.name, RESERVE.name]);
  });

  test('o contrato em Swagger 2.0 entra no processo e diz de onde veio', async ({
    page,
    processes,
  }) => {
    processes.connections.seed(ERP_CONNECTION);
    processes.seed(processWithEvents({}));
    const window = await openImport(page);
    await chooseContract({ window, file: SWAGGER_CONTRACT });

    await window.getByRole('checkbox', { name: RESERVE.name }).check();
    await window.getByRole('button', { name: PREVIEW_BUTTON }).click();
    await window.getByRole('button', { name: USE_BUTTON }).click();
    await closeDefinitions(
      page.getByRole('dialog', { name: 'Definições do processo' }),
    );
    await saveDraft(page);

    const contracts = () =>
      JSON.parse(processes.draftText(MAIN_PROCESS_ID)).declarations
        .serviceContracts;
    await expect.poll(contracts).toMatchObject([
      {
        source: { format: 'swagger', title: STOCK_TITLE },
        bindings: [{ sourceKey: RESERVE.sourceKey }],
      },
    ]);
  });

  test('a operação de um WSDL entra no processo com a chamada SOAP', async ({
    page,
    processes,
  }) => {
    processes.connections.seed(ERP_CONNECTION);
    processes.seed(processWithEvents({}));
    const window = await openImport(page);
    await chooseContract({ window, file: STOCK_WSDL });

    await window.getByRole('checkbox', { name: CONFIRM_ORDER.name }).check();
    await window.getByRole('button', { name: PREVIEW_BUTTON }).click();
    await expect(
      window.getByRole('region', { name: 'Prévia do contrato' }),
    ).toContainText('ConfirmarPedido: ProdutoSemEstoque');
    await window.getByRole('button', { name: USE_BUTTON }).click();
    await closeDefinitions(
      page.getByRole('dialog', { name: 'Definições do processo' }),
    );
    await saveDraft(page);

    const contracts = () =>
      JSON.parse(processes.draftText(MAIN_PROCESS_ID)).declarations
        .serviceContracts;
    await expect.poll(contracts).toMatchObject([
      {
        source: { format: 'wsdl', title: STOCK_TITLE },
        bindings: [
          {
            sourceKey: CONFIRM_ORDER.sourceKey,
            transport: 'soap',
            soap: {
              version: '1.1',
              input: { element: { name: 'ConfirmarPedido' } },
            },
          },
        ],
      },
    ]);
  });

  test('a operação que a plataforma não chama aparece com o motivo, sem caixa de escolha', async ({
    page,
    processes,
  }) => {
    processes.seed(processWithEvents({}));
    const window = await openImport(page);

    await chooseContract({ window, file: stockContract() });

    await expect(
      window.getByRole('group', { name: 'Operações' }),
    ).toContainText(`Não pode ser importada: ${SEND_PHOTO.refusal}`);
    await expect(
      window.getByRole('checkbox', { name: SEND_PHOTO.name }),
    ).toHaveCount(0);
  });

  test('o arquivo recusado diz o motivo, e outro arquivo segue da mesma janela', async ({
    page,
    processes,
  }) => {
    processes.seed(processWithEvents({}));
    const window = await openImport(page);

    await chooseContract({ window, file: UNREAD_VERSION_CONTRACT });
    await expect(window.getByRole('alert')).toContainText(
      'O arquivo usa outra versão do OpenAPI. Exporte o contrato em OpenAPI 3.0 ou 3.1.',
    );
    await chooseContract({ window, file: BROKEN_CONTRACT });
    await expect(window.getByRole('alert')).not.toContainText('outra versão');
    await chooseContract({ window, file: stockContract() });

    await expect(
      window.getByRole('checkbox', { name: RESERVE.name }),
    ).toBeVisible();
    await expect(window.getByRole('alert')).toHaveCount(0);
  });

  test('a coleção do Postman pede para conferir se o caminho tem segredo', async ({
    page,
    processes,
  }) => {
    processes.seed(processWithEvents({}));
    const window = await openImport(page);

    await chooseContract({ window, file: STOCK_COLLECTION });

    await expect(window.getByRole('alert')).toContainText(
      'Confira se ele não tem senha nem token.',
    );
  });

  test('o exemplo de JSON vira a mensagem com o nome que a pessoa dá', async ({
    page,
    processes,
  }) => {
    processes.seed(processWithEvents({}));
    const window = await openImport(page);

    await window.getByRole('radio', { name: 'Exemplo de JSON' }).check();
    await window.getByLabel('Arquivo do exemplo').setInputFiles(ORDER_EXAMPLE);
    await window.getByLabel('Nome da mensagem').fill(ORDER_MESSAGE);
    await window.getByRole('button', { name: USE_BUTTON }).click();
    await closeDefinitions(
      page.getByRole('dialog', { name: 'Definições do processo' }),
    );
    await saveDraft(page);

    const messages = () =>
      JSON.parse(processes.draftText(MAIN_PROCESS_ID)).declarations.messages;
    await expect.poll(messages).toMatchObject([{ name: ORDER_MESSAGE }]);
  });
});

test.describe('processos: o bloco guiado pela operação importada', () => {
  test('escolher a operação preenche a atividade e a conexão e oferece os campos dela', async ({
    page,
    processes,
  }) => {
    processes.connections.seed(ERP_CONNECTION);
    processes.seed(
      processWithEvents(IMPORTED_DECLARATIONS, [
        {
          id: CALL_ID,
          type: 'automated-task',
          position: { x: 320, y: 200 },
          data: { label: CALL_BLOCK },
        },
      ]),
    );
    const panel = await openBlock({ page, label: CALL_BLOCK });

    await panel
      .getByRole('combobox', { name: 'Operação do serviço' })
      .selectOption({ label: RESERVE.name });
    const inputs = panel.getByRole('group', { name: 'Entrada da atividade' });
    await inputs
      .getByRole('textbox', { name: 'Expressão de produtoId' })
      .fill('"A-10"');
    await inputs
      .getByRole('textbox', { name: 'Expressão de quantidade' })
      .fill('2');
    await saveDraft(page);

    const block = () => {
      const { graph } = JSON.parse(processes.draftText(MAIN_PROCESS_ID));
      return graph.nodes.find(({ id }: JsonObject) => id === CALL_ID).data;
    };
    await expect.poll(block).toMatchObject({
      activityType: OPERATION_ACTIVITY,
      operationRef: RESERVE_OPERATION_ID,
      connectionId: ERP_CONNECTION.connectionId,
      inputMappings: [
        { key: 'produtoId', expression: '"A-10"' },
        { key: 'quantidade', expression: '2' },
      ],
    });
  });
});
