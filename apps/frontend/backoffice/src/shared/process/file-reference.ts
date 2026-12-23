import { type FileType, MAX_FILE_BYTES, mediaTypeOf } from './file-types';
import { isFilledText, isRecord } from './stored-values';

/** O valor de um campo de arquivo, como o `task` o monta; bucket e chave do objeto nunca aparecem (ADR 0053). */
export interface FileReference {
  readonly fileId: string;
  readonly taskId: string;
  readonly name: string;
  readonly mediaType: string;
  readonly size: number;
}

/** O que um campo de arquivo aceita. */
export interface FileRules {
  readonly types: readonly FileType[];
  readonly maxBytes: number;
}

export function isFileReference(value: unknown): value is FileReference {
  return (
    isRecord(value) &&
    isFilledText(value.fileId) &&
    isFilledText(value.taskId) &&
    isFilledText(value.name) &&
    isFilledText(value.mediaType) &&
    typeof value.size === 'number' &&
    Number.isInteger(value.size) &&
    value.size > 0
  );
}

export interface AcceptsParams {
  readonly rules: FileRules;
  readonly file: FileReference;
}

/** A conferência que o `run` faz da referência: tipo pela extensão e tamanho no limite do campo. */
export function acceptsFile({ rules, file }: AcceptsParams): boolean {
  return (
    file.size <= Math.min(rules.maxBytes, MAX_FILE_BYTES) &&
    mediaTypeOf({ name: file.name, types: rules.types }) === file.mediaType
  );
}
