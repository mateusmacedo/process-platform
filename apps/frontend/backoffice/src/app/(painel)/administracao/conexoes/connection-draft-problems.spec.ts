import { fakeConnection } from '@/shared/api/connection-api-fake';

import { type ConnectionDraft, draftOf, emptyDraft } from './connection-draft';
import { draftProblems } from './connection-draft-problems';

const SAVED_SECRET_CONNECTION = fakeConnection({
  authHeader: 'Authorization',
  secretConfigured: true,
});

function creationProblems(draft: ConnectionDraft) {
  return draftProblems({ draft, connection: null });
}

describe('draftProblems', () => {
  it('não aponta nada num formulário completo', () => {
    const draft = {
      ...emptyDraft(),
      name: 'API',
      destination: 'https://api.exemplo.com',
    };

    expect(creationProblems(draft)).toEqual({});
  });

  it('pede o nome e o destino, com o texto certo para cada tipo', () => {
    expect(creationProblems(emptyDraft())).toEqual({
      name: 'Informe o nome da conexão.',
      destination: 'Informe a URL de destino.',
    });
    const email = { ...emptyDraft(), type: 'email' as const };
    expect(creationProblems(email).destination).toBe(
      'Informe o endereço para respostas.',
    );
  });

  it('recusa nome só com espaços e nome acima de 80 caracteres', () => {
    const base = { ...emptyDraft(), destination: 'https://a.exemplo.com' };

    const nameProblem = (name: string) =>
      creationProblems({ ...base, name }).name;

    expect(nameProblem('   ')).toBe('Informe o nome da conexão.');
    expect(nameProblem('a'.repeat(81))).toBe(
      'O nome tem no máximo 80 caracteres.',
    );
    expect(nameProblem('a'.repeat(80))).toBeUndefined();
  });

  it('só aceita capacidade inteira de 1 a 100', () => {
    const base = {
      ...emptyDraft(),
      name: 'API',
      destination: 'https://api.exemplo.com',
    };
    const message = 'A capacidade vai de 1 a 100.';

    const capacityProblem = (capacity: string) =>
      creationProblems({ ...base, capacity }).capacity;

    for (const capacity of ['', '0', '101', '2.5', 'abc']) {
      expect(capacityProblem(capacity)).toBe(message);
    }
    for (const capacity of ['1', '100', ' 7 ']) {
      expect(capacityProblem(capacity)).toBeUndefined();
    }
  });

  it('só aceita chamadas por minuto inteiras de 1 a 600', () => {
    const base = {
      ...emptyDraft(),
      name: 'API',
      destination: 'https://api.exemplo.com',
    };
    const message = 'As chamadas por minuto vão de 1 a 600.';

    const rateProblem = (ratePerMinute: string) =>
      creationProblems({ ...base, ratePerMinute }).ratePerMinute;

    for (const ratePerMinute of ['', '0', '601', '2.5', 'abc']) {
      expect(rateProblem(ratePerMinute)).toBe(message);
    }
    for (const ratePerMinute of ['1', '600', ' 60 ']) {
      expect(rateProblem(ratePerMinute)).toBeUndefined();
    }
  });
});

describe('draftProblems: domínios dos destinatários', () => {
  const email = {
    ...emptyDraft(),
    name: 'Avisos',
    type: 'email' as const,
    destination: 'respostas@exemplo.com',
  };

  function domains(count: number, separator: string): string {
    const names = Array.from({ length: count }, (_, i) => `d${i}.exemplo.com`);
    return names.join(separator);
  }

  it('aceita até 20 domínios e recusa mais, qualquer que seja o separador', () => {
    const message = 'Informe no máximo 20 domínios.';

    for (const separator of ['\n', ', ', '; ', ' ']) {
      const twenty = {
        ...email,
        allowedRecipientDomains: domains(20, separator),
      };
      const twentyOne = {
        ...email,
        allowedRecipientDomains: domains(21, separator),
      };

      expect(creationProblems(twenty).allowedRecipientDomains).toBeUndefined();
      expect(creationProblems(twentyOne).allowedRecipientDomains).toBe(message);
    }
  });

  it('aceita a lista vazia, que deixa passar qualquer destinatário', () => {
    expect(creationProblems(email)).toEqual({});
  });

  it('não confere a lista numa conexão HTTP, que não a envia', () => {
    const http = {
      ...emptyDraft(),
      name: 'API',
      destination: 'https://api.exemplo.com',
      allowedRecipientDomains: domains(21, '\n'),
    };

    expect(creationProblems(http)).toEqual({});
  });
});

describe('draftProblems: segredo e cabeçalho do segredo', () => {
  const base = {
    ...emptyDraft(),
    name: 'API',
    destination: 'https://api.exemplo.com',
  };

  it('pede o segredo quando há cabeçalho do segredo e nenhum segredo configurado', () => {
    const draft = { ...base, authHeader: 'Authorization' };

    expect(creationProblems(draft)).toEqual({
      secret: 'Informe o segredo que o cabeçalho vai levar.',
    });
  });

  it('pede o cabeçalho quando há segredo digitado e nenhum cabeçalho', () => {
    const draft = { ...base, secret: 'tok' };
    const problems = {
      authHeader: 'Informe o nome do cabeçalho que vai levar o segredo.',
    };

    expect(creationProblems(draft)).toEqual(problems);
    expect(
      draftProblems({ draft, connection: SAVED_SECRET_CONNECTION }),
    ).toEqual(problems);
  });

  it('aceita o cabeçalho com um segredo já configurado e o segredo vazio, que mantém o atual', () => {
    const draft = { ...base, authHeader: 'Authorization' };

    expect(
      draftProblems({ draft, connection: SAVED_SECRET_CONNECTION }),
    ).toEqual({});
  });

  it('aceita o cabeçalho apagado com o segredo vazio, que tira os dois', () => {
    expect(
      draftProblems({ draft: base, connection: SAVED_SECRET_CONNECTION }),
    ).toEqual({});
  });

  it('aceita o par completo e a conexão sem nenhum dos dois', () => {
    const pair = { ...base, authHeader: 'Authorization', secret: 'tok' };

    expect(creationProblems(pair)).toEqual({});
    expect(creationProblems(base)).toEqual({});
  });

  it('não confere o par numa conexão de e-mail', () => {
    const email = { ...base, type: 'email' as const, authHeader: 'x' };

    expect(creationProblems(email)).toEqual({});
  });
});

describe('draftProblems: troca do servidor do destino de uma conexão com segredo', () => {
  const saved = SAVED_SECRET_CONNECTION;
  const asked =
    'Ao trocar o servidor do destino, digite o segredo de novo ou apague o cabeçalho do segredo para tirá-lo.';

  function editing(changes: Partial<ConnectionDraft>) {
    return draftProblems({
      draft: { ...draftOf(saved), ...changes },
      connection: saved,
    });
  }

  it('pede o segredo de novo quando muda o nome do servidor, o esquema ou a porta', () => {
    for (const destination of [
      'https://outro.exemplo.com',
      'http://api.exemplo.com',
      'https://api.exemplo.com:8443',
    ]) {
      expect(editing({ destination })).toEqual({ secret: asked });
    }
  });

  it('não pede nada quando só o caminho muda ou a origem é a mesma escrita de outro jeito', () => {
    for (const destination of [
      'https://api.exemplo.com/v2/pedidos',
      'https://api.exemplo.com:443',
      'HTTPS://API.EXEMPLO.COM',
    ]) {
      expect(editing({ destination })).toEqual({});
    }
  });

  it('não pede nada quando a pessoa digita o segredo novo', () => {
    expect(
      editing({ destination: 'https://outro.exemplo.com', secret: 'novo' }),
    ).toEqual({});
  });

  it('não pede nada quando a pessoa apaga o cabeçalho do segredo, que tira o segredo', () => {
    expect(
      editing({ destination: 'https://outro.exemplo.com', authHeader: '' }),
    ).toEqual({});
  });

  it('deixa para o serviço o destino que o formulário não consegue ler', () => {
    expect(editing({ destination: 'não é uma url' })).toEqual({});
  });

  it('não confere a conexão que não tem segredo, nem a criação', () => {
    const without = fakeConnection();
    const draft = { ...draftOf(without), destination: 'https://outro.com' };

    expect(draftProblems({ draft, connection: without })).toEqual({});
    expect(creationProblems(draft)).toEqual({});
  });
});
