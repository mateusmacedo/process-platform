'use client';

import { CButton } from '@coreui/react';
import { useState } from 'react';

import type { ApiError } from '@/shared/api/api-result';
import { usePanelApi } from '@/shared/api/panel-api-context';
import { taskErrorMessage } from '@/shared/api/task-errors';

import type { FileReference } from './file-reference';
import { formatBytes } from './file-size';
import { saveFile } from './save-file';

const NOT_FOUND = 404;

function downloadFailure(error: ApiError): string {
  return error.status === NOT_FOUND
    ? 'O arquivo não está mais disponível.'
    : taskErrorMessage(error);
}

export interface FileDownloadButtonProps {
  readonly workspaceId: string;
  readonly file: FileReference;
}

/** Baixa um arquivo do formulário pelo `task`, através do BFF, e o salva com o nome dele. */
export function FileDownloadButton({
  workspaceId,
  file,
}: Readonly<FileDownloadButtonProps>) {
  const { tasks } = usePanelApi();
  const [busy, setBusy] = useState(false);
  const [failure, setFailure] = useState<string | undefined>();

  async function download() {
    if (busy) {
      return;
    }
    setBusy(true);
    setFailure(undefined);
    const result = await tasks.downloadFile({
      workspaceId,
      taskId: file.taskId,
      fileId: file.fileId,
    });
    setBusy(false);
    if (!result.ok) {
      setFailure(downloadFailure(result.error));
      return;
    }
    saveFile({ blob: result.value.blob, fileName: file.name });
  }

  return (
    <span className="d-block">
      <span>{file.name}</span>{' '}
      <span className="text-body-secondary">({formatBytes(file.size)})</span>{' '}
      <CButton
        type="button"
        color="link"
        size="sm"
        className="p-0 align-baseline"
        aria-busy={busy}
        aria-label={`Baixar ${file.name}`}
        onClick={() => void download()}
      >
        Baixar
      </CButton>
      {failure === undefined ? null : (
        <span role="alert" className="d-block small text-danger">
          {failure}
        </span>
      )}
    </span>
  );
}
