import { apiResponse, clientAnswering } from '@/shared/api/api-test-kit';
import { fakeTimelineEntry } from '@/shared/api/run-api-fake';
import type {
  RunProcessData,
  RunStepData,
} from '@/shared/api/run-data-contract';
import { createTaskApi } from '@/shared/api/task-api';
import { fakeTaskApi } from '@/shared/api/task-api-fake';

import { processDataViews } from './process-data';
import { taskFileSender } from './task-file-sender';
import { timelineText } from './timeline-text';
import type { VersionStep } from './version-steps';

const STEPS: ReadonlyMap<string, VersionStep> = new Map([
  [
    'order',
    {
      label: 'Pedido',
      kind: 'human-task',
      fields: [
        {
          id: 'f-socios',
          label: 'Sócios',
          type: 'group',
          required: false,
          fields: [{ id: 's1', label: 'CNPJ', type: 'text', required: false }],
        },
      ],
    },
  ],
]) as ReadonlyMap<string, VersionStep>;

const FILE = {
  fileId: 'f-1',
  taskId: 'r.t',
  name: 'nota.pdf',
  mediaType: 'application/pdf',
  size: 10,
};

function stepData(patch: Partial<RunStepData>): RunProcessData {
  return new Map<string, RunStepData>([
    ['order', { values: {}, exit: null, note: null, inputs: {}, ...patch }],
  ]);
}

describe('registro do grupo', () => {
  it('nomeia as células guardadas sem a conferência', () => {
    const data = stepData({
      values: { socios: [{ s1: '11' }, { s1: '22' }] },
      uncheckedFields: ['f-socios/2/s1'],
    });

    const [order] = processDataViews({ data, steps: STEPS });

    expect(order?.entries[0]?.mark).toBe('Não conferido na API: linha 2, CNPJ');
  });

  it('leva para baixar o arquivo de uma célula', () => {
    const data = stepData({ values: { anexos: [{ s1: FILE }] } });

    const [order] = processDataViews({ data, steps: new Map() });

    expect(order?.entries[0]?.files).toEqual([FILE]);
  });

  it('conta no histórico os campos da exceção e a justificativa', () => {
    const text = timelineText(
      fakeTimelineEntry({
        type: 'run.incident-resolution-requested.v1',
        body: {
          kind: 'confirm',
          override: {
            fields: ['f-1', 'g/2/s1'],
            justification: 'API fora do contrato',
          },
        },
      }),
    );

    expect(text).toContain(
      'Concluída sem a conferência por API em f-1, s1 (linha 2 de g). Justificativa: API fora do contrato',
    );
  });
});

describe('arquivo de célula', () => {
  it('manda o grupo junto do subcampo', async () => {
    const tasks = fakeTaskApi();
    const send = taskFileSender({ tasks, workspaceId: 'w-1', taskId: 'r.t' });

    await send({
      fieldId: 's4',
      groupId: 'g',
      file: new File(['abc'], 'a.pdf'),
      key: 'k-1',
    });

    expect(tasks.uploads[0]).toMatchObject({ fieldId: 's4', groupId: 'g' });
  });

  it('leva o grupo no corpo do envio e da conferência', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ body: { result: 'refused', message: 'x' } }),
    );
    const api = createTaskApi(client);
    const on = { workspaceId: 'w-1', taskId: 'r.t' };

    await api.checkField({
      ...on,
      fieldId: 's1',
      groupId: 'g',
      value: '1',
      idempotencyKey: 'k-1',
    });
    expect(lastSent().body).toMatchObject({ fieldId: 's1', groupId: 'g' });

    await api.uploadFile({
      ...on,
      fieldId: 's4',
      groupId: 'g',
      name: 'a.pdf',
      content: 'YWJj',
      idempotencyKey: 'k-2',
    });
    expect(lastSent().body).toMatchObject({ fieldId: 's4', groupId: 'g' });
  });
});
