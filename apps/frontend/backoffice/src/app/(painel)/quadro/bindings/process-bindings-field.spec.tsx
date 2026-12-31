import { fireEvent, render, screen, within } from '@testing-library/react';

import { SessionProvider } from '@/core/session/session-context';
import type { AssistanceApi } from '@/shared/api/assistance-api';
import type { AutomationApi } from '@/shared/api/automation-api';
import {
  bindingInvalid,
  bindingRefusal,
  fakeBindingApi,
} from '@/shared/api/binding-api-fake';
import type { BoardApi } from '@/shared/api/board-api';
import type { CardApi } from '@/shared/api/card-api';
import type { ConnectionApi } from '@/shared/api/connection-api';
import type { ExplanationApi } from '@/shared/api/explanation-api';
import type { InboundIntegrationApi } from '@/shared/api/inbound-integration-api';
import type { MigrationApi } from '@/shared/api/migration-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import { fakeProcessApi } from '@/shared/api/process-api-fake';
import type { RunApi } from '@/shared/api/run-api';
import type { TaskApi } from '@/shared/api/task-api';
import type { WebhookApi } from '@/shared/api/webhook-api';
import {
  TEST_WORKSPACE_ID,
  testSession,
} from '@/shared/process/process-providers-test-kit';

import { ProcessBindingsField } from './process-bindings-field';
import {
  CONTRACTS,
  inUse,
  NAMES,
  renderField,
} from './process-bindings-test-kit';

async function startNewBinding(): Promise<void> {
  fireEvent.click(
    await screen.findByRole('button', { name: 'Vincular processo' }),
  );
  await screen.findByRole('combobox', {
    name: 'Marco Em análise: coluna de destino',
  });
}

function activate(): void {
  fireEvent.click(screen.getByRole('button', { name: 'Ativar vínculo' }));
}

describe('ProcessBindingsField', () => {
  it('mostra o carregamento enquanto lê os vínculos e os processos', async () => {
    renderField();

    expect(screen.getByText('Carregando os vínculos…')).toBeTruthy();
    expect(
      await screen.findByText('Nenhum processo vinculado ao quadro.'),
    ).toBeTruthy();
  });

  it('sem versão publicada, pede para publicar o processo antes de vincular', async () => {
    renderField({ processes: [{ id: 'p-1', name: 'Rascunho' }] });

    expect(
      await screen.findByText(/Publique o processo antes de vincular\./),
    ).toBeTruthy();
    expect(
      screen.queryByRole('button', { name: 'Vincular processo' }),
    ).toBeNull();
    expect(
      screen.getByRole('link', { name: 'Abrir o editor de processos' }),
    ).toBeTruthy();
  });

  it('não oferece a versão desativada, e o processo sem versão ativa conta como não publicado', async () => {
    renderField({
      processes: [
        {
          id: 'p-1',
          name: 'Desativado',
          versions: [{ active: false }],
        },
      ],
    });

    expect(
      await screen.findByText(/Publique o processo antes de vincular\./),
    ).toBeTruthy();
  });

  it('ativa um vínculo novo com a coluna, o tipo, a versão, o marco, a coluna protegida e o movimento manual', async () => {
    const { bindings } = renderField();
    await startNewBinding();

    fireEvent.change(screen.getByLabelText('Tipo de cartão'), {
      target: { value: 'type-1' },
    });
    fireEvent.change(screen.getByLabelText('Coluna de início'), {
      target: { value: 'doing' },
    });
    fireEvent.change(screen.getByLabelText('Versão publicada'), {
      target: { value: '1' },
    });
    fireEvent.change(
      await screen.findByLabelText('Marco Em análise: coluna de destino'),
      { target: { value: 'done' } },
    );
    fireEvent.click(screen.getByLabelText('Proteger Concluído'));
    fireEvent.change(
      screen.getByLabelText(
        'Mudar o cartão de coluna à mão durante o processo',
      ),
      { target: { value: 'blocked' } },
    );
    activate();

    expect(
      await screen.findByText(/Vínculo ativado na versão 1\./),
    ).toBeTruthy();
    expect(bindings.activations).toEqual([
      expect.objectContaining({
        workspaceId: TEST_WORKSPACE_ID,
        boardId: 'b-1',
        bindingKey: 'revisao-de-contrato',
        revision: 0,
        triggerColumnId: 'doing',
        cardTypeMatch: 'catalog',
        cardTypeId: 'type-1',
        processId: 'p-1',
        processVersion: 1,
        milestones: [{ milestone: 'Em análise', columnId: 'done' }],
        guardedColumnIds: ['done'],
        manualColumnChangesDuringRun: 'blocked',
        onAutomatedMoveAtCapacity: 'wait',
      }),
    ]);
    const list = screen.getByRole('list');
    expect(
      within(list).getByText('Revisão de contrato, versão 1'),
    ).toBeTruthy();
    expect(
      within(list).getByText(
        'Começa quando uma pessoa põe um cartão do tipo Contrato em Em andamento.',
      ),
    ).toBeTruthy();
  });

  it('propõe esperar a vaga no vínculo novo e ativa a opção de passar do limite', async () => {
    const { bindings } = renderField();
    await startNewBinding();
    const atCapacity = screen.getByLabelText<HTMLSelectElement>(
      'Quando a coluna do marco estiver cheia',
    );

    expect(atCapacity.value).toBe('wait');
    expect(
      within(atCapacity).getByRole('option', { name: 'Esperar uma vaga' }),
    ).toBeTruthy();
    fireEvent.change(atCapacity, { target: { value: 'exceed' } });
    fireEvent.change(
      screen.getByLabelText('Marco Em análise: coluna de destino'),
      { target: { value: 'done' } },
    );
    activate();

    expect(
      await screen.findByText(/Vínculo ativado na versão 1\./),
    ).toBeTruthy();
    expect(bindings.activations[0]?.onAutomatedMoveAtCapacity).toBe('exceed');
    expect(
      within(screen.getByRole('list')).getByText(
        'Quando a coluna do marco estiver cheia: passar do limite.',
      ),
    ).toBeTruthy();
  });

  it('não oferece a coluna de conclusão como coluna de início', async () => {
    renderField();
    await startNewBinding();

    const trigger = screen.getByLabelText('Coluna de início');
    expect(
      within(trigger).queryByRole('option', { name: 'Concluído' }),
    ).toBeNull();
  });

  it('mostra cada motivo do binding_invalid no campo dele e mantém o que a pessoa escolheu', async () => {
    const { bindings } = renderField();
    await startNewBinding();
    fireEvent.change(
      screen.getByLabelText('Marco Em análise: coluna de destino'),
      { target: { value: 'doing' } },
    );
    bindings.failNext(
      'activateBinding',
      bindingInvalid([
        {
          name: 'processVersion',
          message:
            'A versão 2 do processo foi desativada e não aceita novos inícios.',
        },
        {
          name: 'milestones[0].columnId',
          message: 'A coluna do marco Em análise precisa ser do quadro.',
        },
      ]),
    );

    activate();

    expect(
      await screen.findByText(
        'O vínculo não pode ser ativado: confira os campos marcados.',
      ),
    ).toBeTruthy();
    expect(
      screen.getByText(
        'A versão 2 do processo foi desativada e não aceita novos inícios.',
      ),
    ).toBeTruthy();
    expect(
      screen.getByText('A coluna do marco Em análise precisa ser do quadro.'),
    ).toBeTruthy();
    expect(
      screen.getByLabelText<HTMLSelectElement>(
        'Marco Em análise: coluna de destino',
      ).value,
    ).toBe('doing');
    expect(bindings.bindings()).toEqual([]);
  });

  it('com o serviço de processos fora do ar, avisa que nada foi gravado e tenta de novo com a mesma chave', async () => {
    const { bindings } = renderField();
    await startNewBinding();
    bindings.failNext(
      'activateBinding',
      bindingRefusal({ status: 503, code: 'process_unavailable' }),
    );

    activate();

    expect(
      await screen.findByText(
        'O serviço de processos não respondeu a tempo, e nada foi gravado. Tente de novo em instantes.',
      ),
    ).toBeTruthy();
    activate();
    expect(
      await screen.findByText(/Vínculo ativado na versão 1\./),
    ).toBeTruthy();
    const [first, second] = bindings.activations;
    expect(second?.idempotencyKey).toBe(first?.idempotencyKey);
  });

  it('altera o vínculo em uso enviando a versão lida, e diz quando nada mudou', async () => {
    const { bindings } = renderField({
      bindings: [
        inUse({
          version: 4,
          milestones: [{ milestone: 'Em análise', columnId: 'doing' }],
        }),
      ],
    });

    fireEvent.click(
      await screen.findByRole('button', {
        name: 'Alterar o vínculo: Revisão de contrato, versão 1',
      }),
    );
    await screen.findByLabelText('Marco Em análise: coluna de destino');
    activate();

    expect(
      await screen.findByText(
        'Vínculo ativado na versão 5. Os cartões que já seguem o processo continuam na versão em que começaram.',
      ),
    ).toBeTruthy();
    expect(bindings.activations[0]).toMatchObject({
      bindingKey: 'revisao-de-contrato',
      revision: 4,
      milestones: [{ milestone: 'Em análise', columnId: 'doing' }],
      onAutomatedMoveAtCapacity: 'exceed',
    });
  });

  it('avisa a falha da leitura dos vínculos e lê de novo', async () => {
    const processes = fakeProcessApi([CONTRACTS]);
    const bindings = fakeBindingApi();
    bindings.failNext(
      'listBindings',
      bindingRefusal({ status: 500, code: 'internal' }),
    );
    render(
      <SessionProvider value={testSession()}>
        <PanelApiProvider
          value={{
            board: {} as BoardApi,
            cards: {} as CardApi,
            processes,
            bindings,
            tasks: {} as TaskApi,
            runs: {} as RunApi,
            connections: {} as ConnectionApi,
            automations: {} as AutomationApi,
            webhooks: {} as WebhookApi,
            inboundIntegrations: {} as InboundIntegrationApi,
            migrations: {} as MigrationApi,
            assistance: {} as AssistanceApi,
            explanations: {} as ExplanationApi,
          }}
        >
          <ProcessBindingsField boardId="b-1" names={NAMES} />
        </PanelApiProvider>
      </SessionProvider>,
    );

    expect(
      await screen.findByText(/Não foi possível ler os vínculos do quadro\./),
    ).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }));
    expect(
      await screen.findByText('Nenhum processo vinculado ao quadro.'),
    ).toBeTruthy();
  });
});
