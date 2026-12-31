import { fireEvent, waitFor, within } from '@testing-library/react';
import { fakeProcessApi } from '@/shared/api/process-api-fake';
import type { ValidationIssue } from '@/shared/api/process-contract';
import {
  body,
  openWorkspace,
  pressNow,
} from '../description/description-test-kit';
import { mockReactFlow } from '../react-flow-test-setup';
import {
  ABOVE,
  BROKEN,
  FROM,
  payloadOf,
  referenceDocument,
  referenceProcess,
} from './reference-flow.spec.fixture';

mockReactFlow();

const STALE = 'Resultado desatualizado: o desenho mudou';
const MISSING = 'O dado citado não existe.';
const CONDITION_INPUT = 'Condição do ramo Diretoria';

const ISSUE: ValidationIssue = {
  key: 'unknown_data:alcada:alto',
  code: 'rule-condition',
  severity: 'error',
  nodeId: 'alcada',
  itemId: 'alto',
  field: 'branches',
  message: MISSING,
};

async function openOn(condition: string) {
  const processes = fakeProcessApi([
    { name: 'Compras', document: payloadOf(referenceDocument(condition)) },
  ]);
  processes.respondSimulation(referenceProcess);
  processes.respondValidation((document) => ({
    issues: JSON.stringify(document).includes(BROKEN) ? [ISSUE] : [],
    levels: [],
  }));
  await openWorkspace({ processes });
}

async function selectDecision() {
  const canvas = body().getByLabelText('Canvas do processo');
  const title = await within(canvas).findByText('Alçada');
  const node = title.closest('.react-flow__node') as HTMLElement;
  fireEvent.keyDown(node, { key: 'Enter' });
  return node;
}

const conditionInput = () =>
  body().getByLabelText(CONDITION_INPUT) as HTMLInputElement;

const table = () => body().getByRole('region', { name: 'Expectativas' });

const limitRow = () => within(table()).getByRole('row', { name: /1\.000,00/ });

async function simulate() {
  await pressNow('Simular');
  await body().findByRole('region', { name: 'Expectativas' });
}

async function verifyLimit() {
  await simulate();
  const select = within(limitRow()).getByRole('combobox', {
    name: /^Esperado/,
  });
  const chosen = within(select).getByRole('option', {
    name: 'Compras',
  }) as HTMLOptionElement;
  fireEvent.change(select, { target: { value: chosen.value } });
  await pressNow('Rodar expectativas');
  await waitFor(() =>
    expect(limitRow().textContent).toContain('como esperado'),
  );
  await pressNow('Fechar');
}

async function expectStale() {
  await simulate();
  expect(table().textContent).toContain(STALE);
  expect(table().textContent).not.toContain('como esperado');
  expect(
    within(table()).getByRole('button', { name: 'Simular de novo' }),
  ).toBeTruthy();
}

describe('expectations kept by the editor', () => {
  it('conserva o resultado ao fechar e reabrir sem mudar o desenho', async () => {
    await openOn(ABOVE);
    await verifyLimit();

    await simulate();

    expect(limitRow().textContent).toContain('como esperado');
    expect(table().textContent).not.toContain(STALE);
  });

  it('marca desatualizado ao editar a condição', async () => {
    await openOn(ABOVE);
    await selectDecision();
    await verifyLimit();

    fireEvent.change(conditionInput(), { target: { value: FROM } });

    await expectStale();
  });

  it('continua desatualizado depois de desfazer a edição', async () => {
    await openOn(ABOVE);
    await selectDecision();
    await verifyLimit();

    fireEvent.change(conditionInput(), { target: { value: FROM } });
    fireEvent.keyDown(document.body, { key: 'z', ctrlKey: true });

    await expectStale();
  });

  it('marca desatualizado ao arrastar um bloco', async () => {
    await openOn(ABOVE);
    const node = await selectDecision();
    await verifyLimit();

    fireEvent.keyDown(node, { key: 'ArrowRight' });

    await expectStale();
  });

  it('propõe a troca do dado inexistente, pede confirmação e desfaz num passo', async () => {
    await openOn(BROKEN);
    await selectDecision();
    await simulate();
    await waitFor(() => expect(table().textContent).toContain(MISSING));
    expect(conditionInput().value).toBe(BROKEN);

    await pressNow('Confirmar');

    await waitFor(() => expect(conditionInput().value).toBe(ABOVE));
    fireEvent.keyDown(document.body, { key: 'z', ctrlKey: true });
    expect(conditionInput().value).toBe(BROKEN);
  });
});
