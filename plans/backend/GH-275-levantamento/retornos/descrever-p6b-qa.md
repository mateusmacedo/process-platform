# P6b (qa): testes do que faltava nas telas de "Descrever processo"

## Situação

| Arquivo (em `apps/frontend/backoffice/src/app/(painel)/processos/description/`) | Resultado        | Esperado |
| ------------------------------------------------------------------------------- | ---------------- | -------- |
| `description-screen.spec.tsx`                                                   | 24/24            | verde    |
| `description-arrival.spec.tsx` (novo)                                           | 7/7              | verde    |
| `description-resume.spec.tsx` (novo)                                            | 0/5              | vermelho |
| `description-changes.spec.tsx` (novo)                                           | 0/6              | vermelho |
| `description-stalled.spec.tsx` (novo)                                           | 0/2              | vermelho |
| `description-test-kit.tsx` (novo)                                               | apoio, sem teste |          |

Todas as rodadas: um arquivo por chamada, pelo `heavy-run`, com o limite de tempo padrão (5 s). Nenhum código de produção alterado.

Tempo e carga: na rodada final o teste mais lento do `screen` levou 3,4 s (load 4,9). Com load 6,7 a 8,5 o "parar oferece ficar com o que existe" chegou a 4,9 s e uma vez estourou os 5 s (antes de eu reduzir os passos da revelação).

`tsc`/`typecheck` dos specs **não rodou**. Pedir a quem orquestra: `pnpm nx typecheck backoffice`.

## Item 1: espera em passos

- `previewReady`, "pausar" e "parar" usam `reveal()`: espera 1 s (primeira leitura sem canal) e depois um passo de 250 ms por parte, mais um de folga.
- O laço só do retorno não bastava com poucos passos: com `partes + 2` passos, sem contar a primeira leitura, 7 testes falhavam.

## Mudança de produção durante o trabalho (não é minha)

Às 21:09 o `use-description-flow.ts` passou a mandar `discarded` e `obsolete` **sem** `validation` (`assistance-contract.ts`: "Ausente quando nada foi validado"). Alinhei as duas expectativas correspondentes do `description-screen.spec.tsx` (`validation: null` saiu). Confira se a mudança é intencional.

## Vermelho: falha esperada por teste

### `description-resume.spec.tsx`

| Teste                                                            | Falha de hoje                                                  |
| ---------------------------------------------------------------- | -------------------------------------------------------------- |
| volta o pedido aberto neste rascunho, com as partes já recebidas | a região "Proposta" não existe depois de recarregar            |
| guarda o processo e a chave do pedido, sem o texto               | `sessionStorage` vazio (`[]`)                                  |
| não volta para outra pessoa na mesma aba                         | falha no controle: a própria pessoa também não recebe de volta |
| não volta em outro espaço                                        | idem, no controle                                              |
| não volta o pedido vencido                                       | idem, no controle                                              |

Os três últimos têm a asserção negativa e o controle positivo no mesmo teste; a negativa passa hoje por ausência e só vale com a implementação (sem sabotagem possível agora).

No teste de outra pessoa, o filtro por pessoa é do serviço e o falso não guarda quem pediu: o teste faz `listOpenSuggestions` devolver vazio para a outra pessoa. Ele pega a implementação que restaura só pelo `sessionStorage` sem conferir a pessoa.

### `description-changes.spec.tsx`

| Teste                                  | Falha de hoje                                       |
| -------------------------------------- | --------------------------------------------------- |
| ramo padrão                            | a prévia só traz o bloco novo, sem "Antes … Depois" |
| proposta que só altera o que já existe | **nenhuma prévia aparece**                          |
| condição do ramo                       | sem "Antes … Depois"                                |
| regra de exibição do campo             | idem                                                |
| campo acrescentado a um formulário     | idem                                                |
| responsável, pelo nome do bloco        | não há o campo "Responsável de Antiga"              |

Formato assumido, que o desenho não fixa: na região "Proposta", o texto `Antes` seguido do valor antigo e `Depois` seguido do novo.

### `description-stalled.spec.tsx`

Os dois falham por não haver aviso (`role="alert"` na região "Descrever processo") nem "Tentar de novo". Antes disso, a precondição confirma que o acompanhamento parou (nenhuma leitura em 60 s).

## Verde: sabotagem que derruba cada teste

Uma por vez, em `description-arrival.spec.tsx`, todas restauradas e conferidas com `cmp`.

| Teste                                       | Sabotagem                                                                                               |
| ------------------------------------------- | ------------------------------------------------------------------------------------------------------- |
| cresce um bloco por vez, parado onde nasceu | `suggestion-reveal.ts` revela tudo de uma vez; ou `use-preview-canvas.ts` desloca os nós a cada chegada |
| anuncia cada bloco                          | `use-preview-announcement.ts` anuncia vazio                                                             |
| rótulo "Proposta", só nos blocos da prévia  | `ariaLabel` sem o prefixo                                                                               |
| foco não se move                            | `blur()` na chegada de bloco                                                                            |
| movimento reduzido segue gradual            | revela tudo quando o `matchMedia` casa                                                                  |
| movimento reduzido sem animação             | `duration` sempre `PAN_MS`; `duration` de 60 s; sem `setCenter`                                         |
| aplica dentro do subprocesso                | `levelPath` da materialização sempre na raiz                                                            |

O rótulo visível "Proposta" é CSS (`_process-editor.scss`, `::after`), que o jsdom não aplica: o teste cobre a classe e o `aria-label`, não o desenho.

## Defeitos e lacunas para o frontend e o desenho

1. Proposta que só altera o que já existe não aparece: `hasProposal` depende de `full.origins.length > 0` (`use-description-flow.ts`).
2. Responsável de bloco existente aparece com o identificador (`Responsável de old-1`): `proposal-panel.tsx` usa `origin?.label ?? item.ref.nodeId`, e bloco existente não tem `origin`.
3. "Nome" e "prazo" estão no pedido, mas o contrato não tem operação que os altere (`SUGGESTION_OPERATION_TYPES`): não há teste para eles.

## Decisões

| Questão                       | Opções                                                                        | Escolhida e porquê                                                                                                                                                                                             |
| ----------------------------- | ----------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Harness dos specs novos       | copiar em cada arquivo; importar de um spec; criar `description-test-kit.tsx` | o kit, no padrão dos `*-test-kit` vizinhos. Fica fora da lista literal `*.spec.*`: vete se não quiser                                                                                                          |
| Passos da revelação           | 40 fixos; partes + folga com a primeira leitura                               | a segunda: 40 passos aproximam o teste dos 5 s                                                                                                                                                                 |
| Desenho com coisas existentes | montar pela tela; injetar no `createProcess` falso                            | injetar (`processesWith`): o painel só abre a descrição em rascunho novo                                                                                                                                       |
| Retomada                      | simular por remontagem; chamar o hook                                         | remontagem com o mesmo serviço falso e `sessionStorage`, só pelo que a pessoa vê                                                                                                                               |
| O que a guarda deve conter    | só "sem o texto"; chave e processo, sem o texto                               | a segunda, do desenho da base 3.5; só a negativa passaria com a guarda vazia                                                                                                                                   |
| Pessoa na sessão              | `testSession` sem `personId`; com `personId`                                  | com: o painel não guarda nada de aba sem o id da pessoa (`AGENTS.md` do backoffice)                                                                                                                            |
| Câmera no jsdom               | não testar; medir o canvas no spec                                            | medir (800×600 no `.react-flow__renderer`), partindo da vista do segundo bloco, porque o canvas enquadra sozinho o primeiro. A primeira versão do teste passava sem câmera nenhuma; a sondagem achou e corrigi |

## Não coberto

- Navegador real, e2e, aparência do rótulo.
- Retomada quando a resposta do `POST` se perde.
- Cópia de segurança dos arquivos não versionados de `description/`: `/tmp/claude-backups/20261230_210123/`.
