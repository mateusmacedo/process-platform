import {
  isFilledText,
  isPositiveInteger,
  isRecord,
} from '@/shared/process/stored-values';

/** O arquivo que o `task` recebeu para um campo da tarefa. */
export interface UploadedFile {
  readonly fileId: string;
  readonly fieldId: string;
  readonly name: string;
  readonly mediaType: string;
  readonly size: number;
}

/** Lê o arquivo enviado; `null` quando sai do formato. */
export function toUploadedFile(value: unknown): UploadedFile | null {
  if (
    !isRecord(value) ||
    !isFilledText(value.fileId) ||
    !isFilledText(value.fieldId) ||
    !isFilledText(value.name) ||
    !isFilledText(value.mediaType) ||
    !isPositiveInteger(value.size)
  ) {
    return null;
  }
  const { fileId, fieldId, name, mediaType, size } = value;
  return { fileId, fieldId, name, mediaType, size };
}
