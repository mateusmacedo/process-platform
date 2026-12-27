/** A atividade guiada tira os campos da operação escolhida e o bloco muda junto com a escolha. */
import {
  activityResultData,
  activityResultOf,
  propertyTypeLabel,
} from '../activity-choices';
import {
  COMMON_ACTIVITY,
  GUIDED_DECLARATIONS,
  HTTP_GUIDED,
  SOAP_GUIDED,
} from './contracts-test-kit';
import {
  blockActivities,
  boundOperation,
  guidedChange,
  shapedActivity,
} from './operation-activity';

const activities = [COMMON_ACTIVITY, HTTP_GUIDED, SOAP_GUIDED];
const declarations = GUIDED_DECLARATIONS;

function shapedHttp() {
  return shapedActivity({
    activity: HTTP_GUIDED,
    declarations,
    operationRef: 'Operation_reservar',
  });
}

describe('boundOperation', () => {
  it('traz o vínculo e a conexão do ponto de acesso', () => {
    const bound = boundOperation({
      declarations,
      operationRef: 'Operation_reservar',
    });

    expect(bound?.binding.id).toBe('Binding_reservar');
    expect(bound?.connectionId).toBe('con-7f3a');
  });

  it.each([undefined, 'Operation_manual', 'nao-existe'])(
    'não acha vínculo para %s',
    (operationRef) => {
      expect(boundOperation({ declarations, operationRef })).toBeUndefined();
    },
  );

  it('não acha o vínculo que sumiu dos contratos', () => {
    expect(
      boundOperation({
        declarations: { ...declarations, serviceContracts: [] },
        operationRef: 'Operation_reservar',
      }),
    ).toBeUndefined();
  });
});

describe('shapedActivity', () => {
  it('mostra um campo por dado do topo da entrada, com tipo e exigência', () => {
    const input = shapedHttp()?.input ?? [];

    expect(
      input.map((property) => [
        property.name,
        property.title,
        propertyTypeLabel(property),
        property.required,
      ]),
    ).toEqual([
      ['codigo', 'Código', 'texto', true],
      ['quantidade', 'quantidade', 'número', false],
      ['urgente', 'urgente', 'sim ou não', false],
      ['entrega', 'entrega', 'data', false],
      ['canal', 'canal', 'opção da lista', false],
      ['cliente', 'cliente', 'objeto', false],
      ['itens', 'itens', 'lista', true],
    ]);
  });

  it('oferece os campos de dentro da resposta e só a lista simples ao "para cada"', () => {
    const shaped = shapedHttp();
    const data = shaped ? activityResultData(shaped) : [];

    expect(data).toEqual([
      { key: 'reserva', label: 'Reserva', type: 'text' },
      { key: 'cliente.nome', label: 'Cliente: Nome', type: 'text' },
      { key: 'marcas', label: 'marcas', type: 'list' },
      {
        key: 'aceites',
        label: 'aceites',
        type: 'list',
        payloadList: { repeatable: false },
      },
      {
        key: 'linhas',
        label: 'linhas',
        type: 'list',
        payloadList: { repeatable: true },
      },
      {
        key: 'grupos',
        label: 'grupos',
        type: 'list',
        payloadList: { repeatable: false },
      },
    ]);
  });

  it('deixa a saída vazia na operação sem resposta', () => {
    const shaped = shapedActivity({
      activity: SOAP_GUIDED,
      declarations,
      operationRef: 'Operation_saldo',
    });

    expect(shaped?.output).toEqual([]);
    expect(shaped?.input).not.toEqual([]);
  });

  it('não molda a guiada de outro transporte nem sem operação', () => {
    expect(
      shapedActivity({
        activity: SOAP_GUIDED,
        declarations,
        operationRef: 'Operation_reservar',
      }),
    ).toBeUndefined();
    expect(
      shapedActivity({
        activity: HTTP_GUIDED,
        declarations,
        operationRef: undefined,
      }),
    ).toBeUndefined();
  });
});

describe('blockActivities', () => {
  it('não mostra a guiada sem operação escolhida', () => {
    const offered = blockActivities({
      activities,
      current: undefined,
      declarations,
      operationRef: undefined,
    });

    expect(offered).toEqual([COMMON_ACTIVITY]);
  });

  it('mostra só a do transporte da operação', () => {
    const offered = blockActivities({
      activities,
      current: undefined,
      declarations,
      operationRef: 'Operation_saldo',
    });

    expect(offered.map(({ name }) => name)).toEqual([
      'http.request',
      'soap.call',
    ]);
  });

  it('marca a guiada que o bloco usa e perdeu a operação', () => {
    const offered = blockActivities({
      activities,
      current: 'http.operation.v1',
      declarations,
      operationRef: undefined,
    });

    expect(offered).toContainEqual({ ...HTTP_GUIDED, unbound: true });
  });
});

describe('guidedChange', () => {
  const mappings = [
    { id: '1', key: 'codigo', expression: 'a' },
    { id: '2', key: 'antigo', expression: 'b' },
  ];

  it('preenche a atividade, a conexão e tira os campos que a operação não tem', () => {
    const patch = guidedChange({
      data: { label: '', inputMappings: mappings },
      operationRef: 'Operation_reservar',
      declarations,
      activities,
    });

    expect(patch).toEqual({
      activityType: 'http.operation.v1',
      connectionId: 'con-7f3a',
      inputMappings: [mappings[0]],
    });
  });

  it('usa a versão mais nova e mantém a conexão do bloco sem a do ponto de acesso', () => {
    const patch = guidedChange({
      data: { label: '', connectionId: 'minha' },
      operationRef: 'Operation_saldo',
      declarations,
      activities: [...activities, { ...SOAP_GUIDED, version: 2 }],
    });

    expect(patch).toEqual({
      activityType: 'soap.call.v2',
      connectionId: 'minha',
      inputMappings: undefined,
    });
  });

  it('tira a atividade guiada quando a operação nova não tem contrato', () => {
    const patch = guidedChange({
      data: { label: '', activityType: 'http.operation.v1' },
      operationRef: 'Operation_manual',
      declarations,
      activities,
    });

    expect(patch).toEqual({
      activityType: undefined,
      inputMappings: undefined,
    });
  });

  it('não toca na atividade comum', () => {
    const patch = guidedChange({
      data: { label: '', activityType: 'http.request.v1' },
      operationRef: undefined,
      declarations,
      activities,
    });

    expect(patch).toEqual({});
  });
});

describe('activityResultOf na atividade guiada', () => {
  const choices = {
    activities: { kind: 'ready' as const, value: activities },
    connections: { kind: 'loading' as const },
  };
  const call = {
    activityType: 'http.operation.v1',
    operationRef: 'Operation_reservar',
  };

  it('lê o resultado da operação do bloco', () => {
    const result = activityResultOf(choices, declarations)(call);

    expect(result.map(({ key }) => key)).toContain('cliente.nome');
  });

  it('não oferece nada sem as definições ou sem a operação', () => {
    expect(activityResultOf(choices)(call)).toEqual([]);
  });
});
