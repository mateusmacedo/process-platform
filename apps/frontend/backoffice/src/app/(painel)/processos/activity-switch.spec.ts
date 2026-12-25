import { ERP_CONNECTION, readyChoices } from './activity-choices-test-kit';
import { activityNameOf, activitySwitch } from './activity-switch';
import type { BlockData } from './model/blocks';

const CHOICES = readyChoices();
const LOADING = { ...CHOICES, activities: { kind: 'loading' } as const };

const DATA: BlockData = {
  label: 'Registrar no ERP',
  activityType: 'http.request.v1',
  connectionId: ERP_CONNECTION.connectionId,
  inputMappings: [
    { id: 'a', key: 'path', expression: '"/pedidos"' },
    { id: 'b', key: 'sumiu', expression: '1' },
  ],
};

describe('activitySwitch', () => {
  it('mantém a conexão e as expressões que servem à nova versão', () => {
    const change = activitySwitch({
      data: DATA,
      id: 'http.request.v2',
      choices: CHOICES,
    });

    expect(change).toMatchObject({
      activityType: 'http.request.v2',
      connectionId: ERP_CONNECTION.connectionId,
    });
    expect(change?.inputMappings?.map(({ key }) => key)).toEqual(['path']);
  });

  it('tira a conexão e as expressões que não servem à outra atividade', () => {
    expect(
      activitySwitch({ data: DATA, id: 'email.send.v1', choices: CHOICES }),
    ).toEqual({
      activityType: 'email.send.v1',
      connectionId: undefined,
      inputMappings: undefined,
    });
  });

  it.each([
    ['o catálogo não chega', LOADING, 'http.request.v2'],
    ['a atividade não está nele', CHOICES, 'http.request.v9'],
  ])('não muda nada enquanto %s', (_, choices, id) => {
    expect(activitySwitch({ data: DATA, id, choices })).toBeUndefined();
  });
});

describe('activityNameOf', () => {
  it('dá o título e a versão da atividade do catálogo', () => {
    const nameOf = activityNameOf(CHOICES);

    expect(nameOf('http.request.v2')).toContain('(versão 2)');
    expect(nameOf('http.request.v9')).toBeUndefined();
  });

  it('não dá nome enquanto o catálogo não chega', () => {
    expect(activityNameOf(LOADING)('http.request.v2')).toBeUndefined();
  });
});
