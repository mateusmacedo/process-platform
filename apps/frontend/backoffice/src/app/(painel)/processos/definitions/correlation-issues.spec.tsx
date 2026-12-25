import { fireEvent, screen, within } from '@testing-library/react';

import { CORRELATION_DECLARATIONS } from '../model/declarations-test-kit';
import { openDefinitionsTab } from './definitions-test-kit';

const MESSAGE = ['Mensagens', 'Mensagem pedido.recebido'] as const;
const PROPERTY = [
  'Correlação',
  'Propriedade de correlação Valor do pedido',
] as const;
const KEY = ['Correlação', 'Chave de correlação Pedido'] as const;

/** Cada código que a validação do `process` prende à correlação, com o `itemId` dele e o cartão em que ele aparece. */
describe('problemas da correlação nas definições', () => {
  it.each([
    ['message-retention', 'm-pedido', MESSAGE],
    ['message-without-correlation-key', 'm-pedido', MESSAGE],
    ['repeated-correlation-property-name', 'p-valor', PROPERTY],
    ['unknown-correlation-type', 'p-valor', PROPERTY],
    ['collection-correlation-type', 'p-valor', PROPERTY],
    ['missing-retrieval-expression', 'p-valor', PROPERTY],
    ['repeated-retrieval-expression', 'p-valor.m-pedido', PROPERTY],
    ['unknown-message', 'p-valor.m-pedido', PROPERTY],
    ['retrieval-expression-language', 'p-valor.m-pedido', PROPERTY],
    ['retrieval-expression-blank', 'p-valor.m-pedido', PROPERTY],
    ['retrieval-expression', 'p-valor.m-pedido', PROPERTY],
    ['correlation-type-mismatch', 'p-valor.m-pedido', PROPERTY],
    ['repeated-correlation-key-name', 'k-pedido', KEY],
    ['repeated-correlation-property', 'k-pedido.p-valor', KEY],
    ['unknown-correlation-property', 'k-pedido.p-sumiu', KEY],
    ['correlation-key-without-property', 'k-pedido', KEY],
    ['incomplete-correlation-key', 'k-pedido.p-valor.m-pago', KEY],
  ])('mostra %s, de %s, no lugar dele', (code, itemId, [tab, card]) => {
    const message = `Texto do serviço para ${code}.`;
    openDefinitionsTab({
      tab: 'Mensagens',
      initial: CORRELATION_DECLARATIONS,
      issues: [
        { key: `${code}:${itemId}`, severity: 'error', itemId, message },
      ],
    });
    fireEvent.click(screen.getByRole('tab', { name: tab }));

    const place = screen.getByRole('region', { name: card });

    expect(within(place).getByText(message)).toBeDefined();
    expect(screen.getAllByText(message)).toHaveLength(1);
  });
});
