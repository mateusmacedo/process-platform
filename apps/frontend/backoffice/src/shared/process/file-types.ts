/** Tipos de arquivo que um campo aceita (ADR 0053). */
export const FILE_TYPES = [
  'pdf',
  'image',
  'document',
  'spreadsheet',
  'text',
] as const;

export type FileType = (typeof FILE_TYPES)[number];

/** O maior arquivo que um campo aceita, 500 KB (ADR 0053). */
export const MAX_FILE_BYTES = 500 * 1024;

/** Quantos caracteres o nome de um arquivo enviado aceita. */
export const MAX_FILE_NAME = 255;

// WHY: o tipo do conteúdo sai da extensão, por catálogo fechado, e nunca do que o navegador declara (ADR 0053).
export const FILE_EXTENSIONS: Readonly<
  Record<FileType, Readonly<Record<string, string>>>
> = {
  pdf: { pdf: 'application/pdf' },
  image: {
    jpg: 'image/jpeg',
    jpeg: 'image/jpeg',
    png: 'image/png',
    webp: 'image/webp',
  },
  document: {
    doc: 'application/msword',
    docx: 'application/vnd.openxmlformats-officedocument.wordprocessingml.document',
    odt: 'application/vnd.oasis.opendocument.text',
  },
  spreadsheet: {
    xls: 'application/vnd.ms-excel',
    xlsx: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
    ods: 'application/vnd.oasis.opendocument.spreadsheet',
    csv: 'text/csv',
  },
  text: { txt: 'text/plain' },
};

export const FILE_TYPE_LABELS: Readonly<Record<FileType, string>> = {
  pdf: 'PDF',
  image: 'Imagem',
  document: 'Documento',
  spreadsheet: 'Planilha',
  text: 'Texto',
};

export interface FileNameOfTypes {
  readonly name: string;
  readonly types: readonly FileType[];
}

/** O tipo do conteúdo de um arquivo com esse nome, entre os tipos aceitos; `undefined` quando não serve. */
export function mediaTypeOf({
  name,
  types,
}: FileNameOfTypes): string | undefined {
  const dot = name.lastIndexOf('.');
  if (dot < 1) {
    return undefined;
  }
  const extension = name.slice(dot + 1).toLowerCase();
  for (const type of types) {
    const extensions = FILE_EXTENSIONS[type];
    if (Object.hasOwn(extensions, extension)) {
      return extensions[extension];
    }
  }
  return undefined;
}

/** As extensões aceitas, como o `accept` do seletor de arquivo as lê: `.pdf,.png`. */
export function acceptedExtensions(types: readonly FileType[]): string {
  return types
    .flatMap((type) => Object.keys(FILE_EXTENSIONS[type]))
    .map((extension) => `.${extension}`)
    .join(',');
}
