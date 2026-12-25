import { render, screen } from '@testing-library/react';

import type { Declarations } from '../model/declarations';
import {
  CORRELATION_DECLARATIONS,
  SUBSCRIBED_DECLARATIONS,
} from '../model/declarations-test-kit';
import { MessageCriterionNote } from './message-criterion-note';

const textOf = (declarations: Declarations, messageRef = 'm-pedido') => {
  render(
    <MessageCriterionNote
      messageRef={messageRef}
      declarations={declarations}
    />,
  );
  return screen.getByText(/^Esta espera/).textContent;
};

describe('MessageCriterionNote', () => {
  it('diz as chaves calculadas e as que a mensagem ainda leva da conversa', () => {
    expect(textOf(SUBSCRIBED_DECLARATIONS)).toBe(
      'Esta espera é por predicado: os dados do processo calculam a chave "Pedido", e a mesma mensagem chega a todas as esperas que casarem. A mensagem leva também a chave "Motivo": com valor na execução, ele precisa ser o mesmo.',
    );
  });

  it('só com chave calculada, diz o que acontece antes de o dado existir', () => {
    const [key] = SUBSCRIBED_DECLARATIONS.correlationKeys;

    expect(textOf({ ...SUBSCRIBED_DECLARATIONS, correlationKeys: [key] })).toBe(
      'Esta espera é por predicado: os dados do processo calculam a chave "Pedido", e a mesma mensagem chega a todas as esperas que casarem. Enquanto o dado não existir, só chega a mensagem endereçada à etapa.',
    );
  });

  it('por chave, diz que a mensagem é de uma execução só, com todas as chaves', () => {
    expect(
      textOf({ ...SUBSCRIBED_DECLARATIONS, correlationSubscriptions: [] }),
    ).toBe(
      'Esta espera é por chave: a mensagem chega a uma execução só, a que tiver o mesmo valor para as chaves "Pedido", "Motivo".',
    );
  });

  it('sem chave, diz que a espera casa só pelo nome', () => {
    expect(textOf(CORRELATION_DECLARATIONS, 'm-aviso')).toBe(
      'Esta espera casa só pelo nome: a mensagem não leva nenhuma chave de correlação e só é entregue quando uma única execução a espera.',
    );
  });

  it.each([undefined, 'm-sumiu'])(
    'sem mensagem escolhida, não diz nada (%s)',
    (messageRef) => {
      const { container } = render(
        <MessageCriterionNote
          messageRef={messageRef}
          declarations={SUBSCRIBED_DECLARATIONS}
        />,
      );

      expect(container.textContent).toBe('');
    },
  );
});
