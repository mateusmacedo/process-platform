import type { FileReference } from './file-reference';
import { FILE_TYPES, mediaTypeOf } from './file-types';

/** Uma escolha de arquivo: a chave é a da intenção, repetida em cada nova tentativa da mesma escolha. */
export interface FileAttempt {
  readonly fieldId: string;
  /** O grupo, quando o campo é o subcampo de uma linha. */
  readonly groupId?: string;
  readonly file: File;
  readonly key: string;
}

export type SentFile =
  | { readonly ok: true; readonly reference: FileReference }
  | {
      readonly ok: false;
      readonly message: string;
      /** A mesma escolha pode ser tentada de novo. */
      readonly retry: boolean;
    };

/** Porta do envio: a tarefa envia ao `task`; a simulação e a prévia não enviam nada. */
export type FileSender = (attempt: FileAttempt) => Promise<SentFile>;

const SAMPLE_FILE_ID = '00000000-0000-4000-8000-000000000001';
const SAMPLE_TASK_ID = 'simulacao.1';

/** A referência fictícia da simulação e da prévia: o nome e o tamanho são os do arquivo, e nada é enviado. */
export const sampleFile: FileSender = async ({ file }) => ({
  ok: true,
  reference: {
    fileId: SAMPLE_FILE_ID,
    taskId: SAMPLE_TASK_ID,
    name: file.name,
    mediaType:
      mediaTypeOf({ name: file.name, types: FILE_TYPES }) ??
      'application/octet-stream',
    size: file.size,
  },
});
