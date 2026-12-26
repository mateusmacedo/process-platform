import { render, screen, within } from '@testing-library/react';

import {
  EMPTY_DECLARATIONS,
  type ErrorDeclaration,
} from '../model/declarations';
import { SERVICE_DECLARATIONS } from '../model/declarations-test-kit';
import { block } from '../model/test-graph';
import { toProcessGraph } from '../process-graph';
import { DeclarationOptions } from './declaration-options';
import { panelCommandsMock } from './panel-commands-test-kit';

const OPERATION_ERROR: ErrorDeclaration = {
  id: 'e-estoque',
  name: 'Sem estoque',
  errorCode: 'SEM_ESTOQUE',
};
const OTHER_ERROR: ErrorDeclaration = {
  id: 'e-cartao',
  name: 'Cartão recusado',
  errorCode: 'CARTAO',
};

interface OpenParams {
  readonly operationRef?: string;
  readonly errors?: readonly ErrorDeclaration[];
}

/** As opções de erro da borda de uma tarefa de serviço. */
function open({
  operationRef,
  errors = [OTHER_ERROR, OPERATION_ERROR],
}: OpenParams) {
  const graph = toProcessGraph({
    nodes: [
      block({
        id: 'reservar',
        type: 'automated-task',
        data: { label: 'Reservar', operationRef },
      }),
      {
        ...block({ id: 'borda', type: 'exception', data: { label: 'Falhou' } }),
        parentId: 'reservar',
      },
    ],
    edges: [],
  });
  render(
    <select>
      <DeclarationOptions
        block={{
          node: graph.nodes[1],
          graph,
          role: 'catch',
          types: ['error'],
          declarations: {
            ...EMPTY_DECLARATIONS,
            interfaces: SERVICE_DECLARATIONS.interfaces,
            errors,
          },
          issues: [],
          commands: panelCommandsMock(),
        }}
        type="error"
      />
    </select>,
  );
}

const optionsIn = (name: string) =>
  within(screen.getByRole('group', { name }))
    .getAllByRole('option')
    .map((option) => option.textContent);

describe('DeclarationOptions', () => {
  it('põe os erros da operação da tarefa antes dos outros', () => {
    open({ operationRef: 'o-reservar' });

    expect(optionsIn('Erros da operação')).toEqual([
      'Sem estoque (SEM_ESTOQUE)',
    ]);
    expect(optionsIn('Outros erros')).toEqual(['Cartão recusado (CARTAO)']);
  });

  it('sem outro erro declarado, mostra só o grupo da operação', () => {
    open({ operationRef: 'o-reservar', errors: [OPERATION_ERROR] });

    expect(screen.getAllByRole('group')).toHaveLength(1);
    expect(optionsIn('Erros da operação')).toEqual([
      'Sem estoque (SEM_ESTOQUE)',
    ]);
  });

  it('sem operação declarada na tarefa, mostra os erros sem grupo', () => {
    open({});

    expect(screen.queryByRole('group')).toBeNull();
    expect(
      screen.getAllByRole('option').map((option) => option.textContent),
    ).toEqual(['Cartão recusado (CARTAO)', 'Sem estoque (SEM_ESTOQUE)']);
  });
});
