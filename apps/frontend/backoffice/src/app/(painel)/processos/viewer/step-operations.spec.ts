import type { OperationInUse } from '@/shared/api/process-contract';

import { GUIDED_DECLARATIONS } from '../model/contracts-test-kit';
import { SERVICE_DECLARATIONS } from '../model/declarations-test-kit';
import { type SelectedStep, stepOperations } from './step-operations';

const RESERVE: OperationInUse = {
  path: [],
  nodeId: 'reservar',
  definitionId: null,
  interfaceRef: 'i-estoque',
  operationRef: 'o-reservar',
  chosen: true,
};

const STEP: SelectedStep = { nodeId: 'reservar', data: { label: 'Reservar' } };

interface OperationsOfParams {
  readonly operations: readonly OperationInUse[];
  readonly path?: readonly string[];
  readonly step?: SelectedStep;
}

const operationsOf = ({
  operations,
  path = [],
  step = STEP,
}: OperationsOfParams) =>
  stepOperations({
    operations,
    declarations: SERVICE_DECLARATIONS,
    path,
    step,
  });

describe('stepOperations', () => {
  it('diz a operação do bloco, com a interface dela, e se foi escolhida', () => {
    expect(operationsOf({ operations: [RESERVE] })).toEqual([
      {
        key: ':o-reservar',
        label: '"Reservar itens", de "Estoque"',
        message: undefined,
        chosen: true,
      },
    ]);
  });

  it('não diz nada sem bloco selecionado', () => {
    expect(
      stepOperations({
        operations: [RESERVE],
        declarations: SERVICE_DECLARATIONS,
        path: [],
        step: undefined,
      }),
    ).toEqual([]);
  });

  it('só traz as do nível aberto: ids iguais se repetem entre os subprocessos', () => {
    const inner = { ...RESERVE, path: ['fora', 'dentro'], chosen: false };
    const operations = [RESERVE, inner];

    expect(operationsOf({ operations }).map(({ chosen }) => chosen)).toEqual([
      true,
    ]);
    expect(
      operationsOf({ operations, path: ['fora', 'dentro'] }).map(
        ({ chosen }) => chosen,
      ),
    ).toEqual([false]);
    expect(operationsOf({ operations, path: ['fora'] })).toEqual([]);
  });

  it.each([
    [
      'da atividade',
      'http.request.v2',
      '"http.request.v2", de "Atividades do catálogo"',
    ],
    [
      'da mensagem',
      'platform.message.m-aviso.v1',
      '"aviso", de "Mensagens da plataforma"',
    ],
    ['que o desenho não tem', 'o-sumiu', 'o-sumiu'],
  ])('nomeia a operação %s', (_case, operationRef, label) => {
    const operations = [{ ...RESERVE, operationRef }];

    expect(operationsOf({ operations })[0]?.label).toBe(label);
  });

  it('diz a mensagem da definição de evento, contida ou reutilizável', () => {
    const step: SelectedStep = {
      nodeId: 'reservar',
      data: {
        label: 'Esperar',
        eventDefinitions: [
          { id: 'd-contida', type: 'message', messageRef: 'm-aviso' },
          { id: 'd-vazia', type: 'message' },
          { id: 'd-sinal', type: 'signal', signalRef: 's-1' },
        ],
      },
    };
    const definitions = ['d-contida', 'd-vazia', 'd-sinal', 'd-sumiu'];
    const operations = definitions.map((definitionId) => ({
      ...RESERVE,
      definitionId,
    }));

    expect(
      operationsOf({ operations, step }).map(({ message }) => message),
    ).toEqual(['aviso', 'd-vazia', 'd-sinal', 'd-sumiu']);
  });

  it('lê a mensagem da definição reutilizável das definições do processo', () => {
    const [found] = stepOperations({
      operations: [{ ...RESERVE, definitionId: 'r-1' }],
      declarations: {
        ...SERVICE_DECLARATIONS,
        eventDefinitions: [
          { id: 'r-1', type: 'message', messageRef: 'm-aviso' },
        ],
      },
      path: [],
      step: STEP,
    });

    expect(found?.message).toBe('aviso');
  });
});

describe('stepOperations com contrato importado', () => {
  it('leva a linha do transporte da operação', () => {
    const [found] = stepOperations({
      operations: [{ ...RESERVE, operationRef: 'Operation_reservar' }],
      declarations: GUIDED_DECLARATIONS,
      path: [],
      step: STEP,
    });

    expect(found?.transport).toBe('POST /produtos/{codigo}/reservas');
  });

  it('não põe linha na operação escrita à mão', () => {
    const [found] = operationsOf({ operations: [RESERVE] });

    expect(found?.transport).toBeUndefined();
  });
});
