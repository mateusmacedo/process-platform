import type { BoardLabel, BoardLane } from './board';

/** Etiquetas do quadro inicial: a urgência e as duas áreas que pedem compras. */
export const sampleLabels: readonly BoardLabel[] = [
  { id: 'label-1', name: 'Urgente', color: 'danger' },
  { id: 'label-2', name: 'Administrativo', color: 'info' },
  { id: 'label-3', name: 'Logística', color: 'warning' },
];

/**
 * Quadro com que o painel começa enquanto não há API: compras de uma loja de móveis, nas mesmas colunas de estado do
 * trabalho que os quadros de demonstração da API usam. Nenhum card executa processo; o Pedido de compra com que o
 * catálogo começa pode ser iniciado em qualquer um deles.
 */
export const sampleLanes: readonly BoardLane[] = [
  {
    id: 'todo',
    title: 'A fazer',
    cards: [
      {
        id: 'item-1',
        title: 'Cadeiras ergonômicas para o escritório',
        description:
          'Doze cadeiras: as quebradas e o posto do analista financeiro novo.',
        labelIds: ['label-2'],
        checklist: [
          { id: 'item-1', text: 'Medir os postos de trabalho', done: true },
          { id: 'item-2', text: 'Pedir três cotações', done: false },
        ],
      },
      {
        id: 'item-2',
        title: 'Levantar as cadeiras quebradas',
        parentId: 'item-1',
      },
    ],
  },
  {
    id: 'doing',
    title: 'Em andamento',
    cards: [
      {
        id: 'item-4',
        title: 'Renegociar o frete com a transportadora',
        description:
          'O contrato vence em dezembro, e os atrasos viraram reclamação.',
        labelIds: ['label-1'],
      },
    ],
  },
  {
    id: 'waiting',
    title: 'Aguardando',
    cards: [
      {
        id: 'item-3',
        title: 'Confirmar a verba com o Financeiro',
        parentId: 'item-1',
      },
    ],
  },
  { id: 'done', title: 'Concluído', cards: [] },
];
