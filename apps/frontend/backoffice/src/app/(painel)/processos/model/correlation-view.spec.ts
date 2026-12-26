import { keyViews } from './correlation-view';
import { type Declarations, EMPTY_DECLARATIONS } from './declarations';
import {
  CORRELATION_DECLARATIONS,
  SUBSCRIBED_DECLARATIONS,
} from './declarations-test-kit';
import { STRUCTURED_ITEM } from './structured-payload-test-kit';

const retrievalExpressions = [
  { messageRef: 'm-pedido', messagePath: 'mensagem.valor' },
];

/** Uma chave composta, com uma propriedade de cada tipo que a tela mostra de um jeito. */
const TYPED: Declarations = {
  ...CORRELATION_DECLARATIONS,
  correlationProperties: [
    { id: 'p-numero', name: 'Número', type: 'number', retrievalExpressions },
    { id: 'p-data', name: 'Entrega', type: 'date', retrievalExpressions },
    { id: 'p-pago', name: 'Pago', type: 'boolean', retrievalExpressions },
    { id: 'p-solto', retrievalExpressions },
    {
      id: 'p-pedido',
      name: 'Pedido inteiro',
      type: 'pedido_invalido',
      retrievalExpressions,
    },
  ],
};

const valuesOf = (values: Readonly<Record<string, unknown>>) =>
  keyViews({
    declarations: TYPED,
    readings: [{ key: 'k-pedido', values, missing: [] }],
  })[0].entries;

describe('keyViews', () => {
  it('mostra o valor de cada propriedade no tipo dela, com o id no lugar do nome que falta', () => {
    expect(
      valuesOf({
        'p-numero': 7,
        'p-data': '2026-12-25',
        'p-pago': true,
        'p-solto': '2026-12-25',
      }),
    ).toEqual([
      { label: 'Número', value: '7' },
      { label: 'Entrega', value: '25/12/2026' },
      { label: 'Pago', value: 'Sim' },
      { label: 'p-solto', value: '2026-12-25' },
    ]);
  });

  it('mostra a data que não se lê como veio, a marca negada e o valor vazio', () => {
    expect(
      valuesOf({ 'p-data': 'amanhã', 'p-pago': false, 'p-numero': null }),
    ).toEqual([
      { label: 'Entrega', value: 'amanhã' },
      { label: 'Pago', value: 'Não' },
      { label: 'Número', value: '—' },
    ]);
  });

  it('mostra a estrutura campo a campo, com o título de cada um', () => {
    expect(
      valuesOf({
        'p-pedido': { motivo: 'novo', em: '2026-12-25', extra: 1 },
      }),
    ).toEqual([
      {
        label: 'Pedido inteiro',
        value: 'Motivo: novo; em: 25/12/2026; extra: 1',
      },
    ]);
  });

  it('mostra o objeto e a lista de dentro da estrutura, sem nenhum valor cru', () => {
    const [entry] = keyViews({
      declarations: { ...TYPED, itemDefinitions: [STRUCTURED_ITEM] },
      readings: [
        {
          key: 'k-pedido',
          values: {
            'p-pedido': {
              itens: [{ produto: 'Caixa', quantidade: 2 }, { produto: 'Fita' }],
              cliente: { nome: 'Ana', endereco: { cidade: 'Recife' } },
              canais: ['site', 'loja'],
            },
          },
          missing: [],
        },
      ],
    })[0].entries;

    expect(entry?.value).toBe(
      'Cliente: (Nome: Ana; Endereço: (Cidade: Recife)); Canais: site, loja; Itens: (Produto: Caixa, Quantidade: 2), (Produto: Fita)',
    );
  });

  it('diz a chave ainda livre e a que ficou sem valor', () => {
    const free = keyViews({
      declarations: CORRELATION_DECLARATIONS,
      readings: [],
    });
    const failed = keyViews({
      declarations: CORRELATION_DECLARATIONS,
      readings: [{ key: 'k-pedido', values: {}, missing: ['Valor do pedido'] }],
    });

    expect(free).toMatchObject([{ name: 'Pedido', situation: 'free' }]);
    expect(failed).toMatchObject([
      {
        name: 'Pedido',
        situation: 'without-value',
        missing: ['Valor do pedido'],
      },
    ]);
  });

  it('diz de onde sai a chave calculada que ainda não tem valor, com leitura ou sem ela', () => {
    const waiting = {
      name: 'Pedido',
      situation: 'without-value',
      calculated: true,
      missing: ['Valor do pedido (etapas.pedido.valor)'],
    };
    const learned = { name: 'Motivo', situation: 'free', calculated: false };
    const missing = ['Valor do pedido'];

    expect(
      keyViews({ declarations: SUBSCRIBED_DECLARATIONS, readings: [] }),
    ).toMatchObject([waiting, learned]);
    expect(
      keyViews({
        declarations: SUBSCRIBED_DECLARATIONS,
        readings: [{ key: 'k-pedido', values: {}, missing }],
      }),
    ).toMatchObject([waiting, learned]);
  });

  it('diz que o valor da chave com assinatura sai dos dados do processo', () => {
    const [view] = keyViews({
      declarations: SUBSCRIBED_DECLARATIONS,
      readings: [{ key: 'k-pedido', values: { 'p-valor': 7 }, missing: [] }],
    });

    expect(view).toMatchObject({
      situation: 'filled',
      calculated: true,
      entries: [{ label: 'Valor do pedido', value: '7' }],
    });
  });

  it('põe no fim as chaves do processo chamado, com o nome que a trilha deu ou o id', () => {
    const calledBy = { stepRef: 'sub', name: 'Cobrança' };
    const views = keyViews({
      declarations: CORRELATION_DECLARATIONS,
      readings: [
        {
          key: 'k-pedido',
          name: 'Cobrança do pedido',
          calledBy,
          calculated: true,
          values: { x: { y: 1 } },
          missing: [],
        },
        { key: 'k-outra', values: { 'p-valor': 3 }, missing: [] },
      ],
    });

    expect(views).toMatchObject([
      { id: 'k-pedido', situation: 'free' },
      {
        id: 'sub:k-pedido',
        name: 'Cobrança do pedido',
        calledBy,
        calculated: true,
        entries: [{ label: 'x', value: 'y: 1' }],
      },
      { id: 'k-outra', name: 'k-outra' },
    ]);
  });

  it('sem definições nem valores, não há chave a mostrar', () => {
    expect(
      keyViews({ declarations: EMPTY_DECLARATIONS, readings: [] }),
    ).toEqual([]);
  });
});
