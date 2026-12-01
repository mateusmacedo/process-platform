import { EMPTY_CATALOG, hasUnpublishedChanges } from '@/shared/process/catalog';
import { testDefinition } from '@/shared/process/catalog-test-data';

import {
  LEGACY_PROCESS_NAME,
  type StarterProcess,
  seedCatalog,
} from './catalog-seed';
import { DOCUMENT_VERSION } from './model/document';
import { serializeDocument } from './model/draft';
import { sampleProcess } from './model/sample-process';

const AT = '2026-11-26T12:00:00.000Z';

const starter: StarterProcess = {
  name: 'Pedido de compra',
  description: 'Do pedido ao recebimento.',
  drawing: { version: DOCUMENT_VERSION, lanes: [], graph: sampleProcess },
};

const legacyText = serializeDocument(starter.drawing);

describe('seedCatalog', () => {
  it('cria o processo inicial publicado como versão 1, com o nome e a descrição dele', () => {
    const seeded = seedCatalog({
      catalog: EMPTY_CATALOG,
      legacyDraft: null,
      starter,
      at: AT,
    });

    const [first] = seeded.catalog.definitions;
    expect(seeded.catalog.definitions).toHaveLength(1);
    expect(first.name).toBe('Pedido de compra');
    expect(first.description).toBe('Do pedido ao recebimento.');
    expect(first.versions.map((version) => version.version)).toEqual([1]);
    expect(hasUnpublishedChanges(first)).toBe(false);
    expect(seeded.legacyUnreadable).toBe(false);
  });

  it('leva o rascunho antigo legível como o primeiro processo', () => {
    const seeded = seedCatalog({
      catalog: EMPTY_CATALOG,
      legacyDraft: legacyText,
      starter,
      at: AT,
    });

    const names = seeded.catalog.definitions.map((item) => item.name);
    expect(names).toEqual([LEGACY_PROCESS_NAME, 'Pedido de compra']);
    expect(seeded.catalog.definitions[0].draftText).toBe(legacyText);
    expect(seeded.catalog.definitions[0].versions).toEqual([]);
  });

  it('deixa de fora o rascunho antigo ilegível e avisa', () => {
    const seeded = seedCatalog({
      catalog: EMPTY_CATALOG,
      legacyDraft: '{quebrado',
      starter,
      at: AT,
    });

    expect(seeded.legacyUnreadable).toBe(true);
    expect(seeded.catalog.definitions.map((item) => item.name)).toEqual([
      'Pedido de compra',
    ]);
  });

  it('não publica o processo inicial que tem erro de validação', () => {
    const broken: StarterProcess = {
      ...starter,
      drawing: { ...starter.drawing, graph: { nodes: [], edges: [] } },
    };

    const seeded = seedCatalog({
      catalog: EMPTY_CATALOG,
      legacyDraft: null,
      starter: broken,
      at: AT,
    });

    expect(seeded.catalog.definitions[0].versions).toEqual([]);
    expect(seeded.catalog.definitions[0].draftText).not.toBeNull();
  });

  it('devolve o catálogo que já tem processo sem mudar nada', () => {
    const catalog = { definitions: [testDefinition()] };

    const seeded = seedCatalog({
      catalog,
      legacyDraft: legacyText,
      starter,
      at: AT,
    });

    expect(seeded.catalog).toBe(catalog);
    expect(seeded.legacyUnreadable).toBe(false);
  });
});
