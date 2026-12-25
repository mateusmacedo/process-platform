# ADR 0059: Colaboração, participantes, fluxos de mensagem e parceiros

- **Status**: Aceito
- **Data**: 2026-12-25

## Contexto

Um processo conversa com quem está fora dele: fornecedores, clientes e outros processos da casa. No BPMN 2.0, quem conversa é o participante (`Participant`), desenhado como Pool, e cada troca entre dois deles é um fluxo de mensagem (`MessageFlow`); os dois moram na colaboração (`Collaboration`). O participante pode representar uma empresa (`PartnerEntity`) e um papel (`PartnerRole`), que existem fora de qualquer processo.

Quatro forças pesam na decisão:

- **O documento do processo já tem as definições** (`declarations`, [ADR 0057](./0057-eventos-mensagens-sinais-erros-e-escalacoes.md)), com leitura estrita: o membro que o serviço não conhece recusa o documento. O `process`, o `run` e o `run-worker` leem o documento com a mesma lib.
- **O hash da versão resume o processo** ([ADR 0039](./0039-modelagem-simulacao-e-publicacao-de-processos.md)). O que entra na forma canônica não pode mudar o hash das versões já publicadas.
- **O compilador da execução, a validação e o painel andam por todas as ligações do desenho.** O que entra em `graph.edges` é caminho de ficha.
- **A mesma empresa conversa com vários processos.** Declará-la em cada documento repetiria o cadastro e não responderia em quais processos ela participa.

## Decisão

### Duas casas para o mesmo modelo

A colaboração tem duas casas, com os mesmos registros (`Collaboration`, `Participant`, `MessageFlow`):

- **No documento do processo**, em `declarations.collaboration`: com quem este processo conversa. É a única que existe hoje.
- **Num documento próprio do espaço**, com vários processos: decidida, e ainda não construída.

### A colaboração no documento do processo

- **Participante**: `id`, `name`, `processRef`, `outlined`, `partnerEntityRefs` e `partnerRoleRefs`, mais a documentação e as extensões de todo elemento. O `processRef` tem três formas: o próprio processo (`{ "self": true }`, uma vez só), a versão publicada de outro (`definitionId`, `name` e `version`) ou ausente, a caixa-preta, de quem só se conhecem as mensagens. O `outlined` diz se o Pool tem contorno e só é gravado quando difere do padrão: sem contorno no próprio processo, com contorno nos outros. Um só Pool pode ficar sem contorno.
- **Fluxo de mensagem**: `id`, `name`, `sourceRef` e `targetRef`. Cada ponta diz o participante (`participantRef`) e, quando o fluxo entra no Pool, o elemento do processo dele (`elementRef`), com `/` entre os níveis de subprocesso, como o motor endereça uma etapa. O id do elemento sozinho não basta: o processo duplicado nasce com os mesmos ids do original, e a colaboração pode ter os dois.
- **Só entra o que tem efeito.** `isClosed`, `participantMultiplicity`, `interfaceRefs`, `endPointRefs`, as associações, `messageRef` e `correlationKeys` recusam o documento, com o caminho do membro, até a entrega que lhes der função.
- **O fluxo de mensagem fica fora de `graph.edges`.** Nenhuma ficha passa por ele, e nenhuma regra de ligação do desenho precisa conhecê-lo.
- **Na forma canônica só quando tem conteúdo.** Sem participante, fluxo, nome, documentação nem extensão, a colaboração conta como nenhuma e não é gravada; o hash das versões sem ela não muda, e nenhum número novo de semântica é preciso. A comparação de versões mostra os participantes, os fluxos e o que a colaboração diz de si.

### As regras de conexão

O catálogo de nós diz, por tipo, de que lado de um fluxo de mensagem ele pode ficar (`messageFlowSide`: `none`, `source`, `target` ou `both`), pela Table 7.4 da especificação, e o `GET /node-types` o publica, para o serviço e o painel usarem a mesma tabela. O gateway e o artefato são recusados pela categoria. O Início só é destino, e o Fim só é origem. O evento é aceito pelo tipo; a exigência de uma definição de mensagem nele entra com os eventos de mensagem nos fluxos.

A validação recusa, com o participante ou o fluxo e o texto em português: `participant-self-repeated`, `pool-outline-repeated`, `participant-process-unknown`, `partner-unknown`, `message-flow-same-pool`, `message-flow-end-unknown` e `message-flow-end-not-allowed`. O id repetido é o `duplicate-declaration-id`, comum a todas as definições.

### Os parceiros, cadastro do espaço no `process`

- As empresas e os papéis são um cadastro do espaço, no `process`, ao lado das conexões ([ADR 0044](./0044-atividades-automaticas-e-conectores-no-worker-go.md)), administrado por `workspace:manage` e lido também por quem desenha processos. O participante cita o parceiro pelo id.
- **O uso é gravado na publicação**, na mesma transação da versão: um item por versão e parceiro, na partição do parceiro, e a marca `inUse` no item dele, como nas conexões. A gravação exige que o parceiro ainda exista (`409 conflict`). O rascunho não prende o parceiro.
- **Em quais processos um parceiro é usado** sai desse índice, com o nome que cada processo tem agora, e vem na leitura de um parceiro (`usedBy`).
- **O parceiro em uso não sai**: a remoção responde `409 partner_in_use`, e a mensagem diz os processos. Quem confere é a própria gravação, e não uma leitura anterior.
- São duas ações por conexão e por parceiro numa transação que aceita 100: uma versão usa até 48 dos dois somados, e a que passa disso é recusada com `422 invalid_graph` (`version-uses-limit`).

### O que ainda não existe

O desenho dos Pools e dos fluxos no editor, na execução e na impressão; a colaboração do espaço, com vários processos, e as versões dela; e a execução: nenhuma mensagem é enviada nem recebida por um fluxo, e o interpretador ignora a colaboração.

Alternativas que ficaram de fora:

- **Participante como nó do grafo**: o serviço que não conhece o tipo o leria como Etapa, e a execução o trataria como atividade.
- **Ponta do fluxo com um id só, como no XML**: dois Pools com um processo e a cópia dele teriam a mesma ponta.
- **Parceiros nas definições de cada documento**: a mesma empresa se repetiria, e não haveria como dizer onde ela participa.
- **Parceiros no `access`**: ele é dono das pessoas e das permissões, e o parceiro de fora não tem nenhuma das duas.
- **Uso do parceiro calculado na leitura**, abrindo todas as versões: leria todos os documentos do espaço, e a remoção não teria como ser conferida na gravação.
- **Contorno do Pool só na apresentação**: o documento gravado fora da tela passaria com dois Pools sem contorno, o que a especificação proíbe.
- **Semântica nova para a colaboração**: seria um número sem comportamento que uma versão antiga pudesse ter.

## Consequências

- **Ganhos**: o processo diz com quem conversa, com as regras do BPMN conferidas antes de publicar; o hash das versões publicadas não muda; o cadastro de parceiros responde quem os usa e não perde o que está em uso.
- **Custos e riscos**:
  - A leitura do documento é estrita nos três serviços: o `process`, o `run` e o `run-worker` são implantados antes do painel que grava a colaboração. Um `run-worker` antigo recusa a versão publicada com ela, e voltar o serviço atrás pede desativar a versão.
  - A versão publicada antes do índice de uso não aparece em `usedBy`. Nenhuma dessas versões cita parceiro, porque o documento não tinha onde.
  - Desativar a versão não solta o parceiro, como não solta a conexão: a versão continua legível, e uma execução pode estar nela.
  - A validação e a publicação leem cada parceiro e cada versão citados, quatro de cada vez.
- **Gatilho de revisão**: a colaboração do espaço, a execução dos fluxos ou uma versão que precise de mais de 48 conexões e parceiros.
