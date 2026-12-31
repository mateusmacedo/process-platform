import { render, screen } from '@testing-library/react';

import { AdjustmentNotice } from './adjustment-notice';
import { DOCUMENT_VERSION } from './model/document';
import { serializeDocument } from './model/draft';
import { block } from './model/test-graph';
import {
  type AdjustmentRequest,
  readAdjustmentRequest,
  writeProcessAddress,
} from './process-address';

afterEach(() => {
  window.history.replaceState(null, '', '/');
});

const DRAFT = serializeDocument({
  version: DOCUMENT_VERSION,
  lanes: [],
  graph: {
    nodes: [
      block({
        id: 'sub',
        type: 'subprocess',
        data: {
          label: 'Cobrança',
          process: {
            nodes: [
              block({ id: 'charge', type: 'task', data: { label: 'Cobrar' } }),
            ],
            edges: [],
          },
        },
      }),
      block({ id: 'plain', type: 'task', data: { label: 'Simples' } }),
    ],
    edges: [],
  },
});

interface Notice {
  readonly stepId: string;
  readonly version?: string;
  readonly draft?: string | null;
}

function noticeText({ stepId, version, draft = DRAFT }: Notice) {
  const request: AdjustmentRequest = { processId: 'p-1', stepId, version };
  render(
    <AdjustmentNotice
      request={request}
      store={{ load: () => draft, save: async () => undefined }}
    />,
  );
  return screen.getByRole('note').textContent;
}

describe('AdjustmentNotice', () => {
  it('acha a etapa de dentro de um subprocesso pelo caminho dela', () => {
    expect(noticeText({ stepId: 'sub/charge', version: '2' })).toContain(
      'Etapa Cobrar, explicada da versão 2.',
    );
  });

  it.each(['sumiu/charge', 'sub/sumiu', 'plain/charge'])(
    'diz que a etapa mudou quando o caminho %s não existe',
    (stepId) => {
      expect(noticeText({ stepId })).toContain(
        'A etapa mudou: ela não está mais neste rascunho.',
      );
    },
  );

  it('sem versão no pedido, não cita versão', () => {
    expect(noticeText({ stepId: 'plain' })).toContain(
      'Etapa Simples, explicada. Descreva o ajuste',
    );
  });

  it('sem rascunho gravado, diz que a etapa mudou', () => {
    expect(noticeText({ stepId: 'plain', draft: null })).toContain(
      'A etapa mudou',
    );
  });
});

const ASKED = '/processos?processo=p-1&etapa=alcada&ajuste=1&versao=3';

describe('writeProcessAddress com um ajuste no endereço', () => {
  it('apaga o pedido de ajuste ao trocar de processo', () => {
    window.history.replaceState(null, '', ASKED);

    writeProcessAddress('p-2');

    expect(window.location.search).toBe('?processo=p-2');
    expect(readAdjustmentRequest()).toBeNull();
  });

  it('mantém o pedido enquanto o processo é o mesmo', () => {
    window.history.replaceState(null, '', ASKED);

    writeProcessAddress('p-1');

    expect(readAdjustmentRequest()).toEqual({
      processId: 'p-1',
      stepId: 'alcada',
      version: '3',
    });
  });

  it.each([
    '/processos?processo=p-1&etapa=alcada',
    '/processos?etapa=alcada&ajuste=1',
    '/processos?processo=p-1&ajuste=1',
  ])('não lê pedido de ajuste de %s', (address) => {
    window.history.replaceState(null, '', address);

    expect(readAdjustmentRequest()).toBeNull();
  });
});
