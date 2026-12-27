/** Um processo com o contrato "Estoque" já importado, para os specs do bloco, da reimportação e da execução. */
import { ERP_CONNECTION } from './connection-seeds';
import {
  type ActivityBlock,
  type BoundarySample,
  RESERVE_STEP,
} from './process-boundaries';
import { proposalOf } from './process-service/contract-proposal';
import {
  LOOKUP,
  RESERVE,
  STOCK_TITLE,
  STOCK_VERSION,
} from './process-service/contract-samples';
import type { JsonObject } from './process-service/records';

export const OPERATION_ACTIVITY = 'http.operation.v1';
/** Os ids da "Reservar produto", a segunda das operações importadas. */
export const RESERVE_OPERATION_ID = 'operation-2';
const OUT_OF_STOCK_ID = 'error-2-409';

const PROPOSAL = proposalOf({
  source: { format: 'openapi', title: STOCK_TITLE, version: STOCK_VERSION },
  operations: [LOOKUP, RESERVE],
});

/** As definições da importação de "Consultar produto" e "Reservar produto", com a conexão "ERP" já escolhida. */
export const IMPORTED_DECLARATIONS: JsonObject = {
  ...PROPOSAL,
  endPoints: [
    {
      id: 'endpoint',
      name: STOCK_TITLE,
      connectionId: ERP_CONNECTION.connectionId,
    },
  ],
};

/** A reserva guiada pela operação do contrato, com os dois campos dela preenchidos. */
export const RESERVE_BY_CONTRACT: ActivityBlock = {
  id: 'reserve',
  type: 'automated-task',
  data: {
    label: RESERVE_STEP,
    activityType: OPERATION_ACTIVITY,
    operationRef: RESERVE_OPERATION_ID,
    connectionId: ERP_CONNECTION.connectionId,
    inputMappings: [
      { id: 'input-product', key: 'produtoId', expression: '"A-10"' },
      { id: 'input-quantity', key: 'quantidade', expression: '2' },
    ],
  },
};

/** A borda do erro 409 que o contrato declara, com a etapa que o trata. */
export const NO_STOCK: BoundarySample = {
  id: 'no-stock',
  name: 'Sem estoque',
  interrupting: true,
  definition: { type: 'error', errorRef: OUT_OF_STOCK_ID },
  leadsTo: 'Comprar o estoque',
};
