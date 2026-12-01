import type {
  Board,
  BoardCardType,
  BoardLabel,
  BoardPerson,
} from '../model/board';
import { createBoard } from '../model/board-state';
import { STATE_LANES, STATE_RULES } from './state-lanes';

/** Quem trabalha no quadro de Compras; os nomes são os mesmos da trilha das execuções. */
export const ANA = 'Ana Lima';
export const BRUNO = 'Bruno Reis';
export const CARLA = 'Carla Nunes';
export const DIEGO = 'Diego Prado';
export const ELISA = 'Elisa Moraes';

const people: readonly BoardPerson[] = [
  { id: 'person-1', name: ANA },
  { id: 'person-2', name: BRUNO },
  { id: 'person-3', name: CARLA },
  { id: 'person-4', name: DIEGO },
  { id: 'person-5', name: ELISA },
];

const labels: readonly BoardLabel[] = [
  { id: 'label-1', name: 'Urgente', color: 'danger' },
  { id: 'label-2', name: 'Vendas', color: 'primary' },
  { id: 'label-3', name: 'Logística', color: 'warning' },
  { id: 'label-4', name: 'Administrativo', color: 'secondary' },
];

/** Tipos de card de Compras; o relatório e o termo ficam no tipo padrão. */
const cardTypes: readonly BoardCardType[] = [
  { id: 'type-1', name: 'Pedido', color: 'primary' },
  { id: 'type-2', name: 'Negociação', color: 'info' },
];

const ORDER = 'type-1';
const NEGOTIATION = 'type-2';

/**
 * O quadro de Compras antes de qualquer processo começar. Cada card está na coluna do estado em que o trabalho dele
 * ficou; o card cujo processo termina sai daqui para a coluna de conclusão, pela regra do quadro.
 */
export function purchasesStart(): Board {
  return createBoard({
    labels,
    config: {
      keyPrefix: 'CMP',
      people,
      cardTypes,
      doneLaneId: STATE_LANES.done.id,
      rules: STATE_RULES,
    },
    lanes: [
      {
        ...STATE_LANES.todo,
        cards: [
          {
            id: 'card-8',
            typeId: NEGOTIATION,
            number: 8,
            title: 'Trocar o fornecedor de embalagens',
            description:
              'Caixas reforçadas contra risco no transporte; depende do novo contrato de frete.',
            labelIds: ['label-3'],
            assigneeId: 'person-5',
            blockedBy: ['card-7'],
          },
        ],
      },
      {
        ...STATE_LANES.doing,
        cards: [
          {
            id: 'card-7',
            typeId: NEGOTIATION,
            number: 7,
            title: 'Renegociar o frete com a transportadora',
            description:
              'O contrato vence em dezembro, o frete subiu 14% e os atrasos viraram reclamação.',
            labelIds: ['label-3'],
            assigneeId: 'person-1',
            dueDate: '2026-12-05',
            checklist: [
              {
                id: 'item-1',
                text: 'Levantar o volume enviado no ano',
                done: true,
              },
              {
                id: 'item-2',
                text: 'Pedir proposta a duas transportadoras',
                done: false,
              },
              {
                id: 'item-3',
                text: 'Marcar a reunião de renegociação',
                done: false,
              },
            ],
          },
          {
            id: 'card-2',
            typeId: ORDER,
            number: 2,
            title: 'Cadeiras ergonômicas para o escritório',
            description:
              'Doze cadeiras: as quebradas e o posto do analista financeiro que entrou em novembro.',
            labelIds: ['label-4'],
            assigneeId: 'person-1',
            dueDate: '2026-12-15',
          },
          {
            id: 'card-3',
            typeId: ORDER,
            number: 3,
            title: 'Licenças do editor de imagens',
            description:
              'Licenças do time do catálogo, incluindo a da designer que entra em dezembro.',
            labelIds: ['label-2'],
            assigneeId: 'person-2',
            dueDate: '2026-11-30',
          },
          {
            id: 'card-9',
            typeId: ORDER,
            number: 9,
            title: 'Estantes porta-paletes para o depósito',
            description:
              'O depósito novo abre antes do Natal, já com o conferente contratado.',
            labelIds: ['label-3'],
            assigneeId: 'person-5',
          },
          {
            id: 'card-4',
            typeId: ORDER,
            number: 4,
            title: 'Uniformes e crachás da loja e do depósito',
            description: 'Kit das contratações de outubro e novembro.',
            labelIds: ['label-4'],
            assigneeId: 'person-1',
          },
          {
            id: 'card-6',
            number: 6,
            title: 'Relatório de compras de outubro',
            description:
              'A diretoria pediu para separar o custo das admissões do mês.',
            assigneeId: 'person-2',
          },
          {
            id: 'card-11',
            typeId: ORDER,
            number: 11,
            title: 'Notebook do analista financeiro',
            description:
              'Equipamento do analista que entrou em novembro; o número de patrimônio vai para o termo de recebimento dele.',
            labelIds: ['label-1', 'label-4'],
            assigneeId: 'person-1',
          },
          {
            id: 'card-12',
            number: 12,
            title: 'Impressão do termo de recebimento de equipamento',
            description:
              'Blocos do termo no modelo novo do guia de boas-vindas, para a entrega de equipamento nas admissões.',
            labelIds: ['label-4'],
            assigneeId: 'person-1',
          },
        ],
      },
      {
        ...STATE_LANES.waiting,
        cards: [
          {
            id: 'card-1',
            typeId: ORDER,
            number: 1,
            title: 'Notebooks para as novas contratações',
            description:
              'Seis notebooks: o da designer que entra em dezembro e os do time de vendas.',
            labelIds: ['label-1', 'label-2'],
            assigneeId: 'person-1',
            dueDate: '2026-12-10',
          },
          {
            id: 'card-10',
            typeId: ORDER,
            number: 10,
            title: 'Tablets para registrar a entrega',
            description:
              'Fotografar o móvel montado na casa do cliente, para responder às reclamações com prova.',
            labelIds: ['label-3'],
            assigneeId: 'person-1',
          },
          {
            id: 'card-5',
            typeId: ORDER,
            number: 5,
            title: 'Caminhão próprio para entregas',
            description:
              'Proposta para acabar com os atrasos da transportadora.',
            labelIds: ['label-3'],
            assigneeId: 'person-1',
          },
        ],
      },
      { ...STATE_LANES.done, cards: [] },
    ],
  });
}
