import { within } from '@testing-library/react';

import {
  type BoardSeed,
  CURRENT_PERSON_ID,
  createFakeBoardService,
  type FakeBoardService,
} from './store/board-service-test-kit';

export const SALES: BoardSeed = {
  id: 'b-1',
  name: 'Vendas',
  codePrefix: 'VD',
  labels: [{ id: 'l-1', name: 'Urgente', color: 'danger' }],
  columns: [
    {
      id: 'c-1',
      name: 'A fazer',
      cards: [
        {
          id: 'x',
          title: 'Contrato',
          comments: [
            { id: 'm-1', authorId: 'p-2', text: 'Revisar a cláusula 3' },
            { id: 'm-2', authorId: CURRENT_PERSON_ID, text: 'Feito' },
          ],
          attachments: [
            { id: 'a-1', name: 'proposta.txt' },
            { id: 'a-2', name: 'Pasta', url: 'https://exemplo.com/pasta' },
          ],
        },
      ],
    },
    { id: 'c-2', name: 'Feito', cards: [] },
  ],
};

export const PURCHASES: BoardSeed = {
  id: 'b-2',
  name: 'Compras',
  codePrefix: 'CP',
  columns: [
    { id: 'c-9', name: 'Pedidos', cards: [{ id: 'n', title: 'Notebooks' }] },
  ],
};

export const MEMBERS = [
  { personId: CURRENT_PERSON_ID, name: 'Ana' },
  { personId: 'p-2', name: 'Bruno' },
];

/** O serviço simulado com os quadros de vendas e de compras e os membros do espaço. */
export function salesService(): FakeBoardService {
  const service = createFakeBoardService();
  service.seed(SALES);
  service.seed(PURCHASES);
  service.seedMembers(MEMBERS);
  return service;
}

/** A seção dos detalhes do card pelo nome do título dela. */
export interface SectionParams {
  readonly dialog: HTMLElement;
  readonly name: RegExp;
}

export function section({ dialog, name }: SectionParams): HTMLElement {
  return within(dialog).getByRole('region', { name });
}
