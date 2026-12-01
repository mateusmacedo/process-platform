import { EMPTY_CATALOG, hasUnpublishedChanges } from '@/shared/process/catalog';

import { seedCatalog } from './catalog-seed';
import { DEMO_PROCESSES } from './demo/demo-definitions';
import { laneIssues } from './model/document';
import { findIssues } from './model/validation';
import { starterProcess } from './starter-process';

describe('starterProcess', () => {
  it('é o Pedido de compra no desenho que os dados de demonstração publicam por último', () => {
    const starter = starterProcess();
    const [purchase] = DEMO_PROCESSES;

    expect(starter.name).toBe(purchase.name);
    expect(starter.description).toBe(purchase.description);
    expect(starter.drawing).toEqual(purchase.versions.at(-1)?.drawing);
  });

  it('abre no editor sem erro nem aviso', () => {
    const { drawing } = starterProcess();

    expect(laneIssues(drawing.lanes)).toEqual([]);
    expect(findIssues(drawing.graph)).toEqual([]);
  });

  it('entra publicado no catálogo vazio, sem alteração por publicar', () => {
    const seeded = seedCatalog({
      catalog: EMPTY_CATALOG,
      legacyDraft: null,
      starter: starterProcess(),
      at: '2026-11-28T12:00:00.000Z',
    });

    const [definition] = seeded.catalog.definitions;
    expect(definition.versions.map((version) => version.version)).toEqual([1]);
    expect(hasUnpublishedChanges(definition)).toBe(false);
  });
});
