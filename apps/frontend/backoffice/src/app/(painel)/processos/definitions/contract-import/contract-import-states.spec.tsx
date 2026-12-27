/** Os estados de espera e de recusa do diálogo de importação. */
import { fireEvent, screen } from '@testing-library/react';

import { type ApiResult, failed } from '@/shared/api/api-result';
import type {
  ContractReading,
  ContractReadingQuery,
} from '@/shared/api/contract-reading-contract';
import { RESERVE_OPERATION } from '../../model/proposal-test-kit';
import {
  button,
  chooseFile,
  fakeReader,
  importOperations,
  openImport,
} from './contract-import-test-kit';

const PENDING = new Promise<ApiResult<ContractReading>>(() => {});

function start() {
  fireEvent.click(button('Importar contrato'));
  chooseFile('Arquivo do contrato');
}

describe('a espera e a recusa na importação', () => {
  it('anuncia que está lendo o arquivo', async () => {
    openImport({ contractReader: () => PENDING });

    start();

    expect(await screen.findByText('Lendo o arquivo…')).toBeDefined();
  });

  it('anuncia que está convertendo as operações', async () => {
    const answered = fakeReader();
    openImport({
      contractReader: (query: ContractReadingQuery) =>
        query.operations ? PENDING : answered(query),
    });
    await importOperations('Reservar');

    fireEvent.click(button('Ver a prévia'));

    expect(await screen.findByText('Convertendo as operações…')).toBeDefined();
  });

  it('tenta de novo a conversão que falhou', async () => {
    const reader = fakeReader();
    const answered = fakeReader();
    let failures = 1;
    reader.mockImplementation(async (query) => {
      if (query.operations && failures > 0) {
        failures -= 1;
        return failed({ kind: 'network' }) as never;
      }
      return answered(query);
    });
    openImport({ contractReader: reader });
    await importOperations('Reservar');
    fireEvent.click(button('Ver a prévia'));

    fireEvent.click(
      await screen.findByRole('button', { name: 'Tentar de novo' }),
    );

    expect(
      await screen.findByRole('region', { name: 'Prévia do contrato' }),
    ).toBeDefined();
  });

  it('mostra o texto do painel e o motivo na recusa, sem tentar de novo', async () => {
    const title = 'Erro na linha 3, coluna 5.';
    openImport({
      contractReader: async () =>
        failed({
          kind: 'invalid',
          status: 400,
          problem: { type: 'contract_not_readable', title } as never,
        }),
    });

    start();

    expect((await screen.findByRole('alert')).textContent).toBe(
      `O arquivo não pôde ser lido. ${title}`,
    );
    expect(screen.queryByRole('button', { name: 'Tentar de novo' })).toBeNull();
  });
});

describe('a falha de rede na comparação da reimportação', () => {
  it('tenta de novo e segue com as mudadas marcadas', async () => {
    const reader = fakeReader();
    openImport({ contractReader: reader });
    await importOperations('Reservar');
    fireEvent.click(button('Ver a prévia'));
    await screen.findByRole('region', { name: 'Prévia do contrato' });
    fireEvent.click(button('Usar no processo'));
    const answered = fakeReader({
      operations: [{ ...RESERVE_OPERATION, fields: ['codigo', 'lote'] }],
    });
    let failures = 1;
    reader.mockImplementation(async (query) => {
      if (query.operations && failures > 0) {
        failures -= 1;
        return failed({ kind: 'network' }) as never;
      }
      return answered(query);
    });
    fireEvent.click(button('Atualizar com novo arquivo: Estoque'));
    chooseFile('Arquivo do contrato');

    fireEvent.click(
      await screen.findByRole('button', { name: 'Tentar de novo' }),
    );

    const changed = await screen.findByRole<HTMLInputElement>('checkbox', {
      name: 'Reservar',
    });
    expect(changed.checked).toBe(true);
  });
});
