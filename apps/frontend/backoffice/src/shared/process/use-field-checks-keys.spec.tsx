import { act, renderHook } from '@testing-library/react';
import type { ReactNode } from 'react';

import { type ApiResult, failed, succeeded } from '@/shared/api/api-result';
import type { FieldCheckVerdict } from '@/shared/api/field-check-contract';
import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import type { TaskFieldCheck } from '@/shared/api/task-api';
import type { TaskField } from '@/shared/api/task-contract';

import { fieldKey } from './fields';
import {
  FIELD_CHECK_RETRY_DELAYS_MS,
  useFieldChecks,
} from './use-field-checks';

const FIELD: TaskField = {
  id: 'f-1',
  label: 'CNPJ',
  type: 'text',
  required: true,
  check: {
    connectionId: 'conn-1',
    path: '/cnpj/{valor}',
    message: 'CNPJ não encontrado.',
    whenUnavailable: 'allow',
  },
};

const ACCEPTED = succeeded<FieldCheckVerdict>({
  result: 'accepted',
  message: null,
});

const NETWORK = failed({ kind: 'network' });

const IN_PROGRESS = failed({
  kind: 'conflict',
  status: 409,
  problem: { type: 'conflict', title: 'Em andamento.', status: 409 },
});

function values(value: string) {
  return { [FIELD.id]: value, [fieldKey(FIELD)]: value };
}

function mount(answers: ApiResult<FieldCheckVerdict>[]) {
  const checkField = vi.fn((_check: TaskFieldCheck) =>
    Promise.resolve(answers.shift() ?? ACCEPTED),
  );
  const api = { tasks: { checkField } } as unknown as PanelApi;
  const wrapper = ({ children }: Readonly<{ children: ReactNode }>) => (
    <PanelApiProvider value={api}>{children}</PanelApiProvider>
  );
  const hook = renderHook(
    () => useFieldChecks({ workspaceId: 'w-1', taskId: 't-1' }),
    { wrapper },
  );
  const keys = () => checkField.mock.calls.map(([sent]) => sent.idempotencyKey);
  async function verify(value: string) {
    await act(async () => {
      hook.result.current.verify({
        field: FIELD,
        values: values(value),
        again: true,
      });
    });
  }
  const status = (value: string) =>
    hook.result.current.stateOf(FIELD, values(value))?.status;
  return { checkField, keys, verify, status };
}

async function pass(delayMs: number) {
  await act(() => vi.advanceTimersByTimeAsync(delayMs));
}

describe('chave da conferência de campo', () => {
  beforeEach(() => vi.useFakeTimers());
  afterEach(() => vi.useRealTimers());

  it('repete a chave depois de uma falha e troca quando o valor muda', async () => {
    const { keys, verify } = mount([NETWORK]);

    await verify('111');
    await verify('111');
    await verify('222');

    const [first, second, third] = keys();
    expect(first).toBeTruthy();
    expect(second).toBe(first);
    expect(third).not.toBe(first);
  });

  it('espera e tenta de novo com a mesma chave a conferência em andamento', async () => {
    const { keys, verify, status } = mount([IN_PROGRESS]);

    await verify('111');
    expect(status('111')).toBe('checking');
    await pass(FIELD_CHECK_RETRY_DELAYS_MS[0]);

    expect(status('111')).toBe('accepted');
    const [first, second] = keys();
    expect(second).toBe(first);
  });

  it('desiste depois do limite e mostra a API como indisponível', async () => {
    const attempts = FIELD_CHECK_RETRY_DELAYS_MS.length + 1;
    const { checkField, verify, status } = mount(
      Array.from({ length: attempts }, () => IN_PROGRESS),
    );

    await verify('111');
    for (const delayMs of FIELD_CHECK_RETRY_DELAYS_MS) {
      await pass(delayMs);
    }
    await pass(60_000);

    expect(status('111')).toBe('unavailable');
    expect(checkField).toHaveBeenCalledTimes(attempts);
  });

  it('para de tentar quando o valor muda', async () => {
    const { checkField, verify } = mount([IN_PROGRESS]);

    await verify('111');
    await verify('222');
    await pass(60_000);

    expect(checkField).toHaveBeenCalledTimes(2);
  });
});
