import { useMemo, useState } from 'react';

import type { BoardReadingsScope } from './board-readings-context';
import type { ArchiveEntry } from './model/board';
import {
  bumpReadings,
  FIRST_READINGS,
  type ReadingVersions,
  trackReadings,
} from './reading-versions';
import type { BoardCommandStore } from './store/board-store';
import { type PagedReading, useReadPages } from './use-read-pages';

export interface ServiceReadings {
  /** A porta que manda as intenções e marca o que cada resposta deixou velho. */
  readonly tracked: Pick<BoardCommandStore, 'send' | 'snapshot'>;
  readonly readings: BoardReadingsScope;
  readonly archivePages: PagedReading<ArchiveEntry>;
}

const ARCHIVE_SUBJECT = 'archive';

/**
 * O que o quadro do serviço `board` lê à parte: as leituras do card aberto, relidas depois do comando que as muda, e
 * o arquivo do quadro, lido aos poucos e relido depois de arquivar ou restaurar.
 */
export function useServiceReadings(store: BoardCommandStore): ServiceReadings {
  const [versions, setVersions] = useState<ReadingVersions>(FIRST_READINGS);
  const tracked = useMemo(
    () =>
      trackReadings({
        store,
        onChanged: (kinds) =>
          setVersions((current) => bumpReadings({ versions: current, kinds })),
      }),
    [store],
  );
  const archivePages = useReadPages({
    read: store.readings.archive,
    subject: ARCHIVE_SUBJECT,
    version: versions.archive,
  });
  const readings = useMemo<BoardReadingsScope>(
    () => ({ readings: store.readings, versions }),
    [store.readings, versions],
  );
  return { tracked, readings, archivePages };
}
