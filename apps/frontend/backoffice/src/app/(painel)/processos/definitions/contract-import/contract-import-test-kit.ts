import { fireEvent, screen } from '@testing-library/react';

import { succeeded } from '@/shared/api/api-result';
import type {
  ContractReading,
  ContractReadingQuery,
} from '@/shared/api/contract-reading-contract';

import { testConnection } from '../../activity-choices-test-kit';
import { EMPTY_DECLARATIONS } from '../../model/declarations';
import {
  LIST_OPERATION,
  type ProposedOperation,
  proposalOf,
  RESERVE_OPERATION,
} from '../../model/proposal-test-kit';
import {
  type DefinitionsHarnessParams,
  openDefinitionsTab,
} from '../definitions-test-kit';

const CONNECTIONS = [
  testConnection({ connectionId: 'con-1', name: 'De teste', type: 'http' }),
  testConnection({ connectionId: 'con-2', name: 'Real', type: 'http' }),
];

export interface FakeParams {
  readonly format?: string;
  readonly operations?: readonly ProposedOperation[];
  readonly refused?: boolean;
}

export function fakeReader({
  format = 'openapi',
  operations = [RESERVE_OPERATION, LIST_OPERATION],
  refused = false,
}: FakeParams = {}) {
  return vi.fn((query: ContractReadingQuery) => {
    const source = { format, title: 'Estoque', version: '1' };
    const chosen = operations.filter(({ sourceKey }) =>
      query.operations?.includes(sourceKey),
    );
    const listed: ContractReading['operations'] = operations.map(
      ({ sourceKey, name }) => ({
        sourceKey,
        name,
        transport: 'http',
        summary: sourceKey,
        refusal: null,
      }),
    );
    const answer: ContractReading = query.operations
      ? {
          source,
          operations: [],
          declarations: { ...proposalOf(...chosen) },
          notices: [
            {
              code: 'server-ignored',
              path: chosen[0]?.sourceKey ?? '',
              message: 'O endereço do servidor não entra.',
            },
          ],
        }
      : {
          source,
          operations: refused
            ? [
                ...listed,
                {
                  sourceKey: 'PUT /foto',
                  name: 'Enviar foto',
                  transport: 'http',
                  summary: 'PUT /foto',
                  refusal: 'Corpo binário.',
                },
              ]
            : listed,
          declarations: null,
          notices: [],
        };
    return Promise.resolve(succeeded(answer));
  });
}

export function openImport(params: Partial<DefinitionsHarnessParams> = {}) {
  return openDefinitionsTab({
    tab: 'Serviços',
    initial: EMPTY_DECLARATIONS,
    connections: CONNECTIONS,
    contractReader: fakeReader(),
    ...params,
  });
}

export function button(name: string) {
  return screen.getByRole('button', { name });
}

export function chooseFile(
  label: string,
  content = 'openapi: 3.0.3',
  size?: number,
) {
  const file = new File([content], 'estoque.yaml');
  Object.defineProperty(file, 'text', {
    value: () => Promise.resolve(content),
  });
  if (size !== undefined) {
    Object.defineProperty(file, 'size', { value: size });
  }
  fireEvent.change(screen.getByLabelText(label), {
    target: { files: [file] },
  });
}

export async function importOperations(...names: readonly string[]) {
  fireEvent.click(button('Importar contrato'));
  chooseFile('Arquivo do contrato');
  await screen.findByRole('searchbox', { name: 'Buscar operação' });
  for (const name of names) {
    fireEvent.click(screen.getByRole('checkbox', { name }));
  }
}

export async function preview() {
  fireEvent.click(button('Ver a prévia'));
  await screen.findByRole('region', { name: 'Prévia do contrato' });
}
