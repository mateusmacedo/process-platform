import {
  body,
  press,
  type Screen,
  until,
} from '../description/description-test-kit';
import { mockReactFlow } from '../react-flow-test-setup';
import {
  APPLIED_CONDITION,
  AT_LEAST,
  answer,
  branchCondition,
  CONDITION,
  type DesignOptions,
  openOn,
  sendRequest,
  withUnguaranteed,
} from './assisted-rule-test-kit';

const MAY_NOT_HAVE_RUN =
  'O bloco Pedido pode não ter rodado neste caminho; sem o dado, a escolha fica com uma pessoa';
const MANUAL_DECISION =
  'Esta decisão é tomada por uma pessoa; a condição só vale com "Decidir sozinho".';
const MARK_AUTOMATIC = 'Marcar "Decidir sozinho"';

interface Proposing extends DesignOptions {
  readonly sourceExcerpt?: string;
  readonly prepare?: (screen: Screen) => void;
}

async function proposed({ sourceExcerpt, prepare, ...design }: Proposing = {}) {
  const screen = await openOn('Alçada', design);
  prepare?.(screen);
  await sendRequest();
  await answer({ screen, proposed: AT_LEAST, sourceExcerpt });
  await until(() => body().getByRole('button', { name: 'Aplicar' }));
  return screen;
}

mockReactFlow();

afterEach(() => {
  vi.useRealTimers();
});

describe('assisted rule over data that may not exist', () => {
  it('warns before the rule is applied', async () => {
    const data = [
      {
        nodeId: 'alcada',
        branchId: 'alto',
        dataNodeId: 'pedir',
        dataKey: 'valor',
      },
    ];

    await proposed({
      prepare: (screen) => withUnguaranteed({ screen, data }),
    });

    await until(() => body().getByText(MAY_NOT_HAVE_RUN));
    expect(branchCondition()).toBe(CONDITION);
  });
});

describe('assisted rule interpreted value', () => {
  it('shows the number read from the words', async () => {
    await proposed({ sourceExcerpt: 'mil' });

    const value = body().getByText('Valor interpretado: 1.000');

    expect(value.textContent).toContain('(de "mil")');
  });

  it('shows the number even when the words already are the number', async () => {
    await proposed({ sourceExcerpt: '1000' });

    expect(body().getByText('Valor interpretado: 1.000')).toBeTruthy();
  });
});

describe('assisted rule of a manual decision', () => {
  it('warns in the proposal', async () => {
    await proposed({ automatic: false });

    expect(body().getByText(MANUAL_DECISION)).toBeTruthy();
  });

  it('offers to decide alone only after applying', async () => {
    await proposed({ automatic: false });
    expect(body().queryByRole('button', { name: MARK_AUTOMATIC })).toBeNull();

    await press('Aplicar');
    expect(branchCondition()).toBe(APPLIED_CONDITION);
    await press(MARK_AUTOMATIC);

    const box = body().getByRole('checkbox', {
      name: 'Decidir sozinho pelas condições',
    }) as HTMLInputElement;
    expect(box.checked).toBe(true);
    expect(body().queryByRole('button', { name: MARK_AUTOMATIC })).toBeNull();
  });
});
