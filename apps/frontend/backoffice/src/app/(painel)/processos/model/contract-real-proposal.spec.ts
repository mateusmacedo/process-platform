/**
 * A proposta com todos os membros que o serviço grava passa pelo leitor do documento sem ajuste e entra no processo
 * sem sobrar id dela.
 */
import { toContractReading } from '@/shared/api/contract-reading-readers';

import { readProposal } from '../definitions/contract-import/contract-proposal';
import { importContract } from './contract-edits';
import { EMPTY_DECLARATIONS } from './declarations';
import { proposalIds } from './proposal-ids';
import { sequence } from './proposal-test-kit';

const SOURCE = { format: 'openapi', title: 'Estoque', version: '1.4' };
const TEXT = { type: 'string' };

const ANSWER = {
  source: SOURCE,
  operations: [],
  declarations: {
    itemDefinitions: [
      {
        id: 'item-in-1',
        structure: {
          type: 'object',
          properties: { produtoId: TEXT },
          required: ['produtoId'],
        },
      },
      {
        id: 'item-out-1',
        structure: { type: 'object', properties: { reserva: TEXT } },
      },
      {
        id: 'item-error-1-409',
        structure: { type: 'object', properties: { motivo: TEXT } },
      },
    ],
    messages: [
      { id: 'message-in-1', name: 'Reservar: pedido', itemRef: 'item-in-1' },
      {
        id: 'message-out-1',
        name: 'Reservar: resposta',
        itemRef: 'item-out-1',
      },
    ],
    errors: [
      {
        id: 'error-1-409',
        name: 'Reservar: conflito',
        errorCode: 'reservar_409',
        structureRef: 'item-error-1-409',
      },
    ],
    interfaces: [
      {
        id: 'interface',
        name: 'Estoque',
        implementationRef: 'contract',
        operations: [
          {
            id: 'operation-1',
            name: 'Reservar',
            implementationRef: 'binding-1',
            inMessageRef: 'message-in-1',
            outMessageRef: 'message-out-1',
            errorRefs: ['error-1-409'],
          },
        ],
      },
    ],
    endPoints: [{ id: 'endpoint', name: 'Estoque' }],
    serviceContracts: [
      {
        id: 'contract',
        name: 'Estoque',
        source: SOURCE,
        endPointRef: 'endpoint',
        bindings: [
          {
            id: 'binding-1',
            sourceKey: 'POST /produtos/{produtoId}/reservas',
            transport: 'http',
            http: {
              method: 'POST',
              path: '/produtos/{produtoId}/reservas',
              contentType: 'application/json',
              input: [{ field: 'produtoId', in: 'path', name: 'produtoId' }],
              output: [{ field: 'reserva', name: 'reserva' }],
              faults: [{ errorRef: 'error-1-409', status: 409 }],
            },
          },
        ],
      },
    ],
  },
  notices: [{ code: 'server-ignored', path: '', message: 'Sem servidor.' }],
};

it('lê a proposta e a aplica trocando todos os ids', () => {
  const reading = toContractReading(ANSWER);
  const proposal = reading && readProposal(reading);

  expect(proposal).toBeTruthy();
  const applied = JSON.stringify(
    importContract({
      declarations: EMPTY_DECLARATIONS,
      proposal: proposal ?? EMPTY_DECLARATIONS,
      createId: sequence('novo'),
    }),
  );
  for (const id of proposalIds(proposal ?? EMPTY_DECLARATIONS)) {
    expect(applied).not.toContain(`"${id}"`);
  }
  expect(applied).toContain('"errorCode":"reservar_409"');
  expect(applied).toContain('"contentType":"application/json"');
});
