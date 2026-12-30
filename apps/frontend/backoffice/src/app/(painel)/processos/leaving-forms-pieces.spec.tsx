/** Os pedaços do editor, da simulação e da migração que guardam um rascunho próprio, cada um sozinho na guarda. */
import { fireEvent, render, screen } from '@testing-library/react';
import type { ReactNode } from 'react';

import {
  ASKS_ONLY_AFTER,
  askingAroundClick,
  askingAroundFilling,
  browserWouldAsk,
} from '@/core/session/leaving-test-kit';
import { SwitchGuardProvider } from '@/core/session/switch-guards';

import { CommittedField } from './definitions/committed-field';
import { VisibilityRuleControls } from './form-builder/visibility-rule-controls';
import { MigrationNodeMap } from './migracoes/migration-node-map';
import { fakeMigrationApi, fakePlan } from './migracoes/migration-test-kit';
import { EMPTY_DECLARATIONS } from './model/declarations';
import { ProcessDescriptionDialog } from './process-text-dialogs';
import { ConditionBuilder } from './properties/condition-builder';
import { NewDeclarationForm } from './properties/new-declaration-form';
import { EventAnswerForm } from './simulation-event-form';
import { ManyChoices } from './simulation-person-answers';
import { SimulationStep } from './simulation-step';
import { openStep } from './simulation-test-kit';
import { MessageDialog } from './viewer/message-dialog';

function alone(piece: ReactNode): void {
  render(<SwitchGuardProvider>{piece}</SwitchGuardProvider>);
}

type Props<T extends (props: never) => unknown> = Parameters<T>[0];

const PREVIOUS = [
  { id: 'f-1', key: 'valor', label: 'Valor', type: 'number', required: false },
] as unknown as Props<typeof VisibilityRuleControls>['previous'];

const OFFERED: Props<typeof ConditionBuilder>['steps'] = [
  {
    nodeId: 'n',
    key: 'cadastro',
    name: 'Cadastro',
    data: [{ key: 'total', label: 'Total', type: 'number', fieldId: 't' }],
  },
];

describe('pedaços dos processos avisam antes de se perder', () => {
  it('campo que grava ao sair, com texto diferente do gravado', () => {
    alone(
      <CommittedField
        label="Identificador"
        onCommit={() => undefined}
        value="compras"
      />,
    );

    expect(
      askingAroundFilling(
        screen.getByLabelText('Identificador'),
        'compras-diretas',
      ),
    ).toEqual(ASKS_ONLY_AFTER);
  });

  it('declaração nova', () => {
    alone(
      <NewDeclarationForm
        codeRequired={false}
        onCancel={vi.fn()}
        onCreate={vi.fn()}
        type="signal"
      />,
    );

    expect(
      askingAroundFilling(screen.getAllByRole('textbox')[0], 'pedido.pago'),
    ).toEqual(ASKS_ONLY_AFTER);
  });

  it('regra de exibição incompleta', () => {
    alone(
      <VisibilityRuleControls
        expression=""
        fields={PREVIOUS}
        name="Parecer"
        onRuleChange={vi.fn()}
        previous={PREVIOUS}
        state={{ kind: 'always' }}
      />,
    );

    expect(
      askingAroundFilling(
        screen.getByLabelText('Campo que decide se Parecer aparece'),
        'f-1',
      ),
    ).toEqual(ASKS_ONLY_AFTER);
  });

  it('condição ainda não escrita', () => {
    const onChange = vi.fn();
    alone(
      <ConditionBuilder
        expression=""
        name="Sim"
        onChange={onChange}
        onPick={vi.fn()}
        optionsOf={() => []}
        steps={OFFERED}
      />,
    );
    const data = screen.getByLabelText<HTMLSelectElement>(
      'Dado da condição do ramo Sim',
    );

    expect(askingAroundFilling(data, data.options[1].value)).toEqual(
      ASKS_ONLY_AFTER,
    );
    expect(onChange).not.toHaveBeenCalled();
  });

  it('evento da simulação diferente do último enviado', () => {
    alone(
      <EventAnswerForm
        busy={false}
        buttonLabel="Enviar sinal"
        color="primary"
        declarations={EMPTY_DECLARATIONS}
        inputLabel="Nome do sinal"
        onSend={vi.fn()}
        options={[]}
        summary="Sinal"
        type="signal"
      />,
    );
    const key = screen.getByLabelText('Nome do sinal');
    expect(askingAroundFilling(key, 'pedido.pago')).toEqual(ASKS_ONLY_AFTER);

    fireEvent.click(screen.getByRole('button', { name: 'Enviar sinal' }));

    expect(browserWouldAsk()).toBe(false);
  });

  it('caminhos marcados e não confirmados na simulação', () => {
    alone(
      <ManyChoices
        blocked={false}
        busy={false}
        note=""
        onAct={vi.fn()}
        open={
          {
            step: 's',
            token: 't',
            choices: [{ id: 'e-1', name: 'Financeiro' }],
          } as unknown as Props<typeof ManyChoices>['open']
        }
        values={{}}
      />,
    );

    expect(askingAroundClick(screen.getByLabelText('Financeiro'))).toEqual(
      ASKS_ONLY_AFTER,
    );
  });

  it('nota do passo da simulação', () => {
    alone(
      <ul>
        <SimulationStep busy={false} onAct={vi.fn()} open={openStep()} />
      </ul>,
    );

    expect(
      askingAroundFilling(screen.getByLabelText(/Observação/), 'Conferido'),
    ).toEqual(ASKS_ONLY_AFTER);
  });

  it('nota da falha de um passo da simulação', () => {
    alone(
      <ul>
        <SimulationStep
          busy={false}
          onAct={vi.fn()}
          open={openStep({ state: 'failed' })}
        />
      </ul>,
    );

    expect(
      askingAroundFilling(screen.getByLabelText('Observação'), 'Sem estoque'),
    ).toEqual(ASKS_ONLY_AFTER);
  });

  it('dados de uma mensagem', () => {
    alone(
      <MessageDialog
        busy={false}
        onCancel={vi.fn()}
        onConfirm={vi.fn()}
        problem=""
        request={
          {
            wait: {
              activationId: 'a-1',
              step: 'n',
              stepName: 'Aguardar pagamento',
              messageName: 'pedido.pago',
              exception: null,
            },
            fields: [
              {
                name: 'valor',
                title: 'Valor',
                type: 'string',
                options: [],
                required: false,
              },
            ],
          } as unknown as Props<typeof MessageDialog>['request']
        }
      />,
    );

    expect(askingAroundFilling(screen.getByRole('textbox'), '10')).toEqual(
      ASKS_ONLY_AFTER,
    );
  });

  it('mapa de nós de uma migração', () => {
    const nodes = [
      { id: 'a', name: 'Cadastrar' },
      { id: 'b', name: 'Revisar' },
    ];
    alone(
      <MigrationNodeMap
        api={fakeMigrationApi()}
        onPlanChange={vi.fn()}
        origin={nodes}
        plan={fakePlan()}
        target={nodes}
        workspaceId="w-1"
      />,
    );
    const select = screen.getAllByRole<HTMLSelectElement>('combobox')[0];
    const other = Array.from(select.options).find(
      (option) => option.value !== select.value,
    );

    expect(askingAroundFilling(select, other?.value ?? '')).toEqual(
      ASKS_ONLY_AFTER,
    );
  });

  it('descrição do processo', () => {
    alone(
      <ProcessDescriptionDialog
        initialDescription="Compras"
        onCancel={vi.fn()}
        onSave={vi.fn()}
      />,
    );

    expect(
      askingAroundFilling(screen.getByRole('textbox'), 'Compras diretas'),
    ).toEqual(ASKS_ONLY_AFTER);
  });
});
