import type { Board, BoardLabel, BoardPerson } from '../model/board';
import { createBoard } from '../model/board-state';
import { STATE_LANES, STATE_RULES } from './state-lanes';

/** Quem trabalha no quadro de Pessoas; os nomes são os mesmos da trilha das execuções. */
export const FERNANDA = 'Fernanda Rocha';
export const GUSTAVO = 'Gustavo Pires';
export const HELENA = 'Helena Dias';
export const BRUNO = 'Bruno Reis';

/** Id de pessoa do Gustavo, de TI, que recebe os cards de equipamento. */
export const GUSTAVO_ID = 'person-2';

const people: readonly BoardPerson[] = [
  { id: 'person-1', name: FERNANDA },
  { id: GUSTAVO_ID, name: GUSTAVO },
  { id: 'person-3', name: HELENA },
  { id: 'person-4', name: BRUNO },
];

const labels: readonly BoardLabel[] = [
  { id: 'label-1', name: 'Loja', color: 'info' },
  { id: 'label-2', name: 'Escritório', color: 'secondary' },
  { id: 'label-3', name: 'Remoto', color: 'primary' },
  { id: 'label-4', name: 'Depósito', color: 'warning' },
];

/**
 * O quadro de Pessoas antes de qualquer processo começar: admissões, desligamentos e trabalho sem processo dividem as
 * mesmas colunas, porque elas dizem o estado do trabalho, e não a fase de um dos processos.
 */
export function peopleStart(): Board {
  return createBoard({
    labels,
    config: {
      keyPrefix: 'PES',
      people,
      doneLaneId: STATE_LANES.done.id,
      rules: STATE_RULES,
    },
    lanes: [
      {
        ...STATE_LANES.todo,
        cards: [
          {
            id: 'card-4',
            number: 4,
            title: 'Admissão: Otávio Reis, conferente do depósito',
            description:
              'Vaga aberta para conferir pedido e montagem antes da entrega, depois das reclamações de outubro.',
            labelIds: ['label-4'],
            assigneeId: 'person-1',
          },
        ],
      },
      {
        ...STATE_LANES.doing,
        cards: [
          {
            id: 'card-3',
            number: 3,
            title: 'Admissão: Marina Duarte, designer de interiores',
            labelIds: ['label-3'],
            assigneeId: 'person-1',
            dueDate: '2026-12-01',
          },
          {
            id: 'card-5',
            number: 5,
            title: 'Atualizar o guia de boas-vindas',
            description:
              'Incluir o termo de recebimento do equipamento e os cuidados com tecido que o atendimento pediu.',
            assigneeId: 'person-1',
            dueDate: '2026-12-12',
            checklist: [
              {
                id: 'item-1',
                text: 'Modelo do termo de recebimento do equipamento',
                done: true,
              },
              {
                id: 'item-2',
                text: 'Página sobre cuidados com tecido e garantia',
                done: false,
              },
            ],
          },
          {
            id: 'card-7',
            number: 7,
            title: 'Desligamento: Sônia Barros, atendente',
            description:
              'Contrato temporário que termina no dia 4 de dezembro.',
            labelIds: ['label-2'],
            assigneeId: 'person-1',
            dueDate: '2026-12-04',
          },
          {
            id: 'card-1',
            number: 1,
            title: 'Admissão: Lívia Campos, vendedora',
            labelIds: ['label-1'],
            assigneeId: 'person-3',
          },
          {
            id: 'card-6',
            number: 6,
            title: 'Desligamento: Paulo Mendes, vendedor',
            description:
              'Pediu para sair; o notebook que ele usava volta para o estoque pelo número de patrimônio.',
            labelIds: ['label-1'],
            assigneeId: 'person-1',
          },
        ],
      },
      {
        ...STATE_LANES.waiting,
        cards: [
          {
            id: 'card-2',
            number: 2,
            title: 'Admissão: Rafael Teixeira, analista financeiro',
            labelIds: ['label-2'],
            assigneeId: 'person-4',
          },
        ],
      },
      { ...STATE_LANES.done, cards: [] },
    ],
  });
}
