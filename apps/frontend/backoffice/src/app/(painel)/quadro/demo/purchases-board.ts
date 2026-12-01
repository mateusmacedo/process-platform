import type { Board } from '../model/board';
import {
  chose,
  commented,
  completed,
  delegated,
  raised,
  runScript,
  type ScriptStep,
  started,
} from './board-script';
import { PURCHASE_ID, publishedProcess, REPORT_ID } from './demo-processes';
import { paid, quotedAndReserved, received } from './purchase-steps';
import {
  ANA,
  BRUNO,
  CARLA,
  DIEGO,
  ELISA,
  purchasesStart,
} from './purchases-cards';

/** Uniformes das contratações, pedidos em outubro pela primeira versão: toda compra passava pela diretoria. */
function uniforms(): readonly ScriptStep[] {
  const cardId = 'card-4';
  const process = publishedProcess({ definitionId: PURCHASE_ID, version: 1 });
  return [
    started({ at: '2026-10-12T13:05:00.000Z', cardId, by: ELISA, process }),
    completed({
      at: '2026-10-12T13:20:00.000Z',
      cardId,
      by: ELISA,
      stepRef: 'request',
      values: {
        item: 'Uniformes e crachás para as contratações da loja e do depósito',
        valor: '1450',
        tipo: 'Material de consumo',
        centro_de_custo: 'Lojas',
        data_desejada: '2026-10-23',
        urgente: false,
        justificativa: 'Kit das admissões de outubro e novembro.',
      },
    }),
    chose({
      at: '2026-10-13T14:00:00.000Z',
      cardId,
      by: CARLA,
      stepRef: 'approve',
      exitIds: ['approved'],
      note: 'Previsto no custo das contratações.',
      values: { teto: '1500' },
    }),
    ...quotedAndReserved({
      cardId,
      day: '2026-10-14',
      supplier: 'Confecção Bom Corte',
      amount: '1380',
      delivery: '2026-10-20',
      reservation: 'RES-2026-0398',
    }),
    ...paid({
      cardId,
      day: '2026-10-15',
      order: 'OP-2026-1102',
      amount: '1380',
    }),
    received({ cardId, by: ELISA, day: '2026-10-20' }),
  ];
}

/** Relatório de outubro: a validação recusou uma vez, e os lançamentos foram corrigidos e consolidados de novo. */
function octoberReport(): readonly ScriptStep[] {
  const cardId = 'card-6';
  const process = publishedProcess({ definitionId: REPORT_ID });
  return [
    started({ at: '2026-10-31T21:00:00.000Z', cardId, by: BRUNO, process }),
    completed({
      at: '2026-10-31T21:10:00.000Z',
      cardId,
      by: BRUNO,
      stepRef: 'consolidate',
      values: { total: '48350', pedidos: '23' },
    }),
    chose({
      at: '2026-11-03T13:30:00.000Z',
      cardId,
      by: BRUNO,
      stepRef: 'validate',
      exitIds: ['rejected'],
      note: 'Dois pedidos pagos em setembro entraram em outubro.',
      values: { total_conferido: '46120' },
    }),
    completed({
      at: '2026-11-03T17:00:00.000Z',
      cardId,
      by: ANA,
      stepRef: 'fix',
      note: 'Datas de pagamento corrigidas em dois pedidos.',
    }),
    completed({
      at: '2026-11-03T17:30:00.000Z',
      cardId,
      by: BRUNO,
      stepRef: 'consolidate',
      values: { total: '46120', pedidos: '21' },
    }),
    chose({
      at: '2026-11-04T13:00:00.000Z',
      cardId,
      by: BRUNO,
      stepRef: 'validate',
      exitIds: ['approved'],
      note: 'O total confere com o extrato.',
      values: { total_conferido: '46120' },
    }),
    completed({
      at: '2026-11-04T13:20:00.000Z',
      cardId,
      by: BRUNO,
      stepRef: 'send',
    }),
  ];
}

/** Pedido do início de novembro, ainda pela primeira versão, recusado pela diretoria. */
function deliveryTablets(): readonly ScriptStep[] {
  const cardId = 'card-10';
  const process = publishedProcess({ definitionId: PURCHASE_ID, version: 1 });
  return [
    started({ at: '2026-11-02T13:00:00.000Z', cardId, by: DIEGO, process }),
    completed({
      at: '2026-11-02T13:20:00.000Z',
      cardId,
      by: DIEGO,
      stepRef: 'request',
      values: {
        item: 'Oito tablets com capa reforçada',
        valor: '22000',
        tipo: 'Bem patrimonial',
        centro_de_custo: 'Logística',
        urgente: false,
        justificativa:
          'Fotografar a montagem na entrega, como na reclamação da cadeira com o pé solto.',
      },
    }),
    chose({
      at: '2026-11-04T14:00:00.000Z',
      cardId,
      by: CARLA,
      stepRef: 'approve',
      exitIds: ['rejected'],
      note: 'Reapresentar junto com o contrato novo de frete.',
    }),
  ];
}

/** Compra acima da alçada, recusada pela diretoria. */
function deliveryTruck(): readonly ScriptStep[] {
  const cardId = 'card-5';
  const process = publishedProcess({ definitionId: PURCHASE_ID });
  return [
    started({ at: '2026-11-16T14:00:00.000Z', cardId, by: DIEGO, process }),
    completed({
      at: '2026-11-16T14:20:00.000Z',
      cardId,
      by: DIEGO,
      stepRef: 'request',
      values: {
        item: 'Caminhão baú para entregas próprias',
        valor: '189000',
        tipo: 'Bem patrimonial',
        centro_de_custo: 'Logística',
        urgente: false,
        justificativa:
          'Os atrasos da transportadora viraram reclamação e reembolso.',
      },
    }),
    chose({
      at: '2026-11-18T13:10:00.000Z',
      cardId,
      by: CARLA,
      stepRef: 'approve',
      exitIds: ['rejected'],
      note: 'Antes de comprar, renegociar o contrato de frete.',
    }),
  ];
}

/**
 * Bem patrimonial abaixo da alçada, do pedido ao registro: o número de patrimônio que o Financeiro grava aqui é o que
 * a admissão do analista cita no termo de recebimento.
 */
function analystNotebook(): readonly ScriptStep[] {
  const cardId = 'card-11';
  const process = publishedProcess({ definitionId: PURCHASE_ID });
  return [
    started({ at: '2026-11-16T15:00:00.000Z', cardId, by: ELISA, process }),
    completed({
      at: '2026-11-16T15:10:00.000Z',
      cardId,
      by: ELISA,
      stepRef: 'request',
      values: {
        item: 'Notebook para o analista financeiro',
        valor: '4200',
        tipo: 'Bem patrimonial',
        centro_de_custo: 'Administrativo',
        data_desejada: '2026-11-20',
        urgente: true,
        justificativa:
          'O analista financeiro começa no dia 23, e não há notebook livre no estoque.',
      },
    }),
    ...quotedAndReserved({
      cardId,
      day: '2026-11-17',
      supplier: 'Infotec Distribuidora',
      amount: '3980',
      delivery: '2026-11-19',
      reservation: 'RES-2026-0419',
    }),
    ...paid({
      cardId,
      day: '2026-11-18',
      order: 'OP-2026-1163',
      amount: '3980',
    }),
    received({ cardId, by: ELISA, day: '2026-11-19' }),
    completed({
      at: '2026-11-20T13:00:00.000Z',
      cardId,
      by: BRUNO,
      stepRef: 'register-asset',
      values: { numeros: 'PAT-2026-0517', local: 'Escritório, Financeiro' },
    }),
  ];
}

/** Serviço abaixo da alçada, do pedido ao recebimento: não é bem patrimonial, e a compra encerra sem registro. */
function receiptTerms(): readonly ScriptStep[] {
  const cardId = 'card-12';
  const process = publishedProcess({ definitionId: PURCHASE_ID });
  return [
    started({ at: '2026-11-16T16:00:00.000Z', cardId, by: ELISA, process }),
    completed({
      at: '2026-11-16T16:10:00.000Z',
      cardId,
      by: ELISA,
      stepRef: 'request',
      values: {
        item: 'Vinte blocos do termo de recebimento de equipamento',
        valor: '680',
        tipo: 'Serviço',
        centro_de_custo: 'Administrativo',
        data_desejada: '2026-11-21',
        urgente: false,
        justificativa:
          'O modelo novo do termo saiu com o guia de boas-vindas, e o analista financeiro assina o dele no dia 23.',
      },
    }),
    ...quotedAndReserved({
      cardId,
      day: '2026-11-17',
      supplier: 'Gráfica Central',
      amount: '640',
      delivery: '2026-11-20',
      reservation: 'RES-2026-0421',
    }),
    ...paid({
      cardId,
      day: '2026-11-18',
      order: 'OP-2026-1166',
      amount: '640',
    }),
    received({ cardId, by: ELISA, day: '2026-11-20' }),
  ];
}

/** Bem patrimonial acima da alçada, aprovado, pago e recebido: a compra só encerra quando o Financeiro registrar. */
function warehouseShelves(): readonly ScriptStep[] {
  const cardId = 'card-9';
  const process = publishedProcess({ definitionId: PURCHASE_ID });
  return [
    started({ at: '2026-11-10T13:00:00.000Z', cardId, by: ELISA, process }),
    completed({
      at: '2026-11-10T13:20:00.000Z',
      cardId,
      by: ELISA,
      stepRef: 'request',
      values: {
        item: 'Oito estantes porta-paletes',
        valor: '12600',
        tipo: 'Bem patrimonial',
        centro_de_custo: 'Logística',
        data_desejada: '2026-11-20',
        urgente: true,
        justificativa:
          'O depósito novo abre antes do Natal, com o conferente contratado.',
      },
    }),
    chose({
      at: '2026-11-11T14:00:00.000Z',
      cardId,
      by: CARLA,
      stepRef: 'approve',
      exitIds: ['approved'],
      note: 'Aprovado: sem as estantes o depósito não abre.',
      values: { teto: '13000' },
    }),
    ...quotedAndReserved({
      cardId,
      day: '2026-11-12',
      supplier: 'Metalúrgica Andrade',
      amount: '12100',
      delivery: '2026-11-19',
      reservation: 'RES-2026-0412',
    }),
    ...paid({
      cardId,
      day: '2026-11-13',
      order: 'OP-2026-1144',
      amount: '12100',
    }),
    received({ cardId, by: ELISA, day: '2026-11-19' }),
    commented({
      at: '2026-11-19T17:00:00.000Z',
      cardId,
      author: BRUNO,
      text: 'As oito estantes chegaram. Registro o patrimônio quando as plaquetas estiverem fixadas.',
    }),
  ];
}

/** Serviço abaixo da alçada, já no subprocesso de pagamento. */
function imageLicenses(): readonly ScriptStep[] {
  const cardId = 'card-3';
  const process = publishedProcess({ definitionId: PURCHASE_ID });
  return [
    started({ at: '2026-11-19T13:00:00.000Z', cardId, by: DIEGO, process }),
    completed({
      at: '2026-11-19T13:15:00.000Z',
      cardId,
      by: DIEGO,
      stepRef: 'request',
      values: {
        item: 'Cinco licenças anuais do editor de imagens',
        valor: '4800',
        tipo: 'Serviço',
        centro_de_custo: 'Vendas',
        data_desejada: '2026-11-30',
        urgente: false,
        justificativa:
          'As licenças do time do catálogo vencem em dezembro, e a designer nova entra no dia 1º.',
      },
    }),
    ...quotedAndReserved({
      cardId,
      day: '2026-11-20',
      supplier: 'Revenda Pixel',
      amount: '4500',
      delivery: '2026-11-27',
      reservation: 'RES-2026-0425',
    }),
    completed({
      at: '2026-11-25T13:00:00.000Z',
      cardId,
      by: BRUNO,
      stepRef: 'payment/pay-order',
      values: { numero: 'OP-2026-1187', valor_pago: '4500' },
    }),
  ];
}

/** Compra acima da alçada, parada na diretoria há mais de três dias: a exceção de prazo já mandou o lembrete. */
function salesNotebooks(): readonly ScriptStep[] {
  const cardId = 'card-1';
  const process = publishedProcess({ definitionId: PURCHASE_ID });
  return [
    started({ at: '2026-11-23T13:00:00.000Z', cardId, by: DIEGO, process }),
    completed({
      at: '2026-11-23T13:25:00.000Z',
      cardId,
      by: DIEGO,
      stepRef: 'request',
      values: {
        item: 'Seis notebooks para as novas contratações',
        valor: '18400',
        tipo: 'Bem patrimonial',
        centro_de_custo: 'Vendas',
        data_desejada: '2026-12-10',
        urgente: true,
        justificativa:
          'Um é da designer que entra em dezembro, em trabalho remoto; os outros são do time de vendas, um deles no lugar do que voltou com defeito no desligamento do vendedor.',
      },
    }),
    raised({
      at: '2026-11-26T13:25:00.000Z',
      cardId,
      by: ANA,
      stepRef: 'approve',
      eventId: 'approve-late',
    }),
    completed({
      at: '2026-11-26T13:40:00.000Z',
      cardId,
      by: ANA,
      stepRef: 'remind',
    }),
    commented({
      at: '2026-11-26T13:45:00.000Z',
      cardId,
      author: ANA,
      text: 'A Carla está em viagem até sexta. Pedi para olhar este pedido na volta.',
    }),
  ];
}

/** Compra abaixo da alçada: o orçamento já foi reservado, e as cotações viraram um card filho. */
function officeChairs(): readonly ScriptStep[] {
  const cardId = 'card-2';
  const process = publishedProcess({ definitionId: PURCHASE_ID });
  return [
    started({ at: '2026-11-24T14:00:00.000Z', cardId, by: ELISA, process }),
    completed({
      at: '2026-11-24T14:15:00.000Z',
      cardId,
      by: ELISA,
      stepRef: 'request',
      values: {
        item: 'Doze cadeiras ergonômicas',
        valor: '3200',
        tipo: 'Bem patrimonial',
        centro_de_custo: 'Administrativo',
        data_desejada: '2026-12-15',
        urgente: false,
        justificativa:
          'Trocar as quebradas e montar o posto do analista financeiro novo.',
      },
    }),
    completed({
      at: '2026-11-24T17:30:00.000Z',
      cardId,
      by: BRUNO,
      stepRef: 'budget',
      values: { reserva: 'RES-2026-0431' },
    }),
    delegated({
      at: '2026-11-25T12:30:00.000Z',
      cardId,
      by: ANA,
      stepRef: 'quotes',
      newId: 'card-13',
    }),
  ];
}

/**
 * Quadro de Compras: dez cards executam o pedido de compra ou o relatório mensal, cada um parado num ponto diferente
 * ou num desfecho, e dois são trabalho sem processo, um bloqueando o outro. Os roteiros rodam na ordem em que cada
 * card parou, que é a ordem em que os concluídos chegam à coluna de conclusão.
 */
export function purchasesBoard(): Board {
  return runScript({
    start: purchasesStart(),
    steps: [
      ...uniforms(),
      ...octoberReport(),
      ...deliveryTablets(),
      ...deliveryTruck(),
      ...analystNotebook(),
      ...receiptTerms(),
      ...warehouseShelves(),
      ...imageLicenses(),
      ...salesNotebooks(),
      ...officeChairs(),
    ],
  });
}
