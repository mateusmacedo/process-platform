import {
  acceptsExceptions,
  BLOCK_CATEGORIES,
  BLOCK_SPECS,
  blockName,
  hasBranches,
  hasRole,
  hasStepFields,
  isBlockKind,
  kindOf,
  specOf,
  usesActivity,
} from './block-specs';

describe('catálogo de blocos', () => {
  it('lista os vinte e cinco blocos na ordem da biblioteca', () => {
    expect(BLOCK_SPECS.map((spec) => spec.label)).toEqual([
      'Início',
      'Aguardar evento',
      'Lançar evento',
      'Temporizador',
      'Evento de borda',
      'Fim',
      'Etapa',
      'Tarefa humana',
      'Aprovação',
      'Tarefa automatizada',
      'Script',
      'Para cada',
      'Enviar mensagem',
      'Receber mensagem',
      'Subprocesso',
      'Decisão exclusiva',
      'Decisão por evento',
      'Convergência de alternativas',
      'Decisão inclusiva',
      'Junção inclusiva',
      'Abertura paralela',
      'Sincronização paralela',
      'Laço',
      'Objeto de dados',
      'Anotação',
    ]);
  });

  it('põe todo bloco num grupo da biblioteca', () => {
    const categories = BLOCK_CATEGORIES.map((entry) => entry.category);

    for (const spec of BLOCK_SPECS) {
      expect(categories).toContain(spec.category);
    }
  });

  it('reconhece só os tipos do catálogo', () => {
    expect(isBlockKind('parallel-join')).toBe(true);
    expect(isBlockKind('toString')).toBe(false);
    expect(isBlockKind(42)).toBe(false);
  });

  it('trata nó sem tipo conhecido como Etapa', () => {
    expect(kindOf({ type: 'merge' })).toBe('merge');
    expect(kindOf({ type: 'outro' })).toBe('task');
    expect(kindOf({})).toBe('task');
  });

  it('descreve a cardinalidade de entrada e saída de cada tipo', () => {
    expect(specOf('start')).toMatchObject({ input: 'none', output: 'single' });
    expect(specOf('human-task')).toMatchObject({
      input: 'one',
      output: 'single',
    });
    expect(specOf('wait-event')).toMatchObject({
      input: 'one',
      output: 'events',
    });
    expect(specOf('approval')).toMatchObject({
      category: 'activities',
      input: 'one',
      output: 'verdicts',
    });
    expect(specOf('parallel-join')).toMatchObject({
      input: 'many',
      output: 'single',
    });
    expect(specOf('exception')).toMatchObject({
      input: 'none',
      output: 'single',
    });
    expect(specOf('end')).toMatchObject({ input: 'many', output: 'none' });
    expect(specOf('loop')).toMatchObject({
      category: 'gateways',
      input: 'many',
      output: 'passes',
    });
    expect(specOf('annotation')).toMatchObject({
      input: 'none',
      output: 'none',
    });
    expect(specOf('for-each')).toMatchObject({
      category: 'activities',
      input: 'one',
      output: 'single',
    });
  });

  it('deixa o Início e a Decisão por evento levarem a vários blocos pela mesma saída', () => {
    const many = BLOCK_SPECS.filter((spec) => spec.outputLimit === 'many');

    expect(many.map((spec) => spec.kind)).toEqual(['start', 'event-gateway']);
  });

  it('separa os tipos com ramos', () => {
    expect(hasBranches('inclusive-split')).toBe(true);
    expect(hasBranches('merge')).toBe(false);
  });

  it('aceita evento de borda nas nove atividades, e em nenhum outro bloco', () => {
    const owners = BLOCK_SPECS.filter((spec) => acceptsExceptions(spec.kind));

    expect(owners.map((spec) => spec.kind).toSorted()).toEqual([
      'approval',
      'automated-task',
      'for-each',
      'human-task',
      'receive-task',
      'script-task',
      'send-message',
      'subprocess',
      'task',
    ]);
  });

  it('trata a Aprovação como a Tarefa humana: tem papel, aceita exceção e tem campos', () => {
    expect(isBlockKind('approval')).toBe(true);
    expect(hasRole('approval')).toBe(true);
    expect(hasRole('human-task')).toBe(true);
    expect(hasRole('automated-task')).toBe(false);
    expect(acceptsExceptions('approval')).toBe(true);
    expect(acceptsExceptions('subprocess')).toBe(true);
    expect(hasStepFields('approval')).toBe(true);
    expect(hasStepFields('task')).toBe(true);
  });

  it('dá campos do resultado às atividades que registram o que voltou, e não ao bloco de passagem', () => {
    expect(hasStepFields('for-each')).toBe(true);
    expect(hasStepFields('script-task')).toBe(true);
    expect(hasStepFields('timer')).toBe(false);
    expect(hasStepFields('decision')).toBe(false);
  });

  it('tira os campos a declarar da tarefa automatizada e do envio, que executam uma atividade do catálogo', () => {
    expect(hasStepFields('automated-task')).toBe(false);
    expect(hasStepFields('send-message')).toBe(false);
    expect(usesActivity('automated-task')).toBe(true);
    expect(usesActivity('send-message')).toBe(true);
    expect(usesActivity('task')).toBe(false);
  });

  it('usa o nome do tipo quando o título está vazio', () => {
    expect(blockName({ type: 'timer', data: { label: '  ' } })).toBe(
      'Temporizador',
    );
    expect(blockName({ type: 'timer', data: { label: 'Esperar' } })).toBe(
      'Esperar',
    );
  });
});
