'use client';

import { useEffect, useRef, useState } from 'react';

export interface Importing {
  /** O contrato que o arquivo novo atualiza; ausente na importação nova. */
  readonly contractId?: string;
}

export interface OpeningParams extends Importing {
  readonly opener: HTMLElement;
}

/** Qual importação está aberta; ao fechar, o foco volta ao botão que a abriu. */
export function useImportDialog() {
  const [importing, setImporting] = useState<Importing | null>(null);
  const opener = useRef<HTMLElement | null>(null);

  useEffect(() => {
    if (importing === null) {
      opener.current?.focus();
      opener.current = null;
    }
  }, [importing]);

  return {
    importing,
    open({ opener: button, contractId }: OpeningParams) {
      opener.current = button;
      setImporting({ contractId });
    },
    close: () => setImporting(null),
  };
}
