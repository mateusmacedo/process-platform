import { serviceEventOf } from '../block-catalog-test-kit';
import { createBlock } from './block-factory';
import { notationOf } from './block-notation';
import { searchBlockSpecs } from './block-search';
import { BLOCK_SPECS, specOf } from './block-specs';
import type { BlockSpec } from './blocks';
import {
  choiceOf,
  entryNotation,
  isLibraryChoice,
  kindOfChoice,
  libraryEntries,
  TERMINATE_END,
} from './library-blocks';
import { sequentialIds } from './test-graph';

const END: BlockSpec = { ...specOf('end'), event: serviceEventOf('end') };

function entriesFor(...specs: readonly BlockSpec[]) {
  return libraryEntries(specs);
}

function terminateEntry() {
  const entry = entriesFor(END).find(
    (candidate) => candidate.ready === TERMINATE_END,
  );
  if (entry === undefined) {
    throw new Error('o Fim com término não está na biblioteca');
  }
  return entry;
}

describe('libraryEntries', () => {
  it('põe o Fim com término logo depois do Fim quando o serviço aceita o término', () => {
    const entries = entriesFor(specOf('start'), END, specOf('task'));

    expect(entries.map(choiceOf)).toEqual([
      'start',
      'end',
      'terminate-end',
      'task',
    ]);
    expect(terminateEntry()).toMatchObject({
      kind: 'end',
      label: 'Fim com término',
      category: 'events',
      output: 'none',
    });
  });

  it('não o oferece quando o serviço não aceita o término', () => {
    const older: BlockSpec = {
      ...specOf('end'),
      event: { role: 'throw', types: ['error', 'message'] },
    };

    expect(entriesFor(older)).toEqual([older]);
    expect(libraryEntries(BLOCK_SPECS)).toEqual(BLOCK_SPECS);
  });
});

describe('a escolha da biblioteca', () => {
  it('reconhece os tipos e o bloco pronto, e nada além deles', () => {
    expect(isLibraryChoice('timer')).toBe(true);
    expect(isLibraryChoice(TERMINATE_END)).toBe(true);
    expect(isLibraryChoice('conector-novo')).toBe(false);
    expect(isLibraryChoice(undefined)).toBe(false);
  });

  it('diz o tipo do bloco que ela insere', () => {
    expect(kindOfChoice(TERMINATE_END)).toBe('end');
    expect(kindOfChoice('merge')).toBe('merge');
  });

  it('cria um Fim já com o término e com o desfecho padrão', () => {
    const block = createBlock({
      kind: TERMINATE_END,
      position: { x: 1, y: 2 },
      createId: sequentialIds('id'),
    });

    expect(block).toEqual({
      id: 'id-2',
      type: 'end',
      position: { x: 1, y: 2 },
      data: {
        label: 'Fim com término',
        outcome: 'completed',
        eventDefinitions: [{ id: 'id-1', type: 'terminate' }],
      },
    });
  });
});

describe('entryNotation', () => {
  it('dá ao tipo a notação dele', () => {
    for (const spec of BLOCK_SPECS) {
      expect(entryNotation(spec)).toEqual(notationOf(spec.kind));
    }
  });

  it('dá ao Fim com término o círculo cheio e o nome dele', () => {
    expect(entryNotation(terminateEntry())).toMatchObject({
      shape: 'end-event',
      marker: 'terminate',
      bpmnName: 'Evento de fim de término',
    });
  });

  it.each([
    ['terminate', [TERMINATE_END]],
    ['cancelar o que falta', [TERMINATE_END]],
    ['encerrar tudo', ['end', TERMINATE_END]],
  ])('acha o Fim com término por "%s"', (query, expected) => {
    const found = searchBlockSpecs({
      specs: entriesFor(specOf('start'), END, specOf('timer')),
      query,
    });

    expect(found.map(choiceOf)).toEqual(expected);
  });
});
