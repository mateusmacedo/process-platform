import {
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from '@testing-library/react';

import { failed } from '@/shared/api/api-result';
import {
  type FakeProcessSeed,
  fakeProcessApi,
} from '@/shared/api/process-api-fake';
import { PlanOfDocumentProvider } from '@/shared/process/plan-of-document-context';
import { ProcessProviders } from '@/shared/process/process-providers-test-kit';

import { planOfDocument } from '../../processos/version-plan';
import type { BoardStartBinding } from '../model/board';
import { boardProcess } from '../model/process-test-data';
import { published } from '../process-test-kit';
import { StartBindingsField } from './start-bindings-field';

const lanes = [
  { id: 'todo', title: 'A fazer', cards: [] },
  { id: 'doing', title: 'Em andamento', cards: [] },
  { id: 'done', title: 'Concluído', cards: [] },
];
const cardTypes = [{ id: 'order', name: 'Pedido', color: 'primary' }] as const;
const any: BoardStartBinding = {
  id: 'start-1',
  laneId: 'doing',
  process: boardProcess(),
};

const PUBLISHED: readonly FakeProcessSeed[] = [
  published({ id: 'process-1', name: 'Atendimento', versions: 2 }),
];

interface RenderFieldParams {
  readonly bindings?: readonly BoardStartBinding[];
  /** Os processos publicados na API do painel; sem eles, o "Atendimento" em duas versões. */
  readonly catalog?: readonly FakeProcessSeed[];
}

function renderField(params: RenderFieldParams = {}) {
  const onChange = vi.fn();
  const api = fakeProcessApi(params.catalog ?? PUBLISHED);
  render(
    <ProcessProviders processes={api}>
      <PlanOfDocumentProvider value={planOfDocument}>
        <StartBindingsField
          lanes={lanes}
          doneLaneId="done"
          cardTypes={cardTypes}
          bindings={params.bindings ?? []}
          onChange={onChange}
        />
      </PlanOfDocumentProvider>
    </ProcessProviders>,
  );
  return { onChange, api };
}

async function openForm() {
  fireEvent.click(
    screen.getByRole('button', { name: 'Adicionar início automático' }),
  );
  return screen.findByLabelText('Processo a iniciar');
}

describe('StartBindingsField', () => {
  it('adiciona um início automático com o tipo, a coluna e a última versão do processo', async () => {
    const { onChange, api } = renderField();
    await openForm();

    const lane = screen.getByLabelText('Coluna de entrada');
    expect(
      within(lane).queryByRole('option', { name: 'Concluído' }),
    ).toBeNull();
    fireEvent.change(screen.getByLabelText('Tipo de card'), {
      target: { value: 'order' },
    });
    fireEvent.change(lane, { target: { value: 'doing' } });
    fireEvent.click(screen.getByRole('button', { name: 'Adicionar' }));

    await waitFor(() =>
      expect(onChange).toHaveBeenCalledWith([
        {
          id: 'start-1',
          laneId: 'doing',
          typeKey: 'order',
          process: expect.objectContaining({
            definitionId: 'process-1',
            name: 'Atendimento',
            version: 2,
            plan: expect.objectContaining({ steps: expect.any(Array) }),
          }),
        },
      ]),
    );
    expect(api.calls).toContain('readVersion:process-1@2');
  });

  it('adiciona o início automático na última versão ativa: a desativada não vale', async () => {
    const { onChange, api } = renderField();
    await api.deactivateVersion({
      workspaceId: 'w-1',
      processId: 'process-1',
      version: 2,
    });
    const process = await openForm();

    expect(within(process).getByRole('option').textContent).toBe(
      'Atendimento (versão 1)',
    );
    fireEvent.click(screen.getByRole('button', { name: 'Adicionar' }));

    await waitFor(() =>
      expect(onChange).toHaveBeenCalledWith([
        expect.objectContaining({
          process: expect.objectContaining({
            definitionId: 'process-1',
            version: 1,
          }),
        }),
      ]),
    );
    expect(api.calls).toContain('readVersion:process-1@1');
    expect(api.calls).not.toContain('readVersion:process-1@2');
  });

  it('diz que não há processo para usar quando todas as versões estão desativadas', async () => {
    const { api } = renderField();
    for (const version of [1, 2]) {
      await api.deactivateVersion({
        workspaceId: 'w-1',
        processId: 'process-1',
        version,
      });
    }
    fireEvent.click(
      screen.getByRole('button', { name: 'Adicionar início automático' }),
    );

    expect(await screen.findByText(/Nenhum processo publicado/)).toBeTruthy();
  });

  it('mostra o motivo quando a leitura das versões falha e lê de novo quando a pessoa pede', async () => {
    const { api } = renderField();
    api.failNext('listVersions', failed({ kind: 'network' }));
    fireEvent.click(
      screen.getByRole('button', { name: 'Adicionar início automático' }),
    );

    expect((await screen.findByRole('alert')).textContent).toContain(
      'Não foi possível ler as versões dos processos. Não foi possível falar com o servidor.',
    );
    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }));

    expect(await screen.findByLabelText('Processo a iniciar')).toBeTruthy();
  });

  it('não adiciona e diz o motivo quando a versão não pode ser lida', async () => {
    const { onChange, api } = renderField();
    await openForm();
    api.failNext('readVersion', failed({ kind: 'timeout' }));

    fireEvent.click(screen.getByRole('button', { name: 'Adicionar' }));

    expect(await screen.findByText(/O servidor demorou demais/)).toBeTruthy();
    expect(onChange).not.toHaveBeenCalled();
  });

  it('recusa o segundo início automático para o mesmo tipo na mesma coluna', async () => {
    const { onChange } = renderField({ bindings: [any] });
    await openForm();

    fireEvent.change(screen.getByLabelText('Coluna de entrada'), {
      target: { value: 'doing' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Adicionar' }));

    expect(
      screen.getByText(
        'Já existe um início automático para esse tipo nessa coluna.',
      ),
    ).toBeTruthy();
    expect(onChange).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole('button', { name: 'Cancelar' }));
    expect(screen.queryByLabelText('Processo a iniciar')).toBeNull();
  });

  it('lista os inícios automáticos em uma frase e tira o escolhido', () => {
    const { onChange } = renderField({ bindings: [any] });
    const text =
      'Qualquer card que entra em Em andamento inicia Processo (versão 1)';

    expect(screen.getByText(text)).toBeTruthy();
    fireEvent.click(
      screen.getByRole('button', {
        name: `Tirar o início automático: ${text}`,
      }),
    );

    expect(onChange).toHaveBeenCalledWith([]);
  });

  it('diz quando não há processo publicado para usar', async () => {
    renderField({ catalog: [] });
    fireEvent.click(
      screen.getByRole('button', { name: 'Adicionar início automático' }),
    );

    expect(await screen.findByText(/Nenhum processo publicado/)).toBeTruthy();
    expect(screen.getByText('Nenhum início automático.')).toBeTruthy();
  });
});
