import type { ActivityProperty } from '@/shared/api/activity-type-contract';

import {
  type ActivityChoices,
  activityId,
  activityResultOf,
  compatibleConnections,
  findActivity,
  keepsConnection,
  offeredActivities,
  propertyFieldType,
  propertyTypeLabel,
} from './activity-choices';
import {
  EMAIL_SEND_V1,
  ERP_CONNECTION,
  HTTP_REQUEST_V1,
  HTTP_REQUEST_V2,
  MAIL_CONNECTION,
  readyChoices,
} from './activity-choices-test-kit';

const CATALOG = [HTTP_REQUEST_V1, HTTP_REQUEST_V2, EMAIL_SEND_V1];

describe('activityId e findActivity', () => {
  it('grava a atividade como nome e versão e a acha de volta no catálogo', () => {
    expect(activityId(HTTP_REQUEST_V2)).toBe('http.request.v2');
    expect(findActivity({ activities: CATALOG, id: 'http.request.v1' })).toBe(
      HTTP_REQUEST_V1,
    );
    expect(
      findActivity({ activities: CATALOG, id: 'http.request.v9' }),
    ).toBeUndefined();
  });
});

describe('offeredActivities', () => {
  it('oferece à tarefa automatizada a versão mais nova de cada atividade, de qualquer categoria', () => {
    const offered = offeredActivities({
      activities: CATALOG,
      kind: 'automated-task',
      current: undefined,
    });

    expect(offered).toEqual([HTTP_REQUEST_V2, EMAIL_SEND_V1]);
  });

  it('mantém a versão mais velha que o bloco já usa', () => {
    const offered = offeredActivities({
      activities: CATALOG,
      kind: 'automated-task',
      current: 'http.request.v1',
    });

    expect(offered).toEqual([HTTP_REQUEST_V1, HTTP_REQUEST_V2, EMAIL_SEND_V1]);
  });

  it('oferece ao envio de mensagem só as atividades de mensagem', () => {
    const offered = offeredActivities({
      activities: CATALOG,
      kind: 'send-message',
      current: 'http.request.v1',
    });

    expect(offered).toEqual([EMAIL_SEND_V1]);
  });
});

describe('compatibleConnections', () => {
  it('filtra as conexões do espaço pelo tipo de conexão da atividade', () => {
    const connections = [ERP_CONNECTION, MAIL_CONNECTION];

    expect(
      compatibleConnections({ connections, activity: HTTP_REQUEST_V1 }),
    ).toEqual([ERP_CONNECTION]);
    expect(
      compatibleConnections({ connections, activity: EMAIL_SEND_V1 }),
    ).toEqual([MAIL_CONNECTION]);
  });
});

describe('propertyFieldType e propertyTypeLabel', () => {
  const text: ActivityProperty = {
    name: 'path',
    title: 'Caminho',
    type: 'string',
    date: false,
    options: [],
    required: true,
  };

  it.each([
    ['texto', text, 'text', 'texto'],
    ['data', { ...text, date: true }, 'date', 'data'],
    [
      'lista fechada',
      { ...text, options: ['GET', 'POST'] },
      'choice',
      'opção da lista',
    ],
    ['número', { ...text, type: 'number' }, 'number', 'número'],
    ['booleano', { ...text, type: 'boolean' }, 'checkbox', 'sim ou não'],
  ] as const)(
    'descreve a propriedade de %s com o tipo de campo do painel',
    (_, property, type, label) => {
      expect(propertyFieldType(property)).toBe(type);
      expect(propertyTypeLabel(property)).toBe(label);
    },
  );
});

describe('activityResultOf', () => {
  it('dá os campos do resultado da atividade, com o tipo de campo de cada um', () => {
    const result = activityResultOf(readyChoices());

    expect(result({ activityType: 'http.request.v1' })).toEqual([
      { key: 'status', label: 'Situação HTTP', type: 'number' },
      { key: 'body', label: 'Corpo da resposta', type: 'text' },
    ]);
    expect(result({ activityType: 'http.request.v9' })).toEqual([]);
  });

  it('não dá nenhum campo enquanto o catálogo não chegou', () => {
    const result = activityResultOf({
      ...readyChoices(),
      activities: { kind: 'loading' },
    });

    expect(result({ activityType: 'http.request.v1' })).toEqual([]);
  });
});

describe('keepsConnection', () => {
  it('mantém a conexão do espaço que tem o tipo da atividade nova', () => {
    const choices = readyChoices();

    expect(
      keepsConnection({
        choices,
        connectionId: 'c-erp',
        previous: HTTP_REQUEST_V1,
        next: HTTP_REQUEST_V2,
      }),
    ).toBe(true);
    expect(
      keepsConnection({
        choices,
        connectionId: 'c-erp',
        previous: HTTP_REQUEST_V1,
        next: EMAIL_SEND_V1,
      }),
    ).toBe(false);
    expect(
      keepsConnection({
        choices,
        connectionId: undefined,
        previous: HTTP_REQUEST_V1,
        next: HTTP_REQUEST_V2,
      }),
    ).toBe(false);
  });

  it('sem a lista do espaço, decide pelo tipo de conexão da atividade anterior', () => {
    const choices: ActivityChoices = {
      ...readyChoices(),
      connections: { kind: 'loading' },
    };

    expect(
      keepsConnection({
        choices,
        connectionId: 'c-erp',
        previous: HTTP_REQUEST_V1,
        next: HTTP_REQUEST_V2,
      }),
    ).toBe(true);
    expect(
      keepsConnection({
        choices,
        connectionId: 'c-erp',
        previous: undefined,
        next: HTTP_REQUEST_V2,
      }),
    ).toBe(false);
  });
});
