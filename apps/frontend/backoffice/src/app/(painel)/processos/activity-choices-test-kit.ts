import type { ActivityType } from '@/shared/api/activity-type-contract';
import type {
  ConnectionData,
  ConnectionType,
} from '@/shared/api/connection-contract';

import type { ActivityChoices } from './activity-choices';

/** A requisição HTTP do catálogo, versão 1, como o leitor a entrega. */
export const HTTP_REQUEST_V1: ActivityType = {
  name: 'http.request',
  version: 1,
  title: 'Requisição HTTP',
  description: 'Chama um endereço da conexão HTTP do espaço.',
  category: 'request',
  connectionType: 'http',
  input: [
    {
      name: 'method',
      title: 'Método',
      type: 'string',
      date: false,
      options: ['GET', 'POST', 'PUT', 'PATCH', 'DELETE'],
      required: true,
    },
    {
      name: 'path',
      title: 'Caminho',
      type: 'string',
      date: false,
      options: [],
      required: true,
    },
    {
      name: 'body',
      title: 'Corpo',
      type: 'string',
      date: false,
      options: [],
      required: false,
    },
  ],
  output: [
    {
      name: 'status',
      title: 'Situação HTTP',
      type: 'number',
      date: false,
      options: [],
      required: true,
    },
    {
      name: 'body',
      title: 'Corpo da resposta',
      type: 'string',
      date: false,
      options: [],
      required: false,
    },
  ],
};

/** Uma versão nova da requisição HTTP, sem o corpo na entrada. */
export const HTTP_REQUEST_V2: ActivityType = {
  ...HTTP_REQUEST_V1,
  version: 2,
  input: HTTP_REQUEST_V1.input.filter((property) => property.name !== 'body'),
};

/** O envio de e-mail do catálogo, versão 1. */
export const EMAIL_SEND_V1: ActivityType = {
  name: 'email.send',
  version: 1,
  title: 'Enviar e-mail',
  description: 'Envia um e-mail pela conexão de e-mail do espaço.',
  category: 'message',
  connectionType: 'email',
  input: [
    {
      name: 'to',
      title: 'Para',
      type: 'string',
      date: false,
      options: [],
      required: true,
    },
    {
      name: 'subject',
      title: 'Assunto',
      type: 'string',
      date: false,
      options: [],
      required: true,
    },
  ],
  output: [
    {
      name: 'messageId',
      title: 'Id da mensagem',
      type: 'string',
      date: false,
      options: [],
      required: true,
    },
  ],
};

interface ConnectionSeed {
  readonly connectionId: string;
  readonly name: string;
  readonly type: ConnectionType;
}

/** Uma conexão do espaço do teste, com o resto dos campos fixos. */
export function testConnection(seed: ConnectionSeed): ConnectionData {
  return {
    ...seed,
    workspaceId: 'w-1',
    destination:
      seed.type === 'http' ? 'https://api.exemplo.com' : 'avisos@exemplo.com',
    capacity: 5,
    ratePerMinute: 60,
    allowedRecipientDomains: [],
    idempotencyHeader: null,
    authHeader: null,
    secretConfigured: false,
    createdAt: '2026-12-13T12:00:00.000Z',
    updatedAt: '2026-12-13T12:00:00.000Z',
    revision: 1,
  };
}

export const ERP_CONNECTION = testConnection({
  connectionId: 'c-erp',
  name: 'ERP',
  type: 'http',
});

export const MAIL_CONNECTION = testConnection({
  connectionId: 'c-mail',
  name: 'Avisos',
  type: 'email',
});

export interface ReadyChoicesParams {
  readonly activities?: readonly ActivityType[];
  readonly connections?: readonly ConnectionData[];
}

/** As escolhas já lidas: por padrão, as três atividades e as duas conexões acima. */
export function readyChoices(params: ReadyChoicesParams = {}): ActivityChoices {
  const {
    activities = [HTTP_REQUEST_V1, HTTP_REQUEST_V2, EMAIL_SEND_V1],
    connections = [ERP_CONNECTION, MAIL_CONNECTION],
  } = params;
  return {
    activities: { kind: 'ready', value: activities },
    connections: { kind: 'ready', value: connections },
  };
}
