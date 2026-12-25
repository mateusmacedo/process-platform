import { SHOP_COLLABORATION } from '../model/collaboration-test-kit';
import type { Declarations } from '../model/declarations';
import {
  CORRELATION_DECLARATIONS,
  EVENT_DECLARATIONS,
  SERVICE_DECLARATIONS,
} from '../model/declarations-test-kit';
import type { ProcessIssue } from '../model/issues';
import { openingTab } from './definitions-opening';

const DECLARATIONS: Declarations = {
  ...EVENT_DECLARATIONS,
  collaboration: SHOP_COLLABORATION,
  correlationProperties: CORRELATION_DECLARATIONS.correlationProperties,
  correlationKeys: CORRELATION_DECLARATIONS.correlationKeys,
  interfaces: SERVICE_DECLARATIONS.interfaces,
  supportedInterfaceRefs: ['i-sumiu'],
};

function issueOf(itemId: string | undefined, nodeId?: string): ProcessIssue {
  return {
    key: `x:${itemId}`,
    message: 'Problema.',
    severity: 'error',
    itemId,
    nodeId,
  };
}

const open = (...issues: readonly ProcessIssue[]) =>
  openingTab({ declarations: DECLARATIONS, issues });

describe('openingTab', () => {
  it('abre nos itens de dados sem problema nas definições', () => {
    expect(open()).toBe('items');
    expect(open(issueOf('ramo', 'decisao'))).toBe('items');
  });

  it.each([
    ['a colaboração', 'col-compra', 'collaboration'],
    ['um participante', 'p-fornecedor', 'collaboration'],
    ['um fluxo de mensagem', 'mf-pedido', 'collaboration'],
    ['uma interface', 'i-estoque', 'interfaces'],
    ['uma operação', 'o-reservar', 'interfaces'],
    ['uma interface oferecida que não existe', 'i-sumiu', 'interfaces'],
    ['uma propriedade de correlação', 'p-valor', 'correlation'],
    ['uma chave de correlação', 'k-pedido', 'correlation'],
    ['uma linha da chave', 'k-pedido.p-sumiu', 'correlation'],
    ['um erro', 'e-estoque', 'error'],
    ['uma escalação reutilizável', 'r-atraso', 'escalation'],
    ['um sinal', 's-pago', 'signal'],
    ['um item de dados', 'pedido_invalido', 'items'],
    ['um campo de um item', 'pedido_invalido.motivo', 'items'],
    ['o que não existe mais', 'sumiu', 'items'],
  ])('abre na aba do único problema: %s', (_case, itemId, tab) => {
    expect(open(issueOf(itemId))).toBe(tab);
  });

  it('abre nos serviços com o problema da lista das interfaces oferecidas, que vem sem dono', () => {
    expect(
      open({ ...issueOf(undefined), key: 'repeated-supported-interface' }),
    ).toBe('interfaces');
  });

  it('com problemas em mais de uma aba, abre na primeira', () => {
    expect(open(issueOf('p-loja'), issueOf('e-estoque'))).toBe('items');
    expect(open(issueOf('p-loja'), issueOf('mf-pedido'))).toBe('collaboration');
  });

  it('o problema escolhido decide a aba, mesmo com outros', () => {
    const issues = [issueOf('p-loja'), issueOf('e-estoque')];

    expect(
      openingTab({ declarations: DECLARATIONS, issues, issue: issues[1] }),
    ).toBe('error');
    expect(
      openingTab({
        declarations: DECLARATIONS,
        issues,
        issue: issueOf(undefined),
      }),
    ).toBe('items');
  });
});
