import type { ApiError } from '@/shared/api/api-result';
import type { TaskApi } from '@/shared/api/task-api';
import { uploadErrorMessage } from '@/shared/api/task-errors';

import type { FileSender } from './file-sender';
import { readAsBase64 } from './read-file';

export interface TaskFileSenderParams {
  readonly tasks: TaskApi;
  readonly workspaceId: string;
  readonly taskId: string;
}

const REFUSED_FILE = 'O arquivo não foi aceito.';

// WHY: o texto genérico do `invalid_input` fala da decisão; no envio vale o motivo que o servidor deu.
function uploadRefusal(error: ApiError): string {
  if (error.problem?.type !== 'invalid_input') {
    return uploadErrorMessage(error);
  }
  const reason = error.problem.title;
  return reason && reason !== error.problem.type ? reason : REFUSED_FILE;
}

/** A falha passageira: a mesma escolha, com a mesma chave, pode dar certo. */
function isPassing(error: ApiError): boolean {
  return (
    error.kind === 'network' ||
    error.kind === 'timeout' ||
    error.kind === 'server' ||
    error.problem?.type === 'conflict'
  );
}

/** O envio de um arquivo da tarefa ao `task`, pelo BFF. */
export function taskFileSender(params: TaskFileSenderParams): FileSender {
  const { tasks, workspaceId, taskId } = params;
  return async ({ fieldId, groupId, file, key }) => {
    let content: string;
    try {
      content = await readAsBase64(file);
    } catch {
      return {
        ok: false,
        message: `Não foi possível ler o arquivo ${file.name}.`,
        retry: true,
      };
    }
    const result = await tasks.uploadFile({
      workspaceId,
      taskId,
      idempotencyKey: key,
      fieldId,
      groupId,
      name: file.name,
      content,
    });
    if (!result.ok) {
      return {
        ok: false,
        message: uploadRefusal(result.error),
        retry: isPassing(result.error),
      };
    }
    const { fileId, name, mediaType, size } = result.value;
    return {
      ok: true,
      reference: { fileId, taskId, name, mediaType, size },
    };
  };
}
