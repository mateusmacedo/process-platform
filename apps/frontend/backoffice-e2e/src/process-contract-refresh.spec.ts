import { expect } from '@playwright/test';

import { ERP_CONNECTION, NOTICES_CONNECTION } from './support/connection-seeds';
import {
  chooseContract,
  closeDefinitions,
  contractCard,
  openServices,
  REFRESH_DIALOG,
} from './support/contract-import-screen';
import {
  IMPORTED_DECLARATIONS,
  RESERVE_BY_CONTRACT,
  RESERVE_OPERATION_ID,
} from './support/process-contracts';
import { MAIN_PROCESS_ID } from './support/process-documents';
import { processWithEvents } from './support/process-events';
import {
  NEW_FIELD,
  NEXT_STOCK_VERSION,
  STOCK_TITLE,
  stockContract,
} from './support/process-service/contract-samples';
import { dialog, saveDraft } from './support/process-workspace-screen';
import { test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

const SECOND_CONNECTION = {
  ...ERP_CONNECTION,
  connectionId: 'connection-erp-2',
  name: 'ERP da filial',
};

test.beforeEach(({ processes }) => {
  processes.connections.seed(ERP_CONNECTION);
  processes.connections.seed(SECOND_CONNECTION);
  processes.connections.seed(NOTICES_CONNECTION);
  processes.seed(
    processWithEvents(IMPORTED_DECLARATIONS, [
      { ...RESERVE_BY_CONTRACT, position: { x: 320, y: 200 } },
    ]),
  );
});

test.describe('processos: o contrato já importado', () => {
  test('o arquivo novo muda a operação sem trocar o id que o bloco usa', async ({
    page,
    processes,
  }) => {
    const services = await openServices(page);
    await services
      .getByRole('button', {
        name: `Atualizar com novo arquivo: ${STOCK_TITLE}`,
      })
      .click();
    const window = dialog(page, REFRESH_DIALOG);
    await chooseContract({ window, file: stockContract(NEXT_STOCK_VERSION) });
    await window.getByRole('button', { name: 'Ver a prévia' }).click();
    await expect(
      window.getByRole('region', { name: 'Prévia do contrato' }),
    ).toContainText(NEW_FIELD);
    await window.getByRole('button', { name: 'Usar no processo' }).click();

    await expect(contractCard(services, STOCK_TITLE)).toContainText(
      NEXT_STOCK_VERSION,
    );
    await closeDefinitions(services);
    await saveDraft(page);
    const draft = () => JSON.parse(processes.draftText(MAIN_PROCESS_ID));
    await expect
      .poll(() => draft().declarations.serviceContracts)
      .toMatchObject([{ source: { version: NEXT_STOCK_VERSION } }]);
    const { declarations } = draft();
    expect(declarations.serviceContracts).toHaveLength(1);
    expect(declarations.interfaces[0].operations[1].id).toBe(
      RESERVE_OPERATION_ID,
    );
    expect(JSON.stringify(declarations.itemDefinitions)).toContain(NEW_FIELD);
  });

  test('trocar a conexão do contrato troca a do bloco que ainda usava a antiga', async ({
    page,
    processes,
  }) => {
    const services = await openServices(page);

    await contractCard(services, STOCK_TITLE)
      .getByRole('combobox', { name: 'Conexão do serviço' })
      .selectOption({ label: SECOND_CONNECTION.name });
    await closeDefinitions(services);
    await saveDraft(page);

    const draft = () => JSON.parse(processes.draftText(MAIN_PROCESS_ID));
    await expect
      .poll(() => draft().declarations.endPoints)
      .toMatchObject([{ connectionId: SECOND_CONNECTION.connectionId }]);
    const text = JSON.stringify(draft().graph);
    expect(text).toContain(SECOND_CONNECTION.connectionId);
    expect(text).not.toContain(`"${ERP_CONNECTION.connectionId}"`);
  });
});
