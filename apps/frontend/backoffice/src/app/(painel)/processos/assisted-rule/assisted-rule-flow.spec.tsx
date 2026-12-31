import { fireEvent } from '@testing-library/react';

import type { SuggestionQuestion } from '@/shared/api/assistance-contract';

import {
  body,
  pass,
  press,
  pressNow,
  resolutionsOf,
  reveal,
  type Screen,
  until,
} from '../description/description-test-kit';
import { mockReactFlow } from '../react-flow-test-setup';
import {
  AT_LEAST,
  answer,
  askQuestion,
  branchCondition,
  DESCRIBE_RULE,
  editCondition,
  OBSOLETE,
  openOn,
  requestBox,
  select,
  sendRequest,
} from './assisted-rule-test-kit';

const EDITED = 'etapas.pedido.valor > 2000';
const TIMED_OUT = 'A resposta demorou mais que o prazo.';

const QUESTION: SuggestionQuestion = {
  question: 'A partir de qual valor?',
  options: ['Mil', 'Dois mil'],
  nodeId: 'alcada',
};

async function asked(): Promise<Screen> {
  const screen = await openOn('Alçada');
  await sendRequest();
  return screen;
}

async function proposed() {
  const screen = await asked();
  await answer({ screen, proposed: AT_LEAST });
  await until(() => body().getByRole('button', { name: 'Aplicar' }));
  return screen;
}

mockReactFlow();

afterEach(() => {
  vi.useRealTimers();
});

describe('assisted rule questions', () => {
  it('sends the answer to the model and gets the proposal', async () => {
    const screen = await asked();
    await askQuestion(screen, QUESTION);
    await until(() => body().getByText(QUESTION.question));

    await press('Mil');
    await pass(500);
    await answer({ screen, proposed: AT_LEAST, suggestionId: 's-2' });

    await until(() => body().getByRole('button', { name: 'Aplicar' }));
    const [, second] = screen.assistance.requestSuggestion.mock.calls;
    expect(second?.[0].request.answers).toEqual([
      { question: QUESTION.question, answer: 'Mil' },
    ]);
    expect(body().queryByText(QUESTION.question)).toBeNull();
  });
});

describe('assisted rule after the design changes', () => {
  it('discards the proposal as obsolete', async () => {
    const screen = await proposed();

    editCondition(EDITED);

    await until(() => body().getByText(OBSOLETE));
    expect(body().queryByRole('button', { name: 'Aplicar' })).toBeNull();
    expect(branchCondition()).toBe(EDITED);
    expect(resolutionsOf(screen)).toMatchObject([{ resolution: 'obsolete' }]);
  });

  it('keeps the failure message and records no outcome', async () => {
    const screen = await asked();
    screen.fake.finish('s-1', { status: 'failed', failure: 'timed_out' });
    await reveal(1);
    await until(() => body().getByText(TIMED_OUT));

    editCondition(EDITED);
    await pass(1000);

    expect(body().getByText(TIMED_OUT)).toBeTruthy();
    expect(body().queryByText(OBSOLETE)).toBeNull();
    expect(resolutionsOf(screen)).toEqual([]);
  });
});

describe('assisted rule with unknown data', () => {
  it('shows what was asked, what exists and keeps manual editing', async () => {
    const screen = await asked();
    screen.fake.finish('s-1', { status: 'failed', failure: 'unknown_data' });
    await reveal(1);

    await until(() =>
      body().getByText('Não há dado anterior para o que você pediu'),
    );

    expect(body().queryByText(/não existe/)).toBeNull();
    expect(body().getByText('Seu pedido: "quero mudar a regra"')).toBeTruthy();
    expect(body().getByText(/^Dados disponíveis: .*Valor/)).toBeTruthy();
    expect(body().queryByRole('button', { name: 'Aplicar' })).toBeNull();
    editCondition(EDITED);
    expect(branchCondition()).toBe(EDITED);
  });

  it('names the data that does not exist', async () => {
    const screen = await asked();
    screen.fake.finish('s-1', {
      status: 'failed',
      failure: 'unknown_data',
      unknownData: 'frete',
    });
    await reveal(1);

    await until(() =>
      body().getByText('Não há dado anterior para o que você pediu'),
    );

    expect(body().getByText('O dado "frete" não existe.')).toBeTruthy();
  });
});

describe('assisted rule left while generating', () => {
  it('cancels the request on the server when the element changes', async () => {
    const screen = await asked();
    await pass(500);
    const cancel = vi.spyOn(screen.assistance, 'cancelSuggestion');

    await select('Pedido');
    await pass(500);

    expect(cancel).toHaveBeenCalledTimes(1);
    expect(cancel.mock.calls[0]?.[0]).toMatchObject({ suggestionId: 's-1' });
  });
});

describe('assisted rule focus', () => {
  it('moves to the request box when it opens', async () => {
    await openOn('Alçada');

    fireEvent.click(await body().findByRole('button', { name: DESCRIBE_RULE }));

    expect(document.activeElement).toBe(requestBox());
  });

  it('returns to the command when the box is closed', async () => {
    await openOn('Alçada');
    fireEvent.click(await body().findByRole('button', { name: DESCRIBE_RULE }));

    await pressNow('Fechar');

    const command = body().getByRole('button', { name: DESCRIBE_RULE });
    expect(document.activeElement).toBe(command);
  });

  it('does not move when the proposal arrives, which is announced', async () => {
    await proposed();

    const region = body().getByRole('region', { name: 'Proposta' });

    expect(region.contains(document.activeElement)).toBe(false);
  });

  it.each(['Aplicar', 'Descartar'])(
    'returns to the command after "%s"',
    async (action) => {
      await proposed();

      await press(action);

      const command = await until(() =>
        body().getByRole('button', { name: DESCRIBE_RULE }),
      );
      expect(document.activeElement).toBe(command);
    },
  );
});
