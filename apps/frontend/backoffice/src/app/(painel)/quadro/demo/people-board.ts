import type { Board } from '../model/board';
import { setAssignee } from '../model/people';
import {
  commented,
  completed,
  delegated,
  moved,
  runScript,
  type ScriptStep,
  started,
} from './board-script';
import {
  OFFBOARDING_ID,
  ONBOARDING_ID,
  publishedProcess,
} from './demo-processes';
import {
  BRUNO,
  FERNANDA,
  GUSTAVO,
  GUSTAVO_ID,
  HELENA,
  peopleStart,
} from './people-cards';
import { STATE_LANES } from './state-lanes';

/** Admissão em loja e CLT, concluída: a decisão inclusiva abriu o uniforme e o exame. */
function storeSeller(): readonly ScriptStep[] {
  const cardId = 'card-1';
  const process = publishedProcess({ definitionId: ONBOARDING_ID });
  return [
    started({ at: '2026-10-26T13:00:00.000Z', cardId, by: FERNANDA, process }),
    completed({
      at: '2026-10-26T13:20:00.000Z',
      cardId,
      by: FERNANDA,
      stepRef: 'register',
      values: {
        nome: 'Lívia Campos',
        cargo: 'Vendedora',
        primeiro_dia: '2026-11-03',
        regime: 'CLT',
        local: 'Loja',
      },
    }),
    completed({
      at: '2026-10-26T14:00:00.000Z',
      cardId,
      by: GUSTAVO,
      stepRef: 'accounts',
      values: { email: 'livia.campos@lojademoveis.example' },
    }),
    completed({
      at: '2026-10-27T13:00:00.000Z',
      cardId,
      by: FERNANDA,
      stepRef: 'uniform',
    }),
    completed({
      at: '2026-10-27T13:30:00.000Z',
      cardId,
      by: FERNANDA,
      stepRef: 'exam',
      values: { data_do_exame: '2026-10-30' },
    }),
    completed({
      at: '2026-10-30T18:00:00.000Z',
      cardId,
      by: FERNANDA,
      stepRef: 'welcome',
    }),
    completed({
      at: '2026-11-03T12:30:00.000Z',
      cardId,
      by: HELENA,
      stepRef: 'first-day',
      values: { termo_assinado: true },
    }),
    completed({
      at: '2026-11-10T12:30:00.000Z',
      cardId,
      by: HELENA,
      stepRef: 'first-week',
    }),
    completed({
      at: '2026-11-10T17:00:00.000Z',
      cardId,
      by: HELENA,
      stepRef: 'check-in',
      values: {
        como_foi:
          'Aprendeu o sistema de orçamentos e já atendeu sozinha no sábado.',
        precisa_de_apoio: false,
      },
    }),
  ];
}

/**
 * Desligamento concluído: as três frentes fecharam, e o notebook voltou conferido pelo número de patrimônio, com
 * defeito. É por isso que a admissão remota não achou equipamento livre no estoque.
 */
function sellerOffboarding(): readonly ScriptStep[] {
  const cardId = 'card-6';
  const process = publishedProcess({ definitionId: OFFBOARDING_ID });
  return [
    started({ at: '2026-11-03T14:00:00.000Z', cardId, by: FERNANDA, process }),
    completed({
      at: '2026-11-03T14:15:00.000Z',
      cardId,
      by: FERNANDA,
      stepRef: 'register',
      values: {
        nome: 'Paulo Mendes',
        ultimo_dia: '2026-11-14',
        motivo: 'Pedido do colaborador',
        patrimonio: 'PAT-2025-0311',
      },
    }),
    completed({
      at: '2026-11-06T14:00:00.000Z',
      cardId,
      by: BRUNO,
      stepRef: 'settle',
      values: { valor: '6840' },
    }),
    completed({
      at: '2026-11-14T21:00:00.000Z',
      cardId,
      by: GUSTAVO,
      stepRef: 'revoke',
      values: { bloqueado_em: '2026-11-14' },
    }),
    completed({
      at: '2026-11-14T21:20:00.000Z',
      cardId,
      by: GUSTAVO,
      stepRef: 'collect',
      note: 'Teclado com teclas falhando: vai para o reparo antes de voltar ao estoque.',
      values: {
        patrimonio_devolvido: 'PAT-2025-0311',
        estado: 'Precisa de reparo',
      },
    }),
    completed({
      at: '2026-11-14T21:30:00.000Z',
      cardId,
      by: FERNANDA,
      stepRef: 'notify',
    }),
  ];
}

/**
 * Admissão PJ no escritório: nenhum preparo extra se aplicou, o termo do primeiro dia cita o patrimônio que a compra
 * do notebook registrou, e a execução espera a primeira semana passar.
 */
function officeAnalyst(): readonly ScriptStep[] {
  const cardId = 'card-2';
  const process = publishedProcess({ definitionId: ONBOARDING_ID });
  return [
    started({ at: '2026-11-16T13:00:00.000Z', cardId, by: FERNANDA, process }),
    completed({
      at: '2026-11-16T13:15:00.000Z',
      cardId,
      by: FERNANDA,
      stepRef: 'register',
      values: {
        nome: 'Rafael Teixeira',
        cargo: 'Analista financeiro',
        primeiro_dia: '2026-11-23',
        regime: 'PJ',
        local: 'Escritório',
      },
    }),
    completed({
      at: '2026-11-16T14:30:00.000Z',
      cardId,
      by: GUSTAVO,
      stepRef: 'accounts',
      values: { email: 'rafael.teixeira@lojademoveis.example' },
    }),
    completed({
      at: '2026-11-19T13:00:00.000Z',
      cardId,
      by: FERNANDA,
      stepRef: 'welcome',
    }),
    completed({
      at: '2026-11-23T12:30:00.000Z',
      cardId,
      by: BRUNO,
      stepRef: 'first-day',
      note: 'Notebook entregue com o termo assinado; a cadeira ergonômica ainda está em compra.',
      values: { patrimonio_entregue: 'PAT-2026-0517', termo_assinado: true },
    }),
  ];
}

/**
 * Admissão remota e CLT: o exame já foi agendado, e o envio do notebook virou um card filho, com TI. O filho espera a
 * compra dos notebooks, que é quem vai produzir o número de patrimônio que a etapa pede.
 */
function remoteDesigner(): readonly ScriptStep[] {
  const cardId = 'card-3';
  const dispatchId = 'card-8';
  const process = publishedProcess({ definitionId: ONBOARDING_ID });
  return [
    started({ at: '2026-11-23T14:00:00.000Z', cardId, by: FERNANDA, process }),
    completed({
      at: '2026-11-23T14:20:00.000Z',
      cardId,
      by: FERNANDA,
      stepRef: 'register',
      values: {
        nome: 'Marina Duarte',
        cargo: 'Designer de interiores',
        primeiro_dia: '2026-12-01',
        regime: 'CLT',
        local: 'Remoto',
      },
    }),
    completed({
      at: '2026-11-23T15:00:00.000Z',
      cardId,
      by: GUSTAVO,
      stepRef: 'accounts',
      values: { email: 'marina.duarte@lojademoveis.example' },
    }),
    completed({
      at: '2026-11-24T13:00:00.000Z',
      cardId,
      by: FERNANDA,
      stepRef: 'exam',
      values: { data_do_exame: '2026-11-27' },
    }),
    delegated({
      at: '2026-11-24T13:30:00.000Z',
      cardId,
      by: FERNANDA,
      stepRef: 'ship',
      newId: dispatchId,
    }),
    {
      at: '2026-11-24T13:35:00.000Z',
      update: (board) =>
        setAssignee({ board, cardId: dispatchId, assigneeId: GUSTAVO_ID }),
    },
    commented({
      at: '2026-11-24T14:00:00.000Z',
      cardId: dispatchId,
      author: GUSTAVO,
      text: 'Não há notebook livre no estoque: o que voltou do desligamento do Paulo está no reparo. O envio espera a compra dos notebooks, ainda na diretoria.',
    }),
    moved({
      at: '2026-11-24T14:05:00.000Z',
      cardId: dispatchId,
      laneId: STATE_LANES.waiting.id,
    }),
  ];
}

/** Desligamento em andamento: a rescisão já foi calculada, e os acessos e o equipamento ficam para o último dia. */
function attendantOffboarding(): readonly ScriptStep[] {
  const cardId = 'card-7';
  const process = publishedProcess({ definitionId: OFFBOARDING_ID });
  return [
    started({ at: '2026-11-25T13:00:00.000Z', cardId, by: FERNANDA, process }),
    completed({
      at: '2026-11-25T13:15:00.000Z',
      cardId,
      by: FERNANDA,
      stepRef: 'register',
      values: {
        nome: 'Sônia Barros',
        ultimo_dia: '2026-12-04',
        motivo: 'Fim de contrato',
        patrimonio: 'PAT-2024-0098',
      },
    }),
    completed({
      at: '2026-11-27T14:00:00.000Z',
      cardId,
      by: BRUNO,
      stepRef: 'settle',
      values: { valor: '4310' },
    }),
    commented({
      at: '2026-11-27T14:30:00.000Z',
      cardId,
      author: FERNANDA,
      text: 'As respostas prontas sobre prazo de entrega, que a Sônia mantinha, passam para o Igor.',
    }),
  ];
}

/** Proposta aceita ontem: o processo começou, e a admissão ainda não foi registrada. */
function depotChecker(): readonly ScriptStep[] {
  const process = publishedProcess({ definitionId: ONBOARDING_ID });
  return [
    started({
      at: '2026-11-27T18:00:00.000Z',
      cardId: 'card-4',
      by: FERNANDA,
      process,
    }),
  ];
}

/**
 * Quadro de Pessoas: quatro admissões e dois desligamentos em pontos diferentes dos processos, e um card de trabalho
 * sem processo. Os roteiros rodam na ordem em que cada card parou.
 */
export function peopleBoard(): Board {
  return runScript({
    start: peopleStart(),
    steps: [
      ...storeSeller(),
      ...sellerOffboarding(),
      ...officeAnalyst(),
      ...remoteDesigner(),
      ...attendantOffboarding(),
      ...depotChecker(),
    ],
  });
}
