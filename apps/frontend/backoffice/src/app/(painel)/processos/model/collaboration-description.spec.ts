import type { Collaboration } from './collaboration';
import { elementDescription } from './collaboration-description';
import { SHOP_COLLABORATION } from './collaboration-test-kit';

describe('elementDescription', () => {
  it('diz o participante pelo nome e o fluxo com quem ele liga', () => {
    expect(elementDescription(SHOP_COLLABORATION, 'p-loja')).toBe('Loja');
    expect(elementDescription(SHOP_COLLABORATION, 'mf-pedido')).toBe(
      'Pedido, de Loja para Fornecedor',
    );
    expect(elementDescription(SHOP_COLLABORATION, 'col-compra')).toBe(
      'Compra com o fornecedor',
    );
    expect(elementDescription(SHOP_COLLABORATION, 'outro')).toBeUndefined();
  });

  it('não mostra id quando falta o nome ou o participante', () => {
    const unnamed: Collaboration = {
      id: 'c',
      participants: [{ id: 'p' }],
      messageFlows: [
        {
          id: 'm',
          sourceRef: { participantRef: 'p' },
          targetRef: { participantRef: 'sumiu' },
        },
      ],
    };

    expect(elementDescription(unnamed, 'c')).toBe('Colaboração sem nome');
    expect(elementDescription(unnamed, 'm')).toBe(
      'Fluxo sem nome, de Participante sem nome para um participante que não existe',
    );
  });
});
