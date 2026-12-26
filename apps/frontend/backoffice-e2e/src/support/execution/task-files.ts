import { readFileSync } from 'node:fs';
import { extname, join } from 'node:path';

import { workspaceRoot } from '@nx/devkit';

import { notFound, ServiceRefusal } from '../service-refusal';
import type {
  FieldRecord,
  FileReferenceRecord,
  JsonObject,
  TaskFileRecord,
  TaskRecord,
} from './records';
import { requireAccepting, type TaskCaller } from './task-rules';
import type { ExecutionWorld } from './world';

const BAD_REQUEST = 400;
const TOO_LARGE = 413;

/** O catálogo que o painel e os serviços leem (ADR 0053). */
const CATALOG_PATH = join(
  workspaceRoot,
  'packages',
  'contracts',
  'conformance',
  'file-types.json',
);

interface FileTypeEntry {
  readonly type: string;
  readonly extensions: Readonly<Record<string, string>>;
}

const CATALOG = JSON.parse(readFileSync(CATALOG_PATH, 'utf8')) as {
  readonly types: readonly FileTypeEntry[];
};

/** Todos os tipos de arquivo do catálogo. */
export const FILE_TYPES: readonly string[] = CATALOG.types.map(
  ({ type }) => type,
);

/** O pedido de envio, no formato do corpo do `task`. */
export interface SendFileAsked {
  readonly fieldId: string;
  readonly name: string;
  readonly content: Buffer;
}

export function sendFileAskedOf(body: unknown): SendFileAsked {
  const fields = (body ?? {}) as JsonObject;
  return {
    fieldId: String(fields.fieldId),
    name: String(fields.name),
    content: Buffer.from(String(fields.content), 'base64'),
  };
}

function refuseInput(message: string): never {
  throw new ServiceRefusal({
    status: BAD_REQUEST,
    code: 'invalid_input',
    message,
  });
}

interface NamedFile {
  readonly field: FieldRecord;
  readonly name: string;
}

/** O tipo do conteúdo sai da extensão, entre os tipos que o campo aceita. */
function mediaTypeOf({ field, name }: NamedFile): string {
  const extension = extname(name).slice(1).toLowerCase();
  const accepted = CATALOG.types.filter((entry) =>
    field.file?.types.includes(entry.type),
  );
  for (const { extensions } of accepted) {
    const mediaType = extensions[extension];
    if (mediaType !== undefined) {
      return mediaType;
    }
  }
  throw new ServiceRefusal({
    status: BAD_REQUEST,
    code: 'file_type_not_accepted',
    message: `O campo ${field.label} não aceita este tipo de arquivo.`,
  });
}

export interface SendFileParams {
  readonly world: ExecutionWorld;
  readonly taskId: string;
  readonly asked: SendFileAsked;
  readonly by: TaskCaller;
}

/** Guarda o arquivo da tarefa com as recusas do `task`: quem responde por ela, o campo, o tipo e o tamanho. */
export function sendTaskFile({
  world,
  taskId,
  asked,
  by,
}: SendFileParams): TaskFileRecord {
  const task = world.task(taskId);
  requireAccepting(task, by);
  const field = task.fields.find(({ id }) => id === asked.fieldId);
  if (field?.file === undefined) {
    refuseInput('O campo não recebe arquivo.');
  }
  const mediaType = mediaTypeOf({ field, name: asked.name });
  const size = asked.content.length;
  if (size === 0) {
    refuseInput('O arquivo está vazio.');
  }
  if (size > field.file.maxBytes) {
    throw new ServiceRefusal({
      status: TOO_LARGE,
      code: 'file_too_large',
      message: `O arquivo passa do tamanho do campo ${field.label}.`,
    });
  }
  return world.addFile({
    fileId: `file-${world.nextNumber()}`,
    taskId,
    fieldId: field.id,
    name: asked.name,
    mediaType,
    size,
    content: asked.content,
  });
}

function referenceOf(file: TaskFileRecord): FileReferenceRecord {
  const { fileId, taskId, name, mediaType, size } = file;
  return { fileId, taskId, name, mediaType, size };
}

export interface SentValues {
  readonly world: ExecutionWorld;
  readonly task: TaskRecord;
  readonly values: JsonObject;
}

/** Os valores com a referência do arquivo no lugar do `fileId` que a pessoa mandou. */
export function withFileReferences({
  world,
  task,
  values,
}: SentValues): JsonObject {
  const resolved: Record<string, unknown> = { ...values };
  for (const { id, label, type } of task.fields) {
    const sent = values[id];
    if (type === 'file' && sent !== undefined && sent !== null) {
      const file = world.files.find(
        (candidate) =>
          candidate.fileId === sent &&
          candidate.taskId === task.taskId &&
          candidate.fieldId === id,
      );
      if (file === undefined) {
        refuseInput(
          `O arquivo do campo ${label} não está mais disponível. Envie de novo.`,
        );
      }
      resolved[id] = referenceOf(file);
    }
  }
  return resolved;
}

export function isFileReference(value: unknown): value is FileReferenceRecord {
  return typeof value === 'object' && value !== null && 'fileId' in value;
}

export interface DecidedFile {
  readonly world: ExecutionWorld;
  readonly task: TaskRecord;
  readonly fileId: string;
}

/** O arquivo que a decisão da tarefa usa; o que ela não usa responde `404`. */
export function decidedFileOf({
  world,
  task,
  fileId,
}: DecidedFile): TaskFileRecord {
  const used = Object.values(task.decision?.values ?? {}).some(
    (value) => isFileReference(value) && value.fileId === fileId,
  );
  const file = world.files.find((candidate) => candidate.fileId === fileId);
  if (!used || file === undefined) {
    throw notFound('Arquivo não encontrado.');
  }
  return file;
}
