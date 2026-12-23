import { TASK_ERROR_MESSAGES } from '@/shared/api/task-errors';

import type { FileRules } from './file-reference';
import { MAX_FILE_NAME, mediaTypeOf } from './file-types';

export interface ChosenFile {
  readonly file: File;
  readonly rules: FileRules;
}

/** Por que o arquivo não vai ao servidor, no mesmo texto da recusa dele; `undefined` quando pode ir. */
export function fileRefusal({ file, rules }: ChosenFile): string | undefined {
  if (file.name.length > MAX_FILE_NAME) {
    return `O nome do arquivo passa de ${MAX_FILE_NAME} caracteres.`;
  }
  if (mediaTypeOf({ name: file.name, types: rules.types }) === undefined) {
    return TASK_ERROR_MESSAGES.file_type_not_accepted;
  }
  if (file.size === 0) {
    return 'O arquivo está vazio.';
  }
  if (file.size > rules.maxBytes) {
    return TASK_ERROR_MESSAGES.file_too_large;
  }
  return undefined;
}
