import { fireEvent, screen, within } from '@testing-library/react';

import { EMPTY_DECLARATIONS } from '../model/declarations';
import { openDefinitionsTab } from './definitions-test-kit';

const KEEP = { name: 'Guardar a mensagem que chega antes da espera' };
const AMOUNT = 'Prazo de retenção';
const UNIT = 'Unidade de prazo de retenção';

function openMessage(retention?: string, readOnly = false) {
  const seen = openDefinitionsTab({
    tab: 'Mensagens',
    readOnly,
    initial: {
      ...EMPTY_DECLARATIONS,
      messages: [{ id: 'm-1', name: 'aviso', retention }],
    },
  });
  const card = within(screen.getByRole('region', { name: 'Mensagem aviso' }));
  return { card, saved: () => seen.current.messages[0].retention };
}

type Card = ReturnType<typeof openMessage>['card'];

function write(card: Card, label: string, value: string) {
  fireEvent.change(card.getByLabelText(label), { target: { value } });
}

describe('prazo de retenção na aba Mensagens', () => {
  it('começa desligado, liga com 24 horas e desliga de novo', () => {
    const { card, saved } = openMessage();
    const keep = card.getByRole('checkbox', KEEP);

    expect(card.queryByLabelText(AMOUNT)).toBeNull();
    fireEvent.click(keep);
    expect(saved()).toBe('PT24H');
    fireEvent.click(keep);

    expect(saved()).toBeUndefined();
  });

  it('grava a quantidade e a unidade, dentro de 30 dias', () => {
    const { card, saved } = openMessage('PT500H');

    write(card, UNIT, 'days');
    expect(saved()).toBe('P30D');
    write(card, AMOUNT, '31');
    expect(card.getByText('Use um número inteiro de 1 a 30.')).toBeDefined();
    expect(saved()).toBe('P30D');
    write(card, AMOUNT, '7');
    write(card, UNIT, 'minutes');

    expect(saved()).toBe('PT7M');
  });

  it('não oferece semanas, que o prazo da mensagem não aceita', () => {
    const { card } = openMessage('PT1H');
    const options = within(card.getByLabelText(UNIT)).getAllByRole('option');

    expect(options.map((option) => option.textContent)).toEqual([
      'minutos',
      'horas',
      'dias',
    ]);
  });

  it('diz que o prazo gravado não serve e oferece outro', () => {
    const { card, saved } = openMessage('P45D');

    expect(card.getByText(/O prazo gravado, "P45D", não serve/)).toBeDefined();
    fireEvent.click(card.getByRole('button', { name: 'Usar 24 horas' }));

    expect(saved()).toBe('PT24H');
  });

  it('só lê sem a permissão de alterar', () => {
    const { card } = openMessage('PT2H', true);

    expect(card.getByRole('checkbox', KEEP).matches(':disabled')).toBe(true);
    expect(card.getByLabelText(AMOUNT).matches(':disabled')).toBe(true);
    expect(card.getByLabelText(UNIT).matches(':disabled')).toBe(true);
  });

  it('só lê o prazo que não serve, sem oferecer outro', () => {
    const { card } = openMessage('P45D', true);

    expect(card.getByText(/não serve/)).toBeDefined();
    expect(card.queryByRole('button', { name: 'Usar 24 horas' })).toBeNull();
  });
});
