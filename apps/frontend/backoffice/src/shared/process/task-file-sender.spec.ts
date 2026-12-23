import { failed } from '@/shared/api/api-result';
import { fakeTaskApi } from '@/shared/api/task-api-fake';
import { TASK_ERROR_MESSAGES } from '@/shared/api/task-errors';

import { taskFileSender } from './task-file-sender';

const attempt = {
  fieldId: 'a1',
  file: new File(['abc'], 'a.pdf'),
  key: 'k-1',
};

function senderOf(api: ReturnType<typeof fakeTaskApi>) {
  return taskFileSender({ tasks: api, workspaceId: 'w-1', taskId: 'r.t' });
}

describe('envio de arquivo da tarefa', () => {
  it('manda o conteúdo em base64 com a chave e monta a referência', async () => {
    const api = fakeTaskApi();

    const sent = await senderOf(api)(attempt);

    expect(api.uploads).toEqual([
      {
        workspaceId: 'w-1',
        taskId: 'r.t',
        idempotencyKey: 'k-1',
        fieldId: 'a1',
        name: 'a.pdf',
        content: 'YWJj',
      },
    ]);
    expect(sent).toEqual({
      ok: true,
      reference: {
        fileId: 'file-1',
        taskId: 'r.t',
        name: 'a.pdf',
        mediaType: 'application/pdf',
        size: 3,
      },
    });
  });

  it.each([
    [413, 'file_too_large', 'x', TASK_ERROR_MESSAGES.file_too_large, false],
    [400, 'invalid_input', 'Arquivo vazio.', 'Arquivo vazio.', false],
    [400, 'invalid_input', 'invalid_input', 'O arquivo não foi aceito.', false],
    [503, 'unavailable', 'x', undefined, true],
    [409, 'conflict', 'x', 'Não foi possível guardar o arquivo agora.', true],
    [
      409,
      'idempotency_key_reused',
      'x',
      'Este envio já foi usado com outro arquivo. Escolha o arquivo de novo.',
      false,
    ],
  ])('traduz a recusa %i %s', async (status, type, title, message, retry) => {
    const api = fakeTaskApi();
    const failure = failed({
      kind: status === 503 ? 'server' : 'invalid',
      status,
      problem: { type, title, status } as never,
    });
    api.failNext('uploadFile', failure);

    const sent = await senderOf(api)(attempt);

    expect(sent).toEqual({
      ok: false,
      message: message ?? failure.error.message,
      retry,
    });
  });

  it('avisa que não leu o arquivo e deixa tentar de novo', async () => {
    const read = vi
      .spyOn(FileReader.prototype, 'readAsDataURL')
      .mockImplementation(function fail(this: FileReader) {
        this.onerror?.(new ProgressEvent('error') as ProgressEvent<FileReader>);
      });

    const sent = await senderOf(fakeTaskApi())(attempt);

    expect(sent).toEqual({
      ok: false,
      message: 'Não foi possível ler o arquivo a.pdf.',
      retry: true,
    });
    read.mockRestore();
  });
});
