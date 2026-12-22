# Entrega 01: relatório de decisões

Relatório pedido pelo mantenedor em 05/12/2026: a entrega 01 segue até o fim sem parada a cada passo, sempre pelo caminho recomendado, e cada escolha fica registrada aqui com as opções, a escolhida e o porquê. O progresso de cada passo continua no "Registro" de [01-quadro-e-cartoes.md](./01-quadro-e-cartoes.md).

## Decididas pelo mantenedor nesta sessão

| Passo  | Questão                                               | Escolha (todas pela recomendação)                                                                    |
| ------ | ----------------------------------------------------- | ---------------------------------------------------------------------------------------------------- |
| 01.12b | Como a API recebe as mudanças                         | Rota de comando por intenção para política; `PATCH` só para texto                                    |
| 01.12b | Transação com mais de um agregado                     | Exceção limitada, com a lista fechada no ADR 0037                                                    |
| 01.12b | Fatos e eventos                                       | Fatos internos na outbox; evento de integração só com consumidor conhecido                           |
| 01.12b | Regras do quadro                                      | Barreira e herança síncronas; reação como política assíncrona                                        |
| 01.12b | Histórico                                             | Projeção síncrona, na mesma transação                                                                |
| 01.12c | Plano e hipóteses (recibo, chave, outbox, sem efeito) | Aprovados; partes 2 e 3 numa execução só                                                             |
| 01.13  | Plano e hipóteses                                     | `beforeCardId`; disputa pela revisão; sem `allowedActions`; barreiras no 01.18; vizinhos no ADR 0037 |

## Escolhidas pelo assistente, pelo caminho recomendado

Cada entrada traz o passo, a questão, as opções com o que cada uma ganha e perde, a escolhida e o porquê.

### 01.14: Onde o teste contra o Floci mora e como roda

- **Opções**: 1) `@QuarkusTest` com a tag JUnit `floci` num arquivo próprio do `src/test`, excluída do `test`, e uma task `flociTest` no `build.gradle` do `board`, com o target do Nx inferido pelo `@nx/gradle` (sem cache): ganha nenhuma dependência nem configuração nova (os locks não mudam) e o `@QuarkusTest` no source set que o Quarkus suporta; perde o `@nx/gradle` gerando alvos atômicos `test-ci-flociTest--*` e `test-ci--FlociConcurrencyTest` sem uso (como os `test-ci-quarkusIntTest--*` que já existiam). 2) o source set `integrationTest` do plugin do Quarkus, com o `quarkusIntTest`: ganha a pasta separada; perde porque a task depende do `quarkusBuild` e é feita para o `@QuarkusIntegrationTest` (o guia do Quarkus manda o `@QuarkusTest` ficar no `test`). 3) source set próprio (JVM Test Suite): ganha a separação completa dos fakes; perde com configurações novas nos dois locks e o contorno que o guia do Quarkus documenta para `@QuarkusTest` fora do `test`. 4) script `bash` contra o serviço implantado, como o smoke: ganha o caminho inteiro; perde porque depende do deploy (01.24), do `access` implantado e de pessoa no Cognito, e não mede a disputa por dentro.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o `testing-conventions` pede arquivo dedicado fora do `affected` padrão; o ADR 0028 deixa a integração com o Floci local e fora do CI; o guia de testes do Quarkus (Context7, `getting-started-testing`) mantém o `@QuarkusTest` no source set `test`; o `gradle.lockfile` do `board` já tem as configurações do `test`. O CI roda `affected -t ... test` (`ci.yml`), que não chama o `flociTest`. Registrado na rule `services-java` (Testes) e no README do `board`.

### 01.14: Até onde o teste vai de verdade

- **Opções**: 1) a aplicação inteira no processo (rotas, `Commands`, casos de uso, `CommandRecords` e adaptadores DynamoDB) gravando na tabela `process-platform-local-board`, com só a porta `Grants` simulada (o `AccessClient` com `@InjectMock`): ganha o recibo lido antes do caso de uso e a disputa da mesma chave no `CommandRecords`, sem implantar; perde a validação do token e o `access` de verdade. 2) só os casos de uso com os adaptadores, sem HTTP: ganha menos peças; perde o `Commands`, que é onde a repetição em sequência devolve o recibo. 3) o serviço implantado no Floci: ganha o runtime Lambda; perde as dependências da opção 4 da questão anterior.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o passo é a disputa nas condições do DynamoDB e a repetição da `Idempotency-Key`, que vivem no `Commands` e no `CommandRecords`; o `testing-conventions` manda simular só na porta; os fakes `@Mock` saem pela `quarkus.arc.exclude-types` no `QuarkusTestProfile` (conferido: as gravações chegaram ao Floci, com os itens de histórico e de outbox contados pela consulta direta à tabela).

### 01.14: Runtime da aplicação no teste

- **Opções**: 1) `-Pruntime=container`, exigido pela task (o Gradle recusa o `flociTest` sem ele) e passado pelo target do Nx: ganha pedidos de fato simultâneos; perde a troca do classpath entre os runtimes (o Gradle recompila ao alternar). 2) o runtime padrão, `lambda`: ganha o mesmo artefato do deploy; perde a concorrência, porque o servidor de eventos simulado entrega um evento por vez, como um ambiente da Lambda. 3) duas instâncias da aplicação: ganha o modelo da Lambda (um pedido por ambiente); perde em complexidade, sem ganho na disputa, que acontece no DynamoDB.
- **Escolhida**: 1 (recomendada).
- **Por quê**: medido no Floci: no `lambda`, nenhuma transação foi cancelada, os 40 movimentos da leva passaram e a latência cresceu com o tamanho da leva (pedidos em fila); no `container`, a disputa apareceu. Na AWS, a concorrência da Lambda vem de vários ambientes, e a disputa é a mesma no DynamoDB.

### 01.14: Como medir a disputa

- **Opções**: 1) um `ExecutionInterceptor` do SDK só no teste (`TransactionMeter`), registrado por `quarkus.dynamodb.interceptors` no perfil, que conta as `TransactWriteItems` enviadas, as canceladas e, por motivo, o tipo do item recusado (começo da `sk`): ganha a medida exata sem tocar no código de produção; perde a contagem só no teste. 2) métrica ou log no adaptador: ganha a medida também na AWS; perde porque acrescenta observabilidade de produção fora do escopo do passo. 3) só os status e a latência: ganha simplicidade; perde as tentativas, que o ADR 0037 usa como gatilho.
- **Escolhida**: 1 (recomendada).
- **Por quê**: a configuração `quarkus.<serviço>.interceptors` é da extensão da AWS já usada (Context7, `quarkus-amazon-services`); o gatilho do ADR 0037 é a frequência das tentativas, que só a contagem das transações mostra.

### 01.14: Pausa entre as tentativas (backoff com jitter)

- **Opções**: 1) tentar de novo sem pausa, como já era: ganha a menor latência na disputa; perde o descompasso entre os perdedores, que tentam juntos. 2) backoff exponencial com jitter do Mutiny (`withBackOff(50 ms, 400 ms).withJitter(1.0)`), como a rule `performance` pede para retentativas: ganha o descompasso em tese; perde latência a cada disputa. 3) pausas maiores que a janela do Floci: ganha mais descompasso; perde centenas de milissegundos por disputa.
- **Escolhida**: 1 (recomendada).
- **Por quê**: medido no Floci com a opção 2: a leva de quatro passou 32 e 30 de 40 (sem pausa, 30 de 40 em todas as rodadas), sem redução das recusas; a latência variou mais com a carga da máquina do que com a pausa. O código voltou à tentativa sem pausa, com um `WHY:` no `WriteAttempts` apontando a medida do ADR 0037, para ninguém "corrigir" pela rule sem medir. A pausa fica como a primeira alternativa a medir de novo fora do Floci.

### 01.14: Contador com `ADD` condicional e o gatilho do ADR 0037

- **Opções**: 1) manter as colunas gravadas inteiras com a condição da revisão e registrar a disputa medida no ADR 0037, com o gatilho não disparado: ganha nenhum risco novo; perde a recusa de um em quatro numa leva simultânea. 2) ocupação por `ADD` condicional (a hipótese do 01.13): ganha movimentos sem limite que não disputam a ocupação; perde porque o `cardsEnd` (fim da coluna) continua condicionado, então a leva para o fim disputa do mesmo jeito, e os comandos de coluna teriam de parar de regravar o item inteiro. 3) rever o modelo do ADR agora: perde sem dado de tráfego real.
- **Escolhida**: 1 (recomendada).
- **Por quê**: a corrida do passo (dois pedidos) se resolve com uma nova tentativa e zero falhas em 10 de 10 rodadas; a recusa só aparece com quatro movimentos na mesma coluna na mesma fração de segundo, raro com pessoas operando o quadro. O ADR 0037 (Consequências, "Disputa medida") guarda os números e quando reavaliar.

### 01.14: `TransactionConflict` do DynamoDB da AWS

- **Opções**: 1) registrar o risco no ADR 0037 e tratar quando houver como observar: ganha escopo do passo; perde: na AWS, o movimento e os comandos de coluna e de quadro responderiam `500` nesse cancelamento. 2) tratar agora, no `BoardTable.refusedAt`, com teste unitário: ganha a correção antecipada; perde porque o Floci não produz o motivo (recusa com `ConditionalCheckFailed` em cada item, medido), então o passo não a confere, e o deploy na AWS é roadmap (`AGENTS.md`).
- **Escolhida**: 1 (recomendada).
- **Por quê**: a documentação da AWS (referência da `TransactionCanceledException`) lista `TransactionConflict` quando outra `TransactWriteItems` está em curso no mesmo item; o `refusedAt` só reconhece `ConditionalCheckFailed`. Fica como pendência antes de qualquer deploy fora do Floci.

### 01.14: Dados do teste no Floci

- **Opções**: 1) a tabela do ambiente local (`process-platform-local-board`, do `infra-local-data`), com um workspace novo por teste e os itens dele apagados no fim; endereço, tabela e credenciais fictícias fixos no perfil: ganha nenhum recurso novo e nenhum vazamento para fora do Floci; perde a disputa com outros usos da mesma tabela (nenhum hoje). 2) tabela própria do teste: perde porque seria recurso novo no Terraform (um dono por recurso, ADR 0004) só para teste. 3) deixar os dados: perde com o acúmulo de cartões e histórico sem expiração.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o isolamento por workspace está na chave (ADR 0033); o `AGENTS.md` da raiz fixa o Floci em `localhost:4566` com credenciais fictícias; conferido depois das execuções: a tabela voltou a zero itens.

### 01.15: Versão do validador de JSON Schema

- **Opções**: 1) `com.networknt:json-schema-validator` 2.0.8, a última da linha 2.x (Maven Central, publicada em 02/10/2026), com o Jackson 2: ganha a linha decidida na P10 e o Jackson 2.21.8 do lock do `board`; perde o que só a 3.x recebe daqui em diante. 2) 3.0.9, a mais nova (03/11/2026): ganha as correções recentes; perde porque pede o Jackson 3 (`tools.jackson`), que o repositório não usa. 3) 2.0.1, que o lock já tinha só na configuração de desenvolvimento do Quarkus (`quarkus-devtools-common`): ganha nenhum artefato novo; perde sete versões de correções e não é dependência de execução de ninguém.
- **Escolhida**: 1 (recomendada).
- **Por quê**: P10 e ADR 0031 fixam a linha 2.x pelo Jackson 2; o `maven-metadata.xml` do Maven Central lista 2.0.8 como a última 2.x; o BOM do Quarkus 3.40.1.2 não gerencia o artefato (conferido no `quarkus-bom-3.40.1.2.pom`), então a versão fica no `build.gradle`. Locks dos dois runtimes e `gradle/verification-metadata.xml` regenerados (2.0.8 e o `slf4j` 2.0.17 pedido por ele); o `enforcedPlatform` mantém o Jackson 2.21.8 e o `slf4j` 2.0.18, e os testes passaram com eles.

### 01.15: Onde mora o adaptador do validador

- **Opções**: 1) pacote novo `adapters/out/validation`, registrado na rule `services-java`: ganha o adaptador de biblioteca no lugar de adaptador de saída, como manda a `process-enforcement`; perde uma linha nova na lista de pacotes. 2) `adapters/out/persistence`: ganha nenhum pacote novo; perde porque validação não é persistência. 3) `config`: perde porque `config` é configuração e raiz de composição.
- **Escolhida**: 1 (recomendada).
- **Por quê**: a rule `services-java` manda levar ao mantenedor o caso que a lista não cobre; pela autorização da entrega, a lacuna foi fechada pela opção que segue a hexagonal (porta `CardFieldsValidator` no `domain/port/out`, adaptador em `adapters/out`) e registrada na própria rule.

### 01.15: Quem confere o recorte do esquema

- **Opções**: 1) o núcleo, em `CardFieldsSchema`, que lê o esquema para `CardFields` e lista cada ponto fora do recorte: ganha a regra de negócio (quais campos um tipo aceita) no `domain/model`, testável sem biblioteca, e o caminho de cada recusa; perde código próprio para o leitor do recorte. 2) o validador, contra um meta-esquema do recorte em JSON: ganha menos código Java; perde porque a regra vira recurso do adaptador e o núcleo continuaria precisando ler nomes, rótulos e opções. 3) só o validador dos valores, sem conferir o esquema: perde o "recusa, ao gravar o tipo, o esquema que sai do recorte" do ADR 0035.
- **Escolhida**: 1 (recomendada).
- **Por quê**: a rule `services-java` põe a regra no `domain/model`, e o ADR 0035 exige as duas conferências; os valores continuam com o `networknt`, atrás da porta, como o ADR manda.

### 01.15: O tipo de cartão como agregado

- **Opções**: 1) agregado próprio, no item `TYPE#<id>` da partição do quadro, com revisão própria: ganha editar um tipo sem disputar o item do quadro, como a coluna, e o desenho de dados do 01.3; perde mais uma porta (`CardTypes`). 2) dentro do agregado Quadro: ganha uma porta a menos; perde porque toda mudança de tipo gravaria o quadro e disputaria com a criação de cartões.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o `CardType` do 01.9 já tinha `Revision`, o desenho da tabela (README do `board`, Dados) já reservava `TYPE#<typeId>`, e o ADR 0037 rejeitou colunas dentro do quadro pelo mesmo motivo.

### 01.15: Rotas do catálogo de tipos

- **Opções**: 1) `POST .../card-types`, `PATCH .../card-types/{typeId}` (nome e cor, com `If-Match`), `PUT .../card-types/{typeId}/fields` (comando, `If-Match` opcional) e `DELETE .../card-types/{typeId}` (com `If-Match`), com os tipos na leitura do quadro: ganha o modelo do ADR 0037 (política por comando, texto por `PATCH`) e a leitura do quadro inteira de uma vez, como as colunas; perde uma rota de lista própria. 2) rota `GET .../card-types` separada: ganha a lista sem o quadro; perde porque a tela do quadro já lê o quadro e um pedido a mais não serve a ninguém hoje. 3) cor também como comando (`PUT .../color`): ganha a regra literal "PATCH só para texto"; perde porque cor não é política e o painel edita nome e cor juntos.
- **Escolhida**: 1 (recomendada).
- **Por quê**: os campos mudam a validação dos cartões (política, comando); nome e cor são aparência, como o painel faz (`updateCardType` com `name` e `color`); o ADR 0037 passou a listar nome e cor do tipo como texto descritivo.

### 01.15: Valores dos campos no PATCH do cartão

- **Opções**: 1) `fields` no `PATCH` do cartão, com `If-Match` obrigatório e `null` tirando o valor: ganha o formulário de título, descrição e campos salvo de uma vez, sem perder a edição de outra pessoa (o `If-Match` recusa a revisão velha), e a linha do escopo do plano (`PATCH {ws}/cards/{id}` com `422 invalid_card_fields`); perde a ampliação da lista de "texto descritivo" do ADR 0037. 2) comando `PUT {ws}/cards/{id}/fields` com todos os valores: ganha uma rota por intenção; perde porque, sem `If-Match`, a troca inteira apaga em silêncio o campo que outra pessoa preencheu. 3) comando por campo: perde com um pedido por campo num formulário.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o próprio ADR 0037 rejeitou "tudo por comando" porque editar título e descrição juntos pediria um saco de campos; os valores são conteúdo, sem regra do quadro que dependa deles. ADR 0037 e ADR 0035 atualizados.

### 01.15: Troca do tipo do cartão

- **Opções**: 1) `PUT {ws}/cards/{id}/type` com `typeId` e os valores, e `DELETE .../type`, comandos com `If-Match` opcional e nova tentativa: ganha a troca e os valores do tipo novo conferidos juntos (os obrigatórios do tipo novo nunca ficam vazios) e o fato `CardTypeChanged` do catálogo; perde mais uma linha na lista de exceções do ADR 0037 (cartão e contagem dos tipos). 2) `typeId` no `PATCH`: perde porque o tipo muda a regra dos valores (política). 3) trocar o tipo sem valores e preencher depois: perde o obrigatório conferido na troca.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o painel troca o tipo pelo detalhe do cartão (`setCardType`); o mesmo tipo com outros valores só troca os valores (`CardFieldsChanged`). A exceção nova entrou na tabela do ADR 0037. Criar o cartão já com tipo fica fora: o painel cria sem tipo (`addCard`) e escolhe depois.

### 01.15: Tipo em uso e a contagem de cartões do tipo

- **Opções**: 1) contagem `usage` no item do tipo, somada com `ADD` na transação que troca o tipo do cartão (com a condição de o tipo existir, sem trocar a revisão), e remoção com a condição de `usage` zero (`409 card_type_in_use`): ganha a regra do painel (`removeCardType` recusa o tipo em uso, contando arquivados) garantida na hora, sem contar cartões, como `cardCount`; perde a exceção na lista do ADR 0037. 2) remover sempre e o cartão cair no tipo padrão (o painel já mostra o tipo que sumiu como "Cartão"): ganha nenhuma contagem; perde a regra do painel e deixa valores órfãos. 3) tipo inativo em vez de removido: ganha o histórico do tipo; perde porque cria um estado que o painel não tem.
- **Escolhida**: 1 (recomendada).
- **Por quê**: mesmo padrão do `cardCount` do quadro (README do `board`, Dados: `ADD` sem tocar na revisão) e da `occupancy` da coluna; a disputa entre remover o tipo e um cartão entrar nele termina numa transação só (a do cartão recusa pelo tipo ausente e lê de novo: `400`; a da remoção recusa pela contagem: `412`).

### 01.15: Valor inicial (`default`)

- **Opções**: 1) o `board` confere que o `default` serve ao campo e não o grava sozinho; a tela o usa como valor inicial: ganha o JSON Schema como ele é (o `default` é anotação, e o `networknt` não o aplica) e nenhum valor que a pessoa não viu; perde o preenchimento automático fora da tela. 2) o `board` grava o `default` nos campos sem valor ao trocar o tipo: perde porque grava o que ninguém escolheu e esconde o obrigatório não preenchido.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o ADR 0035 define o `default` como "o valor inicial" do campo na tela; o ADR passou a dizer isso de forma explícita.

### 01.15: Valores de campos que o tipo não tem mais

- **Opções**: 1) mantidos no cartão até a próxima gravação dos campos, quando saem (o fato lista os nomes que saíram): ganha nenhuma migração ao mudar o esquema e nenhum valor perdido sem uma gravação; perde valores velhos visíveis na leitura até lá. 2) recusar a gravação até a pessoa tirar cada valor velho com `null`: perde porque o formulário não mostra o campo que o tipo não tem. 3) varrer os cartões ao mudar o esquema: perde com uma escrita em lote fora da transação do comando.
- **Escolhida**: 1 (recomendada).
- **Por quê**: a conferência do ADR 0035 acontece "em todo comando que altera os valores"; a poda acontece nesse comando, dentro da mesma transação.

### 01.15: Limites do recorte e dos valores

- **Opções**: 1) nome de campo `[A-Za-z][A-Za-z0-9_]{0,39}`, até 30 campos, rótulo até 80, lista de 1 a 50 opções de até 80, texto até 1.000 caracteres e nunca vazio: ganha o item do cartão longe dos 400 KB do DynamoDB e nomes seguros como chave; perde os casos fora desses números. 2) sem limites: perde o teto do item e da transação. 3) limites só no painel: perde porque a regra é do backend (ADR 0035).
- **Escolhida**: 1 (recomendada).
- **Por quê**: os limites seguem os do serviço (nome do quadro e da coluna até 80, título até 200, descrição até 10.000) e o teto de 400 KB por item (README do `board`, Dados); o texto vazio é recusado no esquema de conferência (`minLength` 1), e o valor sai com `null`.

### 01.15: Mensagens das recusas dos valores

- **Opções**: 1) mensagens do `board`, em PT-BR, pelo rótulo do campo e pela palavra-chave recusada: ganha texto para a tela ("O campo Valor recebe um número.") e independência do idioma da biblioteca; perde a manutenção das mensagens. 2) as da biblioteca (`jsv-messages_pt`): ganha nenhum texto próprio; perde porque citam o caminho JSON e as palavras-chave, e não o rótulo.
- **Escolhida**: 1 (recomendada).
- **Por quê**: a rule `error-handling` pede mensagem amigável e nenhum detalhe interno na resposta; o mapeamento fica no adaptador, que conhece os campos.

### 01.15: O corpo do `422` com os campos recusados

- **Opções**: 1) acréscimo na lib `rest-errors`: `ErrorReplies.reply` com `fields` e `ErrorResponse.of` com `fields`, usados pelo `ErrorMapper` do `board`: ganha o corpo montado num lugar só (ADR 0034) e o mesmo `fields` do `invalid_input`; perde uma mudança na lib compartilhada (aditiva, sem efeito no `access` e no `run`). 2) o `ErrorMapper` do `board` monta o corpo com os records públicos da lib: ganha nenhuma mudança na lib; perde o "a lib monta o corpo" do ADR 0034.
- **Escolhida**: 1 (recomendada).
- **Por quê**: ADR 0034 e `AGENTS.md` de `apps/backend` dão à lib a montagem do corpo; o `AGENTS.md` passou a citar `fields` também no `422` do esquema de um recurso, e o ADR 0034, a resposta pública com `fields`. Teste novo na lib (cobertura de 100%).

### 01.15: Fatos novos

- **Opções**: 1) `card.type-changed.v1` (já no catálogo), `card.type-cleared.v1` e `card.fields-changed.v1` com os nomes dos campos mudados, sem os valores; e um agregado novo, `card-type.added|renamed|recolored|fields-defined|removed.v1`, com os campos pelos nomes: ganha a forma `<agregado>.<fato>.v<n>` e fatos sem dado que a tela não precisa; perde o valor do campo no histórico. 2) os valores no fato: ganha o histórico com o valor; perde porque grava duas vezes o conteúdo do cartão (outbox e histórico), como a descrição, que o fato também não leva.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o ADR 0037 manda o catálogo crescer com os comandos, sempre nessa forma, e o `CardDescriptionChanged` já não leva o texto; a tabela do ADR 0037 ganhou a linha "Tipo de cartão" e os dois fatos de cartão. Fatos de tipo de cartão não têm histórico, como os de quadro e coluna.

### 01.15: `TransactionConflict` como disputa

- **Opções**: 1) no `CommandRecords`, o ponto único de toda transação de comando: cancelamento com `TransactionConflict` em qualquer item vira `precondition_failed`, o sinal que o `WriteAttempts` já usa para ler de novo e tentar outra vez, depois de conferir se o recibo foi o recusado: ganha todos os comandos de uma vez, inclusive o recibo disputado pela mesma chave em curso; perde a mensagem de `412` ("Outro pedido mudava os mesmos dados") nos comandos sem nova tentativa (`PATCH` e `DELETE` com `If-Match`, criações). 2) em cada adaptador, no `BoardTable.refusedAt`: ganha a recusa por item; perde porque o recibo disputado continuaria virando `500`. 3) uma nova tentativa própria no adaptador: perde porque duplica o `WriteAttempts`.
- **Escolhida**: 1 (recomendada).
- **Por quê**: a referência da `TransactionCanceledException` da AWS (motivos de cancelamento) lista o código `TransactionConflict` para outra transação em curso no mesmo item; o `CancellationReason.code()` do SDK v2 devolve esse texto. Os quatro testes que usavam `TransactionConflict` como "outro motivo" (`keepsACancellationForAnotherReason` nos adaptadores) passaram a usar `ThrottlingError`, porque o comportamento pedido mudou; testes novos cobrem a disputa no agregado, no recibo e no movimento. ADR 0037 ("Disputa medida") e README do `board` (Dados, Revisão) atualizados.

### 01.15: Nome único do tipo no quadro

- **Opções**: 1) conferido sobre o catálogo lido, sem guarda na gravação, com a corrida de dois pedidos simultâneos aceita e anotada no `BoardCardTypes`: ganha nenhum item a mais; perde a garantia na corrida. 2) item-guarda do nome, como o do quadro: ganha a garantia; perde um item e uma condição a mais em criar, renomear e remover tipo.
- **Escolhida**: 1 (recomendada).
- **Por quê**: mesmo critério aprovado pelo mantenedor no 01.11 para as regras de várias colunas; o item-guarda do quadro existe porque o índice do workspace só se atualiza depois da escrita, e o catálogo é lido com leitura forte na partição do quadro.

### 01.15: Formato do esquema e dos valores no item

- **Opções**: 1) texto JSON (`fieldsSchema` no tipo e `fields` no cartão), lido com `BigDecimal`: ganha a ordem dos campos do esquema (a da tela) e o número decimal sem passar por `double`; perde a consulta por atributo dentro deles (ninguém consulta). 2) mapa do DynamoDB: ganha a leitura atributo por atributo no console; perde a ordem dos campos e pede conversor próprio no cliente enhanced.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o recorte não tem palavra-chave de ordem, e a ordem das `properties` é a da tela (RJSF e JSON Forms, na P53, seguem a ordem do objeto).

### 01.15: O JSON livre no contrato

- **Opções**: 1) `JsonNode` nos corpos e `mp.openapi.schema` mapeando-o para o esquema `JsonObject` (objeto livre) no OpenAPI: ganha a recusa com o corpo comum (`400 invalid_input`) de `fields` que não é objeto e um contrato limpo; perde uma linha de configuração. 2) `Map<String, Object>`: ganha o contrato sem configuração; perde porque o Jackson recusaria o não objeto antes do serviço, com a resposta do Quarkus fora do corpo comum.
- **Escolhida**: 1 (recomendada).
- **Por quê**: sem o mapeamento, o SmallRye descrevia o `JsonNode` como bean (`valueNode`, `array`...), o que o e2e do 01.29 conferiria contra o OpenAPI; a configuração do MicroProfile OpenAPI troca o esquema da classe em todo o contrato.

### 01.16: Onde mora o catálogo de etiquetas do quadro

- **Opções**: 1) no agregado Quadro, como o atributo `labels` do item `BOARD`, em texto JSON, com a revisão do quadro: ganha o desenho de dados do 01.3 (o item `BOARD` já guardava "etiquetas"), a leitura do quadro sem item a mais e a exclusão do quadro sem ação a mais na transação de 100; perde porque mudar uma etiqueta troca a revisão do quadro (um `PATCH` do nome com revisão velha recebe `412`). 2) agregado próprio, num item `LABEL#<id>` da partição do quadro, com revisão própria, como o tipo de cartão: ganha a revisão separada; perde uma porta, um item por etiqueta e mais ações na exclusão do quadro, sem a razão que o tipo tinha (contagem de uso e campos).
- **Escolhida**: 1 (recomendada).
- **Por quê**: o README do `board` (Dados, desde o 01.3) põe as etiquetas no item `BOARD`; o painel guarda o catálogo no quadro (`Board.labels` em `board.ts`); o tipo de cartão virou agregado no 01.15 pela contagem `usage` e pelos campos, que a etiqueta não tem; o teto de 50 etiquetas de até 80 caracteres deixa o item longe dos 400 KB.

### 01.16: Rotas do catálogo de etiquetas

- **Opções**: 1) `POST .../boards/{boardId}/labels` (nome e cor; `201` com a etiqueta e a revisão nova do quadro em `revision` e no `ETag`), `PATCH .../labels/{labelId}` (nome e cor, com `If-Match` do quadro) e `DELETE .../labels/{labelId}` (com `If-Match` do quadro; `204` com a revisão nova no `ETag`), e o catálogo na leitura do quadro: ganha o modelo do ADR 0037 (nome e cor são texto, como no tipo de cartão), a revisão para a próxima mudança sem reler o quadro e a repetição da chave desenhada do recibo (a criação acha a etiqueta pelo nome pedido, único no catálogo, e responde `201`); perde a rota de lista própria. 2) os comandos devolvem o quadro inteiro: ganha a repetição trivial; perde porque quem cria não recebe o id da etiqueta nova. 3) `If-Match` opcional no `PATCH` e no `DELETE`: perde a regra do ADR 0037 (obrigatório no `PATCH` e no `DELETE` do recurso).
- **Escolhida**: 1 (recomendada).
- **Por quê**: o painel cria, renomeia, troca a cor e remove etiquetas (`createLabel`, `updateLabel`, `removeLabel` em `labels.ts`) e precisa do id da criada para pô-la no cartão; o teste de recurso achou o `200` na repetição da criação, porque o recibo guarda o desfecho da gravação do quadro, e a repetição passou a responder `201`.

### 01.16: Etiqueta removida do catálogo e os cartões que a tinham

- **Opções**: 1) o cartão continua com o id; a leitura do cartão mostra só as etiquetas que o catálogo ainda tem (`Card.labelsIn`, no `CardView`), e a próxima mudança das etiquetas do cartão poda as que saíram: ganha a remoção numa transação só, sem varrer cartões, e o mesmo efeito visível do painel; perde ids velhos no item até a próxima gravação e nenhum fato de cartão para a etiqueta que sumiu. 2) varrer os cartões do quadro e tirar a etiqueta de cada um: ganha o histórico de cada cartão, como o painel; perde porque é uma escrita em lote fora da transação do comando, sem teto. 3) recusar a etiqueta em uso, com contagem: ganha a consistência; perde a regra do painel, que remove de todos os cartões, e põe uma exceção nova na lista do ADR 0037.
- **Escolhida**: 1 (recomendada).
- **Por quê**: mesmo critério dos valores de campos que o tipo não tem mais (relatório, 01.15); o `removeLabel` do painel tira a etiqueta de todos os cartões, inclusive os arquivados, e a leitura filtrada entrega o mesmo resultado; o fato `board.label-removed.v1` registra a remoção.

### 01.16: Comandos das etiquetas do cartão

- **Opções**: 1) `PUT` e `DELETE {ws}/cards/{cardId}/labels/{labelId}`, uma etiqueta por comando, `If-Match` opcional e nova tentativa: ganha a intenção do painel (`toggleCardLabel` põe ou tira uma) sem perder a etiqueta que outra pessoa pôs ao mesmo tempo, como as relações do plano (`PUT` e `DELETE .../relations/{otherCardId}`); perde um pedido por etiqueta. 2) `PUT .../labels` com a lista inteira: perde porque, sem `If-Match`, a lista trocada apaga em silêncio a etiqueta de outra pessoa. 3) `labelIds` no `PATCH` do cartão: perde porque etiqueta não é texto descritivo (ADR 0037).
- **Escolhida**: 1 (recomendada).
- **Por quê**: o ADR 0037 manda política por rota de comando, com `PUT` e `DELETE` no sub-recurso; a etiqueta que não é do catálogo do quadro responde `400`, como o tipo que não é do quadro (01.15); tirar a que o cartão não mostra responde `200` sem gravar.

### 01.16: O que o fato das etiquetas do cartão leva

- **Opções**: 1) `card.labels-changed.v1` com `added` e `removed`, cada um com o id e o nome da etiqueta naquele instante: ganha o histórico do painel, que registra os nomes (`labelChange` em `activity-changes.ts`), mesmo depois de a etiqueta ser renomeada ou removida; perde o nome gravado duas vezes. 2) só os ids, como o `card.type-changed.v1`: perde o nome da etiqueta removida, que a remoção do catálogo apaga.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o catálogo de etiquetas se apaga com etiqueta em uso, ao contrário do de tipos (`card_type_in_use`); o histórico do 01.21 lê o corpo do fato.

### 01.16: Rotas e fatos do prazo

- **Opções**: 1) `PUT {ws}/cards/{cardId}/due` com `date` (`card.due-changed.v1`), `DELETE .../due` (`card.due-cleared.v1`, fato novo) e `POST .../due/complete` e `.../due/reopen` (`card.due-completed.v1` e `card.due-reopened.v1`), comandos com `If-Match` opcional; cumprir o prazo de cartão sem prazo responde `409 conflict`, e trocar a data mantém a marca de cumprido: ganha a convenção do ADR 0037 (política com valor por `PUT`/`DELETE`, ação por `POST`, como `lock`/`unlock`) e o comportamento do painel (`setDueDate`, `setDueDone`); perde um fato a mais no catálogo. 2) `CardDueChanged` com data nula para tirar o prazo: ganha um fato a menos; perde a forma do 01.15, que nomeou `CardTypeCleared` para o mesmo caso. 3) `dueDate` e `dueDone` no `PATCH`: perde porque prazo não é texto descritivo.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o catálogo do ADR 0037 já tinha `CardDueChanged`, `CardDueCompleted` e `CardDueReopened`; a data é `AAAA-MM-DD` que existe no calendário (`isDateOnly` do painel; `CardDue.dateOf` com `LocalDate.parse`, de resolução estrita), e fora disso responde `400`.

### 01.16: Onde mora o checklist

- **Opções**: 1) no item do cartão, em texto JSON, com até 100 itens de até 200 caracteres: ganha a leitura do cartão com o checklist, como o painel, e o desenho do 01.3 (o item `CARD` já guardava o checklist); perde porque cada marcação regrava o cartão e troca a revisão dele. 2) cada item num item `CHECK#` da partição do cartão: ganha a revisão por item; perde a leitura do cartão numa consulta só e põe a contagem de progresso fora do cartão.
- **Escolhida**: 1 (recomendada).
- **Por quê**: README do `board` (Dados); o teto do texto é o do título do cartão, porque o item pode virar cartão filho (`checklist-convert.ts`, 01.18); 100 itens de 200 caracteres somam cerca de 25 KB, longe dos 400 KB.

### 01.16: Comandos e fato do checklist

- **Opções**: 1) `POST {ws}/cards/{cardId}/checklist` (texto; o item entra no fim, não feito), `POST .../checklist/{itemId}/check` e `.../uncheck` e `DELETE .../checklist/{itemId}`, todos respondendo `200` com o cartão, e o fato `card.checklist-changed.v1` com o progresso (`done` e `total`): ganha intenções explícitas, que repetem sem efeito, e o registro do painel (`checklistChange`, com o progresso); perde o texto do item no fato. 2) um comando que alterna o item, como o `toggleChecklistItem` do painel: perde porque dois pedidos juntos se anulam. 3) um fato por intenção (item acrescentado, marcado, desmarcado, removido): perde a forma do catálogo, que já tinha `CardChecklistChanged`.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o ADR 0037 nomeia `CardChecklistChanged` a partir do histórico do painel; o id do item é gerado uma vez por pedido e se mantém nas novas tentativas; o item que o checklist não tem responde `404`, e o checklist cheio, `409 conflict`.

### 01.16: Onde moram os comentários

- **Opções**: 1) agregado próprio, num item `COMMENT#<criadoEm>#<commentId>` da partição do cartão, com revisão interna: ganha o desenho do 01.3, comentários sem limite que não pesam no item do cartão nem disputam a gravação dele, e a lista paginada na ordem do tempo pela chave; perde a leitura do cartão com os comentários (outra rota). 2) dentro do item do cartão: ganha uma leitura só; perde o teto de 400 KB (2.000 caracteres por comentário) e faz cada comentário trocar a revisão do cartão.
- **Escolhida**: 1 (recomendada).
- **Por quê**: README do `board` (Dados: "o que cresce sem limite (filhos, relações, comentários, anexos e atividade) fica em itens separados"); a gravação é uma transação de um agregado, sem exceção nova no ADR 0037.

### 01.16: Fato do comentário e histórico

- **Opções**: 1) `comment.added.v1` e `comment.removed.v1`, do agregado Comentário, na outbox, sem item de histórico e sem o texto: ganha a regra do ADR 0037 (todo comando que muda algo grava o fato) e o histórico igual ao do painel, que não registra comentário; perde o comentário na linha do tempo do cartão. 2) fato de cartão, com histórico: perde porque o histórico do painel não tem comentário e o comentário já é um registro com autor e instante. 3) sem fato: perde a regra do ADR 0037.
- **Escolhida**: 1 (recomendada).
- **Por quê**: inventário do plano (01.2) e `activity-changes.ts`; o `CommandRecords` só grava histórico para fato de cartão, e o fato não leva o texto, como a descrição (`CardDescriptionChanged`). ADR 0037 atualizado (catálogo e histórico).

### 01.16: Quem remove o comentário

- **Opções**: 1) só quem o escreveu, com `boards:update`; outra pessoa recebe `403`: ganha o texto de uma pessoa protegido de outra e é o ponto de partida mais fácil de afrouxar depois; perde a moderação, que nenhuma permissão do catálogo do `access` cobre hoje. 2) qualquer pessoa com `boards:update`, como o painel: ganha a paridade; perde porque o painel não tinha identidade (o autor era um nome livre) e qualquer um apagaria a palavra do outro.
- **Escolhida**: 1 (recomendada).
- **Por quê**: com o autor pelo ID interno (ADR 0033) a regra passa a ser possível; liberar a moderação depois é aditivo, e restringir depois quebraria quem já usa. O comentário não se edita, como no painel (`comments.ts` só acrescenta e remove), e por isso não tem `If-Match`.

### 01.16: Como achar o comentário pelo id

- **Opções**: 1) a remoção lê a faixa `COMMENT#` da partição do cartão com um filtro pelo id: ganha a chave ordenada pelo tempo, que dá a lista em ordem, e nenhum item ou índice a mais; perde porque a leitura cresce com os comentários do cartão (uma página de 1 MB cobre centenas). 2) id do comentário ordenável no tempo e chave `COMMENT#<id>`: ganha o acesso direto; perde porque pede um gerador de id próprio (o JDK 21 não tem UUID v7). 3) id público composto do instante e do UUID: perde o id opaco.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o desenho do 01.3 já fixava `COMMENT#<criadoEm>#<commentId>`; a busca só serve à remoção, rara, e o teste no Floci confirma a consulta com filtro e a remoção condicional (`attribute_exists`).

### 01.16: Limites de etiquetas e comentários

- **Opções**: 1) etiqueta com nome de até 80 caracteres, único no catálogo sem contar maiúsculas e acentos, até 50 por quadro; comentário de até 2.000 caracteres, recusado acima disso com `400`: ganha os mesmos tetos dos outros nomes do serviço, o do painel para o comentário (`MAX_COMMENT_LENGTH`) e o item do quadro pequeno; perde o corte automático do painel. 2) cortar o comentário longo, como o painel: perde porque o serviço gravaria um texto que a pessoa não mandou.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o nome do quadro, da coluna e do tipo vai até 80 (README do `board`); o painel compara nomes de etiqueta sem maiúsculas e acentos (`nameTaken` em `labels.ts`); a tela do 01.26 limita o campo ao teto.

### 01.16: `descriptionSent` fora do contrato

- **Opções**: 1) `@Schema(hidden = true)` no campo: ganha o contrato limpo sem mudar o Jackson nem o comportamento do `PATCH`; perde uma anotação. 2) `@JsonIgnore`: ganha o mesmo efeito no OpenAPI; perde porque mexe no mapeamento do Jackson sem necessidade. 3) trocar a classe por outra forma de saber se o campo veio: perde porque a classe com setters existe justamente por isso (`WHY:` dela).
- **Escolhida**: 1 (recomendada).
- **Por quê**: o SmallRye OpenAPI listava o campo privado como propriedade; com a anotação, o `openapi.yaml` regenerado não tem mais `descriptionSent`, e os testes do `PATCH` (descrição ausente e com `null`) passam sem mudança.

### 01.16: Teste contra o Floci

- **Opções**: 1) arquivo novo com a tag `floci` (`FlociCardExtrasTest`), que faz pelo HTTP o caminho inteiro (catálogo, etiquetas do cartão, prazo, checklist, comentários e a paginação deles) na tabela do Floci: ganha a conferência das expressões que o DynamoDB valida de verdade e que o cliente simulado não confere (a atualização com dois `REMOVE`, a lista e o booleano no item, a consulta com filtro e a remoção condicional); perde mais um arquivo no `flociTest`. 2) só os testes com o cliente simulado: perde essa conferência. 3) cenários novos no `FlociConcurrencyTest`: perde o foco daquele arquivo, que mede disputa.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o pedido manda rodar o `flociTest` quando a persistência muda de forma relevante; a rule `services-java` põe o teste de integração com o Floci num arquivo próprio com a tag `floci`.

### 01.17: Onde moram os dados do anexo

- **Opções**: 1) item `ATTACHMENT#<attachmentId>` na partição do cartão, com a contagem no item do cartão: ganha o desenho do 01.3 (README do `board`, "Dados"), o item do cartão pequeno e a busca direta pelo id; perde uma rota a mais para listar. 2) lista em texto JSON dentro do item do cartão, como o checklist: ganha a leitura do cartão já com os anexos e o `CardPolicy` sem adaptador novo; perde o desenho aprovado e soma até cerca de 150 KB ao item de 400 KB (50 links de 2.000 caracteres). 3) agregado próprio, como o comentário: perde porque o ADR 0037 põe `AttachmentAdded` e `AttachmentRemoved` no agregado Cartão, com histórico.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o 01.3 já fixava o item `ATTACHMENT` na partição do cartão; o catálogo do ADR 0037 e o ADR 0036 ("o envio entra no histórico do cartão") pedem fato de cartão, e o item separado mantém o cartão longe do teto de 400 KB do DynamoDB.

### 01.17: A contagem de anexos e a revisão do cartão

- **Opções**: 1) o cartão guarda `attachments`, e anexar ou tirar grava o cartão inteiro com a condição da revisão e a revisão seguinte, junto do item: ganha a contagem na face do cartão (o painel mostra o clipe com o número em `kanban-card-meta.tsx`), o teto conferido na transação e o `aggregateVersion` do fato igual à revisão nova do cartão; perde a disputa com as outras escritas do cartão (nova tentativa). 2) `ADD` na contagem sem mudar a revisão, como o `cardCount` do quadro: perde porque a gravação do cartão escreve o item inteiro (`DynamoCards.save`) e apagaria uma soma feita no meio. 3) sem contagem: perde a face do cartão (uma consulta por cartão na lista) e o teto atômico.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o anexo é parte do agregado Cartão (ADR 0037), e a revisão é o que o envelope da outbox usa para ordenar os fatos (ADR 0032); a transação continua sendo de um agregado (cartão e o item dele), sem exceção nova no ADR 0037.

### 01.17: Teto de anexos por cartão

- **Opções**: 1) 50 anexos, `409 conflict` no seguinte: ganha a lista numa página só, o mesmo teto das etiquetas do quadro e um limite ao bucket por cartão (25 MB); perde a liberdade do painel, que não tinha teto. 2) sem teto: perde a lista sem página e o limite de abuso. 3) 100, como o checklist: dobra a lista e o volume por cartão sem uso que o peça.
- **Escolhida**: 1 (recomendada).
- **Por quê**: 50 × cerca de 600 bytes por item cabe com folga numa página de 1 MB da consulta; subir o teto depois é aditivo, baixar quebraria cartões que já passaram dele.

### 01.17: Link como anexo

- **Opções**: 1) o anexo é um arquivo ou um link `http` ou `https`, como no painel (`isWebLink` em `attachments.ts`, `attachment-link-form.tsx`): ganha a paridade, que a retirada do 01.28 exige; perde um caso de uso e uma rota a mais. 2) só arquivos: perde uma função que o quadro tem hoje, o que o ADR 0036 recusou ao descartar "deixar os anexos fora".
- **Escolhida**: 1 (recomendada).
- **Por quê**: o inventário do 01.2 leva `attachments.ts` inteiro ao backend; o serviço nunca busca o endereço do link, então não há SSRF, e o esquema `http` ou `https` barra `javascript:` na tela.

### 01.17: Formato do envio do arquivo

- **Opções**: 1) JSON com `name`, `mediaType` e `content` em base64: ganha o mesmo caminho das outras rotas (o `BodyCapture`, o hash da `Idempotency-Key` sobre o corpo inteiro, o Jackson e o repasse JSON do BFF) e o que o painel já produz (URL `data:` em base64); perde cerca de 33% de tamanho (683 KB no teto, bem abaixo dos 5 MiB do repasse). 2) corpo binário com o nome no endereço ou num cabeçalho: ganha o tamanho; perde o nome fora do hash da chave (`IncomingRequest` cobre método, caminho sem consulta e corpo), e o mesmo arquivo com outro nome repetiria a resposta do primeiro. 3) `multipart/form-data`: perde porque o limite (boundary) muda a cada tentativa do navegador, e a repetição legítima viraria `409 idempotency_key_reused`.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o ADR 0032 confere a repetição pelo hash do corpo; o teto de 500 KB do ADR 0036 cabe no JSON, e a Lambda do `board` recebe texto, sem a conversão de corpo binário do API Gateway.

### 01.17: Rotas dos anexos

- **Opções**: 1) `GET` e `POST {ws}/cards/{cardId}/attachments` (lista e arquivo), `POST .../attachments/links`, `DELETE .../attachments/{attachmentId}` e `GET .../attachments/{attachmentId}/content`: ganha a rota do arquivo como o plano previa (tabela do Escopo, com o `413`), uma intenção por rota e o download como recurso próprio, que a tela usa num link; perde a simetria entre arquivo e link. 2) `.../attachments/files` e `.../attachments/links`: ganha a simetria; perde a rota prevista no plano. 3) uma rota com corpo de arquivo ou link: perde porque volta a ser um saco de campos (ADR 0037).
- **Escolhida**: 1 (recomendada).
- **Por quê**: o ADR 0037 pede rota com o nome da intenção; anexar responde `201` com o anexo, como o comentário, e tirar responde `204`; o `If-Match` é opcional, como nos comandos de política.

### 01.17: Como o arquivo sai no download

- **Opções**: 1) sempre `application/octet-stream`, com `Content-Disposition: attachment` e o nome (RFC 6266 e 8187), `X-Content-Type-Options: nosniff` e `Cache-Control: no-store`: ganha que nenhum arquivo enviado abre na origem do painel (HTML ou SVG viraria XSS armazenado), que nenhum cache guarda o que a permissão deixou de autorizar e que a Lambda devolve os bytes em base64; perde a pré-visualização direta na tela. 2) o tipo declarado, com `attachment`: perde porque o `LambdaHttpHandler` do Quarkus 3.40.1.2 manda como texto UTF-8 todo tipo `text/*`, `json`, `xml` e `yaml` (conferido no bytecode, método `isText`), o que corromperia um `.txt` ou `.csv` em Latin-1 e um SVG. 3) JSON com o base64: perde o download nativo do navegador.
- **Escolhida**: 1 (recomendada).
- **Por quê**: segurança (rule `security`, ADR 0036: permissão a cada leitura) e a medida do comportamento da Lambda; o tipo declarado continua no anexo (`mediaType`) para a tela mostrar. O Quarkus normaliza `private, no-store` para `no-store`, que já impede guardar a resposta.

### 01.17: Consistência entre o objeto no S3 e o item no DynamoDB

- **Opções**: 1) objeto antes e item depois, com o objeto apagado quando a transação falha ou quando outro pedido com a mesma chave respondeu antes; ao tirar, item antes e objeto depois: ganha que todo item aponta para um objeto que existe e que o caso raro (queda entre as gravações, S3 fora do ar ao apagar) só deixa um objeto que nenhuma leitura alcança; perde a limpeza automática desse objeto. 2) item `pending` antes, objeto, item `ready` depois: perde porque o histórico e a outbox nasceriam antes do arquivo, as leituras teriam de filtrar o pendente e sobraria item a limpar. 3) objeto num prefixo `pending/` com expiração por ciclo de vida e cópia depois: perde porque a cópia ou a troca de etiqueta que falha apagaria o arquivo de um anexo gravado.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o S3 não entra na `TransactWriteItems` (ADR 0032); a regra é "o item nunca aponta para o que não existe", e a sobra é custo, registrado no log (`attachment_file_not_discarded`) e coberto pelo gatilho do ADR 0036 (varredura ou remoção pelo consumidor do stream do 01.18b). Antes do envio, o caso de uso confere permissão, cartão, revisão e teto, para não gravar arquivo que a transação recusaria.

### 01.17: Chave do objeto no bucket

- **Opções**: 1) `<workspaceId>/<cardId>/<attachmentId>`, derivada dos ids pelo adaptador, sem guardar no item: ganha a chave começando pelo workspace, como toda chave do serviço (ADR 0033), e nenhuma informação duplicada; perde a troca do esquema de chave sem migração. 2) chave guardada no item: ganha a troca do esquema; perde um campo de armazenamento no domínio ou no item que só repete os ids.
- **Escolhida**: 1 (recomendada).
- **Por quê**: a porta `AttachmentFiles` endereça o arquivo pelo anexo, e só o adaptador conhece o bucket; o ADR 0036 e o README do `board` foram atualizados ("a chave sai dos ids").

### 01.17: Onde mora o adaptador do S3

- **Opções**: 1) `adapters/out/persistence`, ao lado dos adaptadores do DynamoDB: ganha a lista de pacotes da rule `services-java` sem pasta nova (o S3 é persistência de dado); perde a separação visual entre tabela e arquivo. 2) pacote novo `adapters/out/storage`: perde porque a rule manda levar ao mantenedor pasta fora da lista.
- **Escolhida**: 1 (recomendada).
- **Por quê**: rule `services-java` ("Não crie pasta fora desta lista"); a linha do pacote passou a dizer "adaptadores das portas de dados (DynamoDB e S3)".

### 01.17: Cliente do S3

- **Opções**: 1) `io.quarkiverse.amazonservices:quarkus-amazon-s3` 3.22.1, do BOM `quarkus-amazon-services-bom` 3.40.1.2 que o build já importa, com o `S3AsyncClient` e o cliente netty: ganha a mesma família, configuração e cliente do DynamoDB (`quarkus.s3.*`, prazos, `devservices` desligado) e nenhuma versão nova a manter; perde cerca de 9 artefatos a mais no lock (o SDK `s3` 2.54.13, `arns`, os protocolos XML e Query). 2) o `software.amazon.awssdk:s3` direto, montado à mão: perde a configuração e o bean do Quarkus. 3) o cliente síncrono: perde o modelo reativo (rule `services-java`, ADR 0022).
- **Escolhida**: 1 (recomendada).
- **Por quê**: a dependência está no BOM conferido no cache do Gradle (`quarkus-amazon-services-bom-3.40.1.2.pom`, linha do `quarkus-amazon-s3` 3.22.1); as chaves de configuração foram conferidas no `quarkus-config-model.json` do jar (`path-style-access`, `api-call-timeout`, `devservices.enabled`); o Floci 2.6.0 aceitou o envio com as somas de verificação novas do SDK.

### 01.17: Endereço do bucket por caminho

- **Opções**: 1) `quarkus.s3.path-style-access` pela variável `BOARD_S3_PATH_STYLE`, ligada só no stage `local` do `serverless.yml` e no perfil do teste no Floci: ganha o endereço que o emulador entende sem DNS curinga e o padrão da AWS (bucket no nome do host) fora dele; perde uma variável. 2) sempre por caminho: perde o padrão que a AWS recomenda. 3) sempre no nome do host: perde o Floci, que precisaria resolver `<bucket>.localhost`.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o env `platform` do Terraform já usa `s3_use_path_style` contra o Floci, e o `data` passou a usar também; a escolha é configuração, sem código.

### 01.17: Proteções do bucket (módulo `s3-bucket`)

- **Opções**: 1) bucket com acesso público bloqueado, `BucketOwnerEnforced`, SSE-S3, versionamento (30 dias para a versão antiga), política que só aceita HTTPS e registro de acesso num bucket `-logs` com as mesmas proteções e 90 dias: ganha a nota A de segurança do Sonar (o `terraform:S6258` é vulnerabilidade para bucket sem registro, conferido com `show_rule`) e o mesmo desenho dos buckets de log do módulo `alb` (ADR 0014), já aceito pelo Floci; perde um bucket a mais. 2) só o bucket com bloqueio e cifragem: perde a nota A (S6258) e a recuperação do objeto apagado. 3) registrar no bucket de registro do `alb` (L1): perde porque a política dele só aceita o bucket do ALB, e mudá-la faria L1 conhecer um recurso de L2.
- **Escolhida**: 1 (recomendada).
- **Por quê**: ADR 0015 (notas A, sem aceitar achado), ADR 0014 e ADR 0009 (dependência só para camadas de número menor); a busca no Sonar não mostra achado de segurança aberto no módulo `alb` com o mesmo desenho; o `apply` e o AWS CLI conferiram as configurações no Floci.

### 01.17: Proteção contra exclusão do bucket

- **Opções**: 1) `force_destroy` desligado por padrão, com o S3 recusando apagar bucket com objetos, e ligado só no Floci: ganha o mesmo critério do módulo `dynamodb-table` (proteção da própria API, desligável por variável) e o `destroy` do ambiente descartável; perde o bloqueio no próprio plano do Terraform. 2) `prevent_destroy` literal: perde o `infra-local-data:destroy`, porque o `lifecycle` não aceita variável. 3) nenhuma proteção: perde o dado que sobrevive ao código (ADR 0004).
- **Escolhida**: 1 (recomendada).
- **Por quê**: o `WHY` e o `NOTE` do `modules/dynamodb-table/main.tf` já registram que o `prevent_destroy` não serve ao ambiente descartável; o ADR 0036 dizia `prevent_destroy` e foi atualizado. A rule `security` e o guia de ordem de implantação ainda dizem `prevent_destroy` em geral, como já acontecia com as tabelas (reportado como achado, sem mudar aqui).

### 01.17: Quem tira o anexo

- **Opções**: 1) qualquer pessoa com `boards:update`, como no painel e nos outros comandos do cartão: ganha a paridade e o mesmo critério do checklist e das etiquetas; perde a proteção do anexo de uma pessoa contra outra. 2) só quem anexou, como o comentário: perde a paridade, sem um texto de autoria a proteger.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o comentário ficou restrito porque é a palavra de alguém (01.16); o anexo é material do cartão. O anexo guarda o autor (`addedBy`), e restringir depois continua possível.

### 01.17: Limites do nome, do tipo e do link

- **Opções**: 1) teto de 512.000 bytes (500 × 1024, o `MAX_ATTACHMENT_BYTES` do painel) depois de decodificar, com `413 attachment_too_large`; nome até 255 caracteres, sem caractere de controle; tipo de mídia `type/subtype` da RFC 6838, sem parâmetros, ou `application/octet-stream` sem tipo; link até 2.000 caracteres, `http` ou `https` com host: ganha o teto igual ao do painel, o nome seguro para o `Content-Disposition` e o tipo que a tela pode mostrar; perde o arquivo de nome com quebra de linha. 2) 500.000 bytes: perde a paridade com o painel. 3) aceitar qualquer tipo declarado: perde a garantia de um valor que não injeta nada no cabeçalho de quem o usar.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o ADR 0036 fixa 500 KB, e o painel mede em 500 × 1024; o `413` é o código do plano (tabela do Escopo); o nome tem o teto comum de nome de arquivo dos sistemas de arquivos.

### 01.17: Fatos e histórico dos anexos

- **Opções**: 1) `card.attachment-added.v1` e `card.attachment-removed.v1`, com o id e o nome do anexo, na outbox e no histórico do cartão: ganha o texto do histórico do painel ("Anexo X adicionado.", `activity-text.ts`) e o catálogo do ADR 0037; perde o tipo e o tamanho no fato. 2) fato com o anexo inteiro: perde porque o fato leva o que o histórico precisa, como a descrição, que não leva o texto.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o `CommandRecords` grava histórico para todo fato de cartão, pelo id do agregado do fato, que é o cartão; o `aggregateVersion` é a revisão nova do cartão.

### 01.17: Permissões da role no bucket

- **Opções**: 1) `s3:PutObject`, `s3:GetObject` e `s3:DeleteObject` só em `${ssm:.../board/attachments-bucket/arn}/*`: ganha o privilégio mínimo da rule `security`, com o ARN do SSM; perde o `404` do S3 para objeto ausente (sem `s3:ListBucket`, a AWS responde `403`), que só aconteceria com um item sem objeto e vira `500` com log. 2) somar `s3:ListBucket` no bucket: perde privilégio mínimo sem uso.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o serviço nunca lista o bucket; o versionamento não pede permissão a mais para apagar (o `DeleteObject` cria o marcador de exclusão).

### 01.17: Teste contra o Floci

- **Opções**: 1) arquivo novo com a tag `floci` (`FlociAttachmentsTest`), que anexa pelo HTTP um arquivo de 300 KB, confere o objeto no bucket do Floci, baixa os mesmos bytes, anexa um link, tira o anexo e confere que o objeto saiu, limpando as versões do bucket ao fim: ganha a prova do "pronto quando" do passo e das chamadas que o cliente simulado não confere (endereço por caminho, somas de verificação, versionamento); perde mais um arquivo no `flociTest`. 2) só o teste com o cliente simulado: perde essa prova.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o passo pede o teste de integração que grava e lê no S3 do Floci; a rule `services-java` põe o teste com o Floci num arquivo próprio com a tag `floci`, e o perfil `FlociProfile` passou a apontar o S3 para o Floci, com o bucket do contrato.

### 01.18: Como o pai conhece os filhos concluídos

- **Opções**: 1) contagem dos filhos no item do pai, mudada na mesma transação que cria o filho, muda o filho de coluna ou troca o pai dele: ganha a barreira `parentWaitsChildren` lida no próprio cartão que se move (já lido com leitura forte e gravado com a condição da revisão, então exata), zero leitura a mais na tela (a contagem vem no item do cartão, na página do `gsi1`) e uma leitura forte a mais (o pai) só quando um filho muda de coluna; perde mais um item na transação (o pai) e põe o pai na lista do ADR 0037. 2) leitura dos filhos no momento do movimento, pelo item `CHILD#` da partição do pai (consulta forte) e um `GetItem` por filho para saber a coluna: ganha nenhum item a mais no movimento do filho; perde N leituras por movimento do pai, e a tela precisaria de uma consulta por cartão da página (N+1, contra o achado 5 do inventário). 3) leitura dos filhos por um índice novo pelo pai: perde uma mudança no Terraform (L2) e a consistência, porque o índice se atualiza depois da escrita, como o `gsi1`, e a barreira deixaria entrar o pai com um filho que acabou de sair.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o README do `board` (Dados) fixa que "nenhuma recusa (WIP, revisão, regras) lê índice; todas leem itens pela chave, com leitura forte", o que tira a opção 3; o ADR 0037 já dizia "pelos contadores de filhos do cartão" na barreira. Custo medido no pior movimento: cartão, duas colunas, até 20 vizinhos, o pai, até 20 bloqueadores conferidos, o recibo e dois fatos com histórico somam 49 ações, abaixo das 100 do DynamoDB. A lista de transações do ADR 0037 ganhou o pai em "Criar cartão" e "Mover cartão" e as linhas da conversão do checklist e da troca do pai.

### 01.18: A contagem dos filhos por coluna, e não "concluídos"

- **Opções**: 1) mapa dos filhos diretos por coluna no pai, com os concluídos tirados da coluna de conclusão do momento da leitura: ganha a contagem certa quando o quadro escolhe, troca ou tira a coluna de conclusão, sem regravar nenhum cartão; perde um mapa no item em vez de dois números. 2) `children` e `childrenDone`, como no desenho da tabela: perde porque escolher outra coluna de conclusão (`ChooseDoneColumn`) deixaria `childrenDone` errado em todos os pais do quadro. 3) só o total, com os concluídos lidos na hora: volta a ler os filhos.
- **Escolhida**: 1 (recomendada).
- **Por quê**: a coluna de conclusão é política mudável do quadro (ADR 0037, `PUT` e `DELETE .../done-column`), e o painel calcula o progresso pela coluna de conclusão atual (`completion.ts`, `childProgress`). O README do `board` (Dados) foi atualizado: `children` é o mapa por id de coluna.

### 01.18: Como o item do pai é gravado com a contagem

- **Opções**: 1) o pai gravado inteiro, com a condição da revisão lida e a revisão seguinte, como a coluna com a ocupação: ganha o mesmo mecanismo das outras escritas do cartão (`DynamoCards` grava o item inteiro) e a barreira exata; perde a disputa com as edições do pai e com irmãos que mudam de coluna ao mesmo tempo (nova tentativa) e o `412` no `PATCH` do pai depois do movimento de um filho. 2) `ADD` na contagem sem trocar a revisão, como `cardCount` e `usage`: perde porque toda gravação do cartão escreve o item inteiro e apagaria uma soma feita no meio (mesmo motivo da decisão "A contagem de anexos e a revisão do cartão", do 01.17), e trocar as gravações do cartão por `UPDATE` mexeria em todas elas. 3) contagem num item à parte na partição do pai, com `ADD`: ganha nenhuma disputa; perde uma leitura a mais por página da lista e por cartão lido e uma condição por coluna na barreira.
- **Escolhida**: 1 (recomendada).
- **Por quê**: a decisão "Contador com `ADD` condicional e o gatilho do ADR 0037", do 01.14, manteve a coluna gravada inteira com a revisão e registrou a disputa medida; o pai segue o mesmo caminho, e o risco novo (pai disputado e `412` no `PATCH`) foi para as consequências do ADR 0037, como o da coluna.

### 01.18: `parentCandidates` no backend

- **Opções**: 1) nenhuma rota: o painel lista os candidatos que já carregou ou que acha pela busca, e o `PUT .../parent` recusa o pai que fecharia o ciclo (`409 conflict`) ou é de outro quadro (`400`): ganha nenhuma rota feita para uma tela e nenhum índice novo; perde que a lista do painel pode oferecer um descendente ainda não carregado, que o backend recusa. 2) `GET {ws}/cards/{id}/parent-candidates`: perde porque excluir os descendentes pede percorrer os filhos (o item `CHILD#` ou um índice novo) e varrer as colunas do quadro, e a rule `services-bff` diz que rota nasce de necessidade do domínio, e não de uma tela.
- **Escolhida**: 1 (recomendada).
- **Por quê**: a busca de cartões já existe por coluna (`ListCards`), o ciclo é recusado na escrita, e a rota pode entrar depois sem mudar o contrato, se a tela do 01.26 mostrar que precisa dela.

### 01.18: Contagem de filhos para a tela

- **Opções**: 1) filhos diretos, com o total e os da coluna de conclusão (`children: {total, done}`) em toda resposta de cartão: ganha o achado 5 do inventário com dado que o cartão já tem; perde o progresso dos netos em diante, que o painel mostra hoje (`aggregateProgress`, com `nested`). 2) também os descendentes: perde porque a contagem teria de subir a cadeia de pais a cada movimento, gravando cada ancestral na mesma transação.
- **Escolhida**: 1 (recomendada).
- **Por quê**: a barreira e a política `parentFollowsChildren` olham só os filhos diretos (`done-guard.ts`, `reactions.ts`); o progresso agregado pode voltar como leitura quando houver o índice dos filhos. A tela do 01.26 passa a mostrar o progresso dos filhos diretos.

### 01.18: Rotas do pai e dos bloqueadores

- **Opções**: 1) `PUT {ws}/cards/{id}/parent` com `{parentId}` e `DELETE .../parent`; `PUT` e `DELETE {ws}/cards/{id}/blockers/{blockerId}`: ganha a regra do ADR 0037 (política com valor é `PUT` e `DELETE` no sub-recurso) e o mesmo formato das etiquetas do cartão; perde nada. 2) `parentId` e `blockedBy` no `PATCH`: perde porque o `PATCH` é só texto descritivo (ADR 0037). 3) `POST` de ações (`nest`, `unnest`, `block`): perde porque são políticas com valor.
- **Escolhida**: 1 (recomendada).
- **Por quê**: as etiquetas do cartão (`PUT` e `DELETE .../labels/{labelId}`, 01.16) são a referência viva; o `If-Match` é opcional, como nos outros comandos. A tabela de rotas do ADR 0037 ganhou as três rotas novas.

### 01.18: Rota e resposta da conversão do item do checklist

- **Opções**: 1) `POST {ws}/cards/{id}/checklist/{itemId}/convert`, que responde `201` com o cartão filho, e o `If-Match` opcional confere a revisão do pai: ganha a ação sem valor como `POST` num verbo (ADR 0037, como `/check`) e a resposta igual à da criação, que o painel já trata; perde que o painel relê o pai para ver o checklist sem o item. 2) responder o pai: perde o filho, que é o recurso novo. 3) `POST {ws}/boards/{b}/cards` com `fromChecklistItem`: perde a intenção no contrato.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o painel converte pelo detalhe do cartão (`convertChecklistItem`), e o filho nasce como na criação (fim da coluna do pai, número seguinte, coluna travada e limite rígido recusam). A repetição da chave responde `201` com o filho guardado no recibo.

### 01.18: Fatos da hierarquia, dos bloqueios e da conversão

- **Opções**: 1) `card.parent-changed.v1` com o pai de antes e o de depois (`CardRef`: id e título, nulos quando não há), `card.blocker-added.v1` e `card.blocker-removed.v1` com o bloqueador (`CardRef`), `card.checklist-item-converted.v1` no pai (item, texto e filho) e, no filho criado sob um pai, `card.created.v1` e `card.parent-changed.v1`: ganha o texto do histórico do painel ("Passou a ser bloqueado por X", o pai de e para, "Item virou cartão"), com o título do momento, e o `card.created.v1` sem campo novo; perde dois fatos na criação de um filho. 2) `parentId` dentro do `card.created.v1`: perde porque o `card.created.v1` é o evento de integração que o `run` vai consumir (ADR 0037), e o campo seria só do histórico. 3) fatos só com ids: perde o título que o histórico mostra, que pode mudar depois, como o nome da etiqueta no `CardLabelsChanged`.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o catálogo do ADR 0037 já tinha `CardParentChanged`, `BlockerAdded`, `BlockerRemoved` e `ChecklistItemConverted`; o ADR passou a dizer que criar o cartão como filho produz também o fato do pai. O bloqueador que não existe mais sai do fato só com o id.

### 01.18: Recusa de ciclo e como as cadeias são lidas

- **Opções**: 1) `409 conflict`, com a cadeia de pais (subindo do pai novo) e a de bloqueadores (em largura, um nível por vez, até 4 leituras em paralelo) lidas antes da escrita, parando no cartão que não existe mais ou já visto: ganha a mensagem do painel ("O cartão X já depende de Y: a dependência fecharia um ciclo"), leitura que termina mesmo com um ciclo gravado antes e nenhum item a mais na transação; perde que dois pedidos simultâneos e cruzados (A sob B e B sob A no mesmo instante) podem gravar um ciclo. 2) também um `ConditionCheck` da revisão de cada ancestral lido: ganha a exatidão; perde nova tentativa a cada edição de qualquer ancestral e um item por nível. 3) `400`: perde porque a recusa depende do estado, e não da forma do pedido.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o ciclo cruzado pede duas pessoas ligando os mesmos dois cartões em sentidos opostos na mesma fração de segundo; a leitura das cadeias para em ciclo, como `ancestorsOf` do painel, então um ciclo gravado não trava nenhum comando, e o pai e o bloqueador continuam sendo do mesmo quadro (`400 invalid_input` para outro quadro e para o próprio cartão, como a etiqueta fora do catálogo). O limite de 4 leituras em paralelo é o do `access` (`ListMyWorkspaces`).

### 01.18: Barreira dos bloqueios e a escrita do movimento

- **Opções**: 1) bloqueadores lidos com leitura forte antes do movimento e conferidos na transação com um `ConditionCheck` da revisão lida, sem gravá-los: ganha a barreira exata (o bloqueador que sai da coluna de conclusão entre a leitura e a escrita cancela a transação, e a nova tentativa recusa com `card_blocked`) e nenhuma gravação nos bloqueadores; perde até 20 ações a mais na transação e nova tentativa quando um bloqueador é editado no mesmo instante. 2) só a leitura: perde a exatidão que a barreira dos filhos tem.
- **Escolhida**: 1 (recomendada).
- **Por quê**: a barreira dos filhos já é exata pela revisão do próprio cartão; a dos bloqueios fica igual. O bloqueador que o movimento já grava (o pai, um vizinho) não entra duas vezes (`CardMove.guardedBy`), porque o DynamoDB recusa duas ações no mesmo item. O `FlociHierarchyTest` mostrou a transação com o `ConditionCheck` aceita pelo Floci 2.6.0.

### 01.18: Teto de bloqueadores por cartão

- **Opções**: 1) 20 bloqueadores (`409 conflict` no seguinte): ganha a transação do movimento abaixo de 50 das 100 ações mesmo no pior caso; perde um limite que o painel não tem. 2) 50, como os anexos: perde porque o movimento com 20 vizinhos, o pai e 50 bloqueadores chega a 79 ações. 3) sem teto: perde o limite de 100 ações por transação.
- **Escolhida**: 1 (recomendada).
- **Por quê**: cada bloqueador vira uma ação da transação do movimento para a coluna de conclusão (decisão da barreira dos bloqueios); o painel não tem teto (`dependencies.ts`), e o número fica no `Card.BLOCKERS_MAX`, que pode subir sem mudar o contrato enquanto a soma das ações couber nas 100.

### 01.18: Herança do filho

- **Opções**: 1) regra no quadro (`Board.inherited`), aplicada ao criar o filho e ao converter o item: o filho nasce com o responsável e as etiquetas do pai que o catálogo ainda tem, sem fato à parte: ganha a regra do painel (`inheritedFromParent`) e a regra no `domain/model`; perde o registro de onde vieram as etiquetas no histórico. 2) fatos de etiqueta e responsável na criação: perde porque o painel só registra a criação.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o ADR 0037 põe a herança "no comando que cria o filho"; a etiqueta que saiu do catálogo não é herdada, como a leitura do cartão não a mostra (`labelsIn`).

### 01.18: O índice dos filhos (`CHILD#`)

- **Opções**: 1) não gravar agora: o item `CHILD#` entra com a capacidade que percorre os descendentes (arquivar, restaurar e copiar com os descendentes): ganha nenhum item sem leitor; perde que a parte seguinte terá de acrescentá-lo nas transações de criação, conversão e troca do pai. 2) gravar já: perde porque nada o lê nesta parte, e a troca do pai precisaria saber o pai de antes no adaptador.
- **Escolhida**: 1 (recomendada).
- **Por quê**: a contagem por coluna atende a barreira e a tela; o desenho do `CHILD#` continua na tabela do README do `board`, que diz que ele ainda não é gravado.

### 01.18: Revisão no envelope com dois agregados com fatos

- **Opções**: 1) `CommandRecords.Written` com a revisão nova de cada outro agregado que tem fatos, pelo id: ganha o `aggregateVersion` certo no fato do pai na conversão do item; perde um mapa a mais no registro. 2) a revisão do cartão novo em todos os fatos: perde a ordem por agregado que o ADR 0032 confere pelo `aggregateVersion`.
- **Escolhida**: 1 (recomendada).
- **Por quê**: é o único comando com fatos de dois agregados; o ADR 0037 passou a dizer que cada fato leva a revisão do próprio agregado.

### 01.18: Teste contra o Floci

- **Opções**: 1) arquivo novo com a tag `floci` (`FlociHierarchyTest`): barreiras com regras ligadas, filho movido que muda a contagem do pai, bloqueador conferido pelo `ConditionCheck`, conversão e troca de pai: ganha a prova das expressões que o cliente simulado não confere (mapa `children`, lista `blockedBy`, `ConditionCheck` com outras ações no mesmo `TransactWriteItems`); perde mais um arquivo no `flociTest`. 2) só os testes com o DynamoDB simulado: perde essa prova.
- **Escolhida**: 1 (recomendada).
- **Por quê**: a transação mudou (o pai e os bloqueadores entram nela), e a rule `services-java` põe o teste com o Floci num arquivo próprio com a tag `floci`.

### 01.18: Como o cartão arquivado é guardado

- **Opções**: 1) o mesmo item `CARD`, com `archivedAt` e `archivedWith` (a raiz do arquivamento), fora do índice da coluna: a raiz entra no arquivo do quadro, no mesmo `gsi1` (`WS#<ws>#BOARD#<boardId>#ARCHIVE`, `<arquivadoEm>#<id>`), e os descendentes ficam fora do índice: ganha o desenho que a tabela do README já tinha ("Cartão arquivado"), nenhuma mudança no Terraform, a lista das colunas sem filtro (o índice já não tem o arquivado) e o cartão que guarda a coluna e a posição de onde saiu; perde que o descendente arquivado só é achado pela raiz. 2) mover o item para uma partição de arquivo: perde a chave estável do cartão (comentários, anexos e histórico ficam na partição dele) e pede duas ações por cartão. 3) uma marca `archived` e o filtro na leitura da coluna: perde porque a página da coluna leria e descartaria arquivados, contra "selecione só o que usa" (rule `performance`).
- **Escolhida**: 1 (recomendada).
- **Por quê**: o README do `board` (Dados) já tinha a linha "Cartão arquivado" no `gsi1`, e o painel guarda o arquivamento por raiz, com os cartões que saíram junto (`archive.ts`, `ArchivedCard` com a coluna de origem). O `cardCount` do quadro continua contando o arquivado (a exclusão do quadro já dizia "contando os arquivados").

### 01.18: O índice dos filhos (`CHILD#`)

- **Opções**: 1) o item `CHILD#<id>` na partição do pai, gravado na mesma transação que liga o filho (criação sob o pai, conversão do checklist, troca do pai e cópia) e apagado na que o solta (troca do pai e restauração com o pai arquivado), lido com `Query` forte: ganha a leitura exata logo depois da escrita, uma ação a mais nas transações que ligam (duas na troca do pai) e nenhuma mudança no Terraform; perde que os filhos criados antes deste passo não estão no índice (só no Floci, sem deploy fora dele). 2) um índice secundário pelo `parentId`: perde a consistência (o índice se atualiza depois da escrita, e um filho recém-criado ficaria fora do arquivamento, vivo sob um pai arquivado) e pede o Terraform (L2). 3) ler as colunas do quadro e filtrar pelo pai: perde porque custa a leitura do quadro inteiro a cada comando de árvore.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o README do `board` (Dados) fixa que nenhuma recusa lê índice e que todas leem itens pela chave, com leitura forte, e o arquivamento que deixasse um filho de fora quebraria a hierarquia do mesmo jeito; o desenho da tabela já tinha o `CHILD#`; a porta `Cards.reparent` passou a receber o pai de antes, que o adaptador precisava para apagar o item. O pior movimento continua em 49 ações (o movimento não liga filho).

### 01.18: Como os descendentes são lidos

- **Opções**: 1) nível por nível: o índice dos filhos de cada cartão do nível e a leitura forte de cada filho, até 4 em paralelo (`CardGraph.existing`), com a contagem de filhos de cada cartão dizendo antes quantos vêm e o cartão sem filhos contados sem índice a ler: ganha a recusa do teto antes de ler a árvore grande, nenhuma consulta para as folhas e o filho que o índice ainda lista sob outro pai descartado; perde uma consulta por cartão com filhos. 2) `BatchGetItem` por nível: perde porque a porta lê cartão por cartão e o lote pede tratar os itens não processados, sem ganho medido para árvores de até 20 cartões.
- **Escolhida**: 1 (recomendada).
- **Por quê**: a contagem por coluna (`ChildCounts`) é exata no cartão das colunas (filhos nas colunas) e no arquivado (os que saíram com ele, porque o arquivamento não a muda); o limite de 4 leituras em paralelo é o mesmo do `CardGraph` e do `access`.

### 01.18: Teto de cartões por transação

- **Opções**: 1) teto fixo no domínio (`CardTree.Reach`): arquivar e restaurar levam até 20 cartões, e copiar, até 10, contando com o cartão escolhido, e o que passa responde `409 conflict` antes de ler a árvore inteira: ganha uma regra que a pessoa entende ("arquive antes uma parte dos descendentes"), testável no núcleo e com folga nas 100 ações; perde árvores maiores numa só operação. 2) contar as ações no adaptador e recusar quando passar de 100: ganha o máximo possível em cada caso; perde porque o limite visto pela pessoa mudaria com as colunas, os tipos e o pai de cada árvore, e o núcleo não saberia dizê-lo. 3) dividir a árvore em várias transações: perde a atomicidade (metade da árvore arquivada numa falha) e a ocupação garantida na hora.
- **Escolhida**: 1 (recomendada).
- **Por quê**: limite de 100 ações por `TransactWriteItems` (ADR 0037). Pior caso calculado: arquivar N cartões = N cartões + até N colunas + o pai + o recibo + 2 por fato (outbox e histórico) = 4N + 2, 82 com 20; restaurar = 4N + 5 (o fato e o índice do pai solto), 85 com 20; copiar = N cópias + N itens do índice + o quadro + até N colunas + o pai + até N tipos + o recibo + 2 fatos por cópia = 8N + 3, 83 com 10. Medido no Floci 2.6.0 (`FlociCardTreeTest`): 63 ações ao arquivar e 63 ao restaurar a árvore de 20 cartões em duas colunas, e 65 ao copiar a de 10 com o pai, todas aceitas; o 21º cartão recusa com `409 conflict`. O teto do painel não existia (`archive.ts`, `card-tree-copy.ts`), e os números ficam no `Reach`, que pode subir sem mudar o contrato enquanto o pior caso couber.

### 01.18: Bloqueador arquivado na barreira `doneWaitsBlockers`

- **Opções**: 1) o bloqueador arquivado não segura o cartão, e a relação continua guardada no cartão bloqueado (volta a valer se o bloqueador for restaurado): ganha a regra do painel na barreira (`done-guard.ts` só conta os cartões das colunas) sem gravar outros cartões no arquivamento; perde a poda do painel (`pruneBlockers` tira o bloqueador arquivado e não o devolve na restauração). 2) podar no arquivamento: perde porque pede um índice de quem cada cartão bloqueia e grava cada bloqueado na transação do arquivamento, com um fato por cartão, contra o teto de ações. 3) o arquivado continua segurando: perde a regra do painel e prende o cartão a um bloqueador que ninguém vê.
- **Escolhida**: 1 (recomendada).
- **Por quê**: a barreira continua exata: o bloqueador arquivado entra no `ConditionCheck` do movimento, e restaurá-lo entre a leitura e a escrita cancela a transação, que lê de novo e recusa. O filho arquivado já saía da contagem do pai, como no painel (`childrenRefusal` só conta as colunas). A divergência da poda fica registrada no README do `board`.

### 01.18: O que o cartão arquivado aceita

- **Opções**: 1) nada muda o cartão arquivado: os comandos dele (edição, movimento, tipo, etiquetas, prazo, checklist, conversão, pai, bloqueadores e anexos) e arquivar de novo respondem `409 conflict`; ele não pode ser pai, bloqueador nem cartão de referência do movimento (`400`); a leitura, os anexos e os comentários continuam: ganha o arquivo como o painel o trata (o cartão sai das colunas e volta igual) num ponto só por caso de uso (`CardLookup.requireLive`) e nas regras do `Card`; perde a edição de um cartão arquivado. 2) aceitar as edições de texto: perde porque o arquivado sairia diferente do que foi arquivado, e o painel não o edita.
- **Escolhida**: 1 (recomendada).
- **Por quê**: `parentCandidates` (`hierarchy.ts`) e os bloqueadores do painel (`dependencies.ts`) só aceitam cartões das colunas; o comentário é agregado próprio (ADR 0037) e não muda o cartão. A recusa é `409 conflict`, como o teto de bloqueadores, sem código novo, porque a tela não oferece a ação no arquivado.

### 01.18: Restauração: onde o cartão volta, o pai e as etiquetas

- **Opções**: 1) só a raiz é restaurada, com os que saíram com ela; cada um volta ao fim da coluna de onde saiu, ou da primeira, se ela sumiu; a coluna travada e a de limite rígido cheia recusam, como na criação; o pai nas colunas volta a contar a raiz; o pai arquivado (ou sumido) solta a raiz, com `card.parent-changed.v1`, e o item do índice sai dele; as etiquetas que o catálogo perdeu saem do cartão: ganha a regra de `restoreArchived` com as recusas do backend; perde o descendente restaurado sozinho. 2) restaurar qualquer cartão arquivado: perde a hierarquia que o painel mantém ("todos saem das colunas e voltam juntos").
- **Escolhida**: 1 (recomendada).
- **Por quê**: `archive.ts` (`restoreArchived`) e `archive.spec.ts` ("restaura na primeira coluna, solta o pai e as etiquetas que sumiram"); o filho que volta a outra coluna muda de coluna na contagem do pai restaurado junto. O descendente pede a restauração da raiz (`409 conflict`, com a mensagem). A coluna de limite flexível aceita sem `card.wip-limit-exceeded.v1`, como a criação hoje.

### 01.18: Rotas e respostas de arquivar, restaurar e copiar

- **Opções**: 1) `POST {ws}/cards/{id}/archive` e `/restore` respondem `200` com o cartão escolhido (o arquivamento em `archived: {at, rootId}`), e `POST {ws}/cards/{id}/copies` responde `201` com a cópia da raiz, todos com `Idempotency-Key` e `If-Match` opcional, no `CardsResource`, ao lado de `/moves`: ganha a tabela de rotas do ADR 0037 como está e a resposta que o painel já trata; perde nada. 2) uma classe por rota: perde porque o `CardsResource` já reúne as ações do cartão (`/moves`, `/type`) e o `ColumnsResource` tem a mesma quantidade de dependências.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o ADR 0037 já tinha as rotas ("Mover, arquivar, restaurar e copiar o cartão"); a repetição da chave responde o recibo (o cartão gravado, `201` na cópia).

### 01.18: Lista do arquivo do quadro

- **Opções**: 1) `GET {ws}/boards/{boardId}/archive`, com a permissão de leitura, as raízes do mais recente ao mais antigo, de 20 em 20, com o `cursor` do `gsi1`: ganha a forma de achar o que restaurar, que a tela do arquivo precisa, sem consulta nova no Terraform; perde uma rota que o pedido não citava. 2) sem lista: perde porque a restauração só seria possível a quem já soubesse o id.
- **Escolhida**: 1 (recomendada).
- **Por quê**: a rule `frontend-delivery` pede a operação completa do recurso, e o painel mostra o arquivo do quadro do mais recente ao mais antigo (`archiveCard` põe a entrada nova primeiro); o cursor reaproveita o `CardsCursor`, com a partição do arquivo.

### 01.18: Fatos do arquivamento, da restauração e da cópia

- **Opções**: 1) um fato por cartão: `card.archived.v1` e `card.restored.v1` com a coluna e o cartão que levou ou trouxe junto (`with`, nulo no próprio), e, em cada cópia, `card.created.v1` e `card.copied.v1` (o original e o código dele), mais `card.parent-changed.v1` na raiz solta do pai arquivado: ganha o histórico de cada cartão ("Arquivado.", "Restaurado em X.", "Duplicado de QD-1.") e o `card.created.v1` que o `run` vai consumir para a cópia que nasce numa coluna vinculada; perde dois fatos por cópia. 2) só `card.copied.v1` na cópia: perde o início do processo na cópia, que o painel faz (`startBoundProcesses` trata o cartão novo numa coluna vinculada). 3) um fato só na raiz: perde o histórico dos descendentes.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o catálogo do ADR 0037 já tinha `CardArchived`, `CardRestored` e `CardCopied`; a cópia sob o pai não grava `card.parent-changed.v1`, para caber no teto e porque o histórico do painel só registra "Duplicado de". O painel também inicia o processo do cartão restaurado numa coluna vinculada: o `card.restored.v1` fica interno, e o consumidor do `run` decide quando promovê-lo a evento.

### 01.18: O que a cópia leva e onde ela fica

- **Opções**: 1) a cópia leva título (a raiz com " (cópia)", cortando o fim do título longo para caber nos 200 caracteres), descrição, tipo e valores, as etiquetas que o catálogo ainda tem, prazo, checklist e responsável; não leva bloqueadores, relações, anexos, comentários nem arquivamento; fica logo abaixo do original, entre ele e o seguinte (lido do `gsi1`), ou no fim da coluna quando não há chave livre ou ele é o último, sem redistribuir vizinhos; os números saem do quadro na ordem da árvore: ganha a regra de `card-tree-copy.ts` sem copiar objetos do S3 nem gravar vizinhos; perde os anexos e comentários que o painel copiava. 2) copiar anexos e comentários: perde porque o anexo pede copiar o objeto do S3 fora da transação (ADR 0036) e o comentário é de quem o escreveu, num cartão que ele não comentou.
- **Escolhida**: 1 (recomendada).
- **Por quê**: `card-tree-copy.ts` deixa processo, etapa, bloqueadores e relações só no original e põe cada cópia logo abaixo dele; a redistribuição de até 20 vizinhos do movimento não cabe no teto da cópia. A contagem de cartões do tipo soma as cópias com tipo (pendência do registro dos tipos de cartão), e a coluna travada e a de limite rígido cheia recusam, como na criação.

### 01.18: Contadores no arquivamento e na cópia

- **Opções**: 1) arquivar e restaurar mudam a ocupação das colunas e a contagem de filhos do pai da raiz; o quadro não muda (o `cardCount` conta os arquivados); copiar soma as cópias em `nextNumber` e `cardCount`, numa condição sobre o primeiro número, e conta a cópia da raiz no pai do original: ganha a exclusão do quadro que continua recusando o quadro com arquivados e números que não se repetem; perde nada. 2) tirar o arquivado do `cardCount`: perde a regra de exclusão do quadro, que conta os arquivados.
- **Escolhida**: 1 (recomendada).
- **Por quê**: `Board.delete` já recusava o quadro "com cartões, contando os arquivados"; a contagem do pai é a do 01.18 (contagem por coluna no pai), e os filhos dos descendentes continuam contados neles porque saem e voltam juntos.

### 01.18: Teste contra o Floci da árvore

- **Opções**: 1) arquivo novo com a tag `floci` (`FlociCardTreeTest`): arquivar e restaurar a árvore de 20 cartões, copiar a de 10, o 21º recusado e a restauração que solta o pai arquivado, com o número de ações medido pelo `TransactionMeter` (que passou a guardar o tamanho da maior transação): ganha a prova de que o Floci aceita as transações no teto, das expressões do índice dos filhos e do arquivo no `gsi1`; perde mais um arquivo no `flociTest`. 2) só os testes com o DynamoDB simulado: perde a medida.
- **Escolhida**: 1 (recomendada), com um perfil de teste de prazos longos para o DynamoDB (`FlociLongTransactionsProfile`, 30 s por tentativa e 60 s no total).
- **Por quê**: a rule `services-java` põe o teste com o Floci num arquivo próprio com a tag `floci`, e o teto precisava de medida. Na primeira rodada, as duas transações grandes estouraram o prazo de 2 s por tentativa do serviço e responderam `500`: a tabela `process-platform-local-board` do Floci passou a custar cerca de 155 ms por ação de transação (medido com o AWS CLI: 10 ações em cerca de 1,7 s e 100 em cerca de 15,8 s, descontada a partida do CLI), enquanto uma tabela nova com o mesmo desenho (duas GSIs e stream) grava 100 ações em menos de 150 ms; a disputa do `FlociConcurrencyTest` subiu do p50 de 160 a 430 ms (ADR 0037) para 2.642 ms na mesma rodada. É o estado da tabela local, persistida há dias, e não o tamanho da transação; o perfil novo fica só nesse teste, que confere o contrato da transação, e os prazos do serviço não mudaram.

### 01.18b: Nome e pasta do consumidor do stream

- **Opções**: 1) `board-consumer` em `apps/backend/board/consumer`, pacote `dev.processplatform.board.consumer`: ganha o lugar dentro da pasta do serviço, como o `core/` (o `AGENTS.md` e o README do `board` passam a valer para ele), e o nome pelo papel, que cabe também o publicador da outbox e um gatilho de fila depois; perde a convenção "serviço novo em `apps/backend/<nome>`", que vale para serviço, e não para outra aplicação do mesmo serviço. 2) `board-stream` em `apps/backend/board-stream`: ganha o padrão do gerador; perde a ligação visível com o `board` e o nome serve só ao stream. 3) `board-reactions`: nomeia só as políticas, e o publicador do ADR 0032 também vai morar ali.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o ADR 0008 diz que o handler de lote "fica numa aplicação separada do serviço (gatilhos de SQS e DynamoDB Streams)... sobre o mesmo `-core`", e o ADR 0037 diz que o publicador entra nela; a rule `services-java` põe os projetos do serviço na pasta dele (`core/`) e proíbe repetir segmento no pacote (`dev.processplatform.board.consumer` não repete).

### 01.18b: Como o consumidor usa os adaptadores do DynamoDB

- **Opções**: 1) extrair os adaptadores da tabela para a lib `board-persistence` em `packages/`, pelo gerador `lib-java`, com o pacote `dev.processplatform.board.persistence`, a tag `scope:board`, um `META-INF/beans.xml` para o Quarkus indexar os beans e o nome da tabela num record (`TableName`) que cada raiz de composição produz; o adaptador do S3 fica na API: ganha uma implementação só da tabela para as duas aplicações, com os testes de unidade junto; perde 29 classes e 10 testes movidos e a lib mais visível que o necessário (o `packages/` serve a vários serviços). 2) lib dentro da pasta do serviço (`apps/backend/board/persistence`): ganha a posse visível; perde o gerador, que só cria em `packages/`, e o `AGENTS.md` da raiz pede projeto novo por gerador. 3) o consumidor compilar as fontes da API por `srcDir`: sem mover nada; perde a fronteira entre projetos, e a cobertura do consumidor passaria a contar o código da API. 4) adaptadores próprios no consumidor: duplica o `DynamoCards` e o `CommandRecords`.
- **Escolhida**: 1 (recomendada).
- **Por quê**: a rule `file-organization` (item 3) e a `skill-evolutionary-architecture` mandam o código que dois projetos usam para uma lib em `packages/`; o `AGENTS.md` da raiz pede o gerador; a tag `scope:board` e o README da lib registram que só o `board` a usa (ADR 0030, tabela por serviço). O `TableName` evita um segundo mapeamento de configuração com o prefixo `board`, que faria o consumidor exigir o bucket dos anexos. Os construtores dos beans viraram públicos, porque agora são de outro módulo.

### 01.18b: Onde mora o caso de uso da política

- **Opções**: 1) no `board-core`: a regra `ParentFollowsChildren` no `domain/model` e o caso de uso `FollowDoneChildren` (com `execute`, devolvendo `Reaction`) no `application/service`, com o movimento extraído do `MoveCard` para o auxiliar `CardMoving`, que os dois usam: ganha o mesmo caminho de barreiras, limites, contagem do pai e gravação; perde uma refatoração do `MoveCard` (o comportamento e os testes dele não mudaram). 2) a política no consumidor: põe regra de negócio no entrypoint, contra a rule `services-java`. 3) o consumidor chamar o `MoveCard`: ele consulta o `access` com a pessoa do pedido, que a política não tem, e moveria para o fim de novo o pai que já está na conclusão.
- **Escolhida**: 1 (recomendada).
- **Por quê**: a rule `services-java` pede um caso de uso por classe, com `execute`, e a regra no `domain/model`; o ADR 0037 pede o comando da política "pelas mesmas barreiras e limites". A regra confere, em cada tentativa, que o pai precisa ir (não está na conclusão, não está arquivado, tem pelo menos um filho e todos os filhos na conclusão), e só então move.

### 01.18b: Quais fatos acionam a política e onde isso é decidido

- **Opções**: 1) `card.moved.v1` com `fromColumnId` diferente de `toColumnId` e `card.archived.v1` com `with` nulo (o cartão escolhido), escolhidos no adaptador de entrada (`OutboxFacts`), que traduz o fato no comando: ganha uma leitura só para os fatos que podem mudar a contagem de um pai vivo; perde o descendente arquivado junto, cujo pai foi arquivado na mesma transação (a política não teria o que fazer). 2) todo fato de cartão: o caso de uso leria o filho e o pai a cada edição de título. 3) só `card.moved.v1`: perde o arquivamento do último filho pendente, que o registro do 01.18 pediu.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o registro do 01.18 (parte 2) pede tratar o `card.archived.v1`; o painel só reage ao filho que entra na conclusão (`followDoneChildren` em `reactions.ts`), e o movimento dentro da mesma coluna não muda a contagem. A regra continua no núcleo: o adaptador só escolhe o fato, como o recurso REST escolhe a rota.

### 01.18b: Idempotência do comando da política

- **Opções**: 1) o `eventId` do fato como `Idempotency-Key` e como `causationId`, o autor `system` e o hash `parent-follows-children#<pai>`: ganha a repetição sem efeito pelo estado (o pai já está na conclusão) e, na entrega dupla simultânea ou depois de uma pessoa tirar o pai da conclusão, pelo recibo `WS#<ws>#IDEMPOTENCY#system#<eventId>`; perde a chave própria por política (uma segunda política que reagir ao mesmo fato vai esbarrar no recibo). 2) a chave `<eventId>#<política>`: separaria as políticas, mas o `CommandRecords` grava a chave como causa, e a causa deixaria de ser o `eventId`, contra o passo e o ADR 0037. 3) registro próprio de eventos processados: outra gravação na transação, sem ganho com o recibo que já existe.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o ADR 0032 pede consumo sem efeito duplicado na mesma transação do efeito, e o recibo do `CommandRecords` já faz isso; o passo pede o `eventId` como chave e causa. O risco da segunda política ficou nas consequências do ADR 0037.

### 01.18b: Recusa de barreira ou limite e falha transitória

- **Opções**: 1) a recusa (`card_blocked`, `column_wip_limit`, `column_locked`, `not_found`, `invalid_input`, `idempotency_key_reused`) vira `Reaction` recusada, com um log, e o registro conta como processado; `conflict` depois das 3 tentativas e a falha do DynamoDB sobem e devolvem o registro em `batchItemFailures`: ganha o comportamento do painel (o `moveToDone` deixa o cartão onde está quando a coluna está travada) sem prender o shard; perde a reação que só daria certo depois (o bloqueador concluído não leva o pai). 2) toda falha devolve o registro: a barreira prenderia o shard até esgotar as tentativas e mandaria o lote para a fila de falhas.
- **Escolhida**: 1 (recomendada).
- **Por quê**: a rule `services-errors` pede devolver só o que falhou e não engolir a falha; tentar de novo não muda uma recusa de regra. O fato malformado também é registrado e descartado, porque entregá-lo de novo não o conserta.

### 01.18b: Posição inicial do stream

- **Opções**: 1) `LATEST`: ganha o primeiro deploy sem reprocessar as últimas 24 h; perde os fatos gravados antes do gatilho existir (o mapeamento persiste entre deploys, e a lacuna só volta com `remove`). 2) `TRIM_HORIZON`: ganha os fatos das últimas 24 h; perde a previsibilidade, porque moveria pais por fatos antigos, depois que pessoas já mexeram neles.
- **Escolhida**: 1 (recomendada).
- **Por quê**: a política é uma conveniência do quadro, e não um invariante; o retrato do estado atual é o que vale (a regra relê o pai). No Floci, o stream da tabela antiga guardava os últimos 1.000 registros, de até três dias.

### 01.18b: Lote, tentativas, divisão do lote e destino de falha

- **Opções**: 1) lotes de 100, `maximumRetryAttempts: 5`, `bisectBatchOnFunctionError: true`, `ReportBatchItemFailures`, o handler parando no primeiro registro que falha, e a fila SQS de falhas `board-consumer-<stage>-failed-batches` (14 dias, SSE) declarada no `serverless.yml`; função de 60 s e até 20 s por registro: ganha o shard que não trava por um registro venenoso e o registro do lote que esgotou as tentativas; perde a fila de falhas no `remove`. 2) tentativas infinitas (o padrão): um registro venenoso prende o shard por 24 h. 3) a fila de falhas no Terraform: ela não guarda dado (só a posição do lote), e os fatos ficam na outbox por 7 dias.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o ADR 0004 (regra 5) põe "gatilhos, DLQ e destino de falha da própria função" com o Serverless; na AWS, o stream volta a entregar a partir do menor `itemIdentifier` que falhou, então processar depois dele é trabalho perdido. Arquivar, restaurar e copiar gravam até 40 fatos numa transação, e o lote de 100 os recebe juntos; quase todos os registros (recibo, histórico, agregados) passam sem leitura.

### 01.18b: IAM mínima do consumidor

- **Opções**: 1) `DescribeStream`, `GetRecords`, `GetShardIterator` e `ListStreams` no ARN do stream; `GetItem`, `Query`, `PutItem` e `ConditionCheckItem` na tabela e nos índices; `sqs:SendMessage` na fila de falhas: ganha só o que o movimento lê e grava (a transação pede a permissão de cada ação: `Put` para cartão, colunas, pai, vizinhos, recibo, outbox e histórico, e `ConditionCheck` para os bloqueadores); perde nada. 2) as ações da role da API (com `UpdateItem` e `DeleteItem`): mais do que o movimento usa.
- **Escolhida**: 1 (recomendada).
- **Por quê**: a rule `security` pede privilégio mínimo, com os ARNs do SSM. Achado de passagem: a role da API não tem `ConditionCheckItem`, que a barreira dos bloqueadores usa no movimento; o Floci não confere IAM, e na AWS o movimento com bloqueador falharia. Fica como pendência, fora deste passo.

### 01.18b: Como o handler lê o evento do stream

- **Opções**: 1) `RequestStreamHandler` com a árvore do Jackson (`ChangeRecord` com a imagem nova no formato do DynamoDB) e a resposta `{"batchItemFailures":[...]}` escrita à mão: ganha independência do mapeamento das classes de evento do `aws-lambda-java-events` pelo Jackson do Quarkus (os atributos `S`, `N` e `M` do modelo); perde o tipo pronto `DynamodbEvent`. 2) `RequestHandler<DynamodbEvent, StreamsEventResponse>`: ganha os tipos prontos; perde a garantia de que o Jackson do Quarkus preenche a imagem, sem medida no Floci.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o formato do evento do stream é estável e pequeno, e o teste do handler o fixa; no Floci, o consumidor implantado recebeu e tratou os lotes (log `Stream batch handled` e a política aplicada).

### 01.18b: Como o gerador ganha o tipo

- **Opções**: 1) `--type=dynamodb-stream` no `service-java`, com `--service=<serviço>` obrigatório (o `<serviço>-core` precisa existir e o nome começa por `<serviço>-`), `--streamParam` (padrão `<serviço>/table`), pasta padrão `apps/backend/<serviço>/<resto do nome>`, pacote por palavras (como o `lib-java`), timeout padrão de 60 s, templates por tipo em `files/<tipo>` e Gradle só da aplicação: ganha o modelo do consumidor com a estrutura de pacotes da rule desde o início; perde a simetria com o `service-go`, cujo `sqs` cria serviço novo. 2) `--type=stream`: ambíguo com o Kinesis. 3) um gerador separado: mais um gerador para manter, com as mesmas peças do `service-java`.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o ADR 0008 já previa "o tipo do gerador `service-java` que cria essa aplicação nasce com o primeiro consumidor"; o nome segue o do evento do Serverless (`stream` com `type: dynamodb`). A lista de tipos passou a ser por linguagem (`JAVA_SERVICE_TYPES`), e os testes do gerador cobrem o tipo novo (7 casos, mais o das invocações do Gradle), com `--dry-run` antes da geração.

### 01.18b: A pasta `adapters/in/stream`

- **Opções**: 1) `adapters/in/stream/` para o handler e a tradução do registro, ao lado do `adapters/in/rest/` da lista da rule `services-java`, e `config/` para a raiz de composição: ganha o mesmo nome de camada da arquitetura hexagonal para a outra entrada; perde nada. 2) as classes na raiz do pacote, como o template `http`: fora da estrutura da rule.
- **Escolhida**: 1 (recomendada), registrada na lista de pacotes da rule `services-java`.
- **Por quê**: a rule proíbe pasta fora da lista sem decisão; a skill `skill-architecture-patterns` trata o entrypoint por runtime como adaptador de entrada.

### 01.18b: Driver de container do consumidor do stream

- **Opções**: 1) só o driver de lote da Lambda agora, com o caso de uso no núcleo e a decisão registrada no `apps/backend/AGENTS.md` e no ADR 0008: o driver de container lê os shards pela API do DynamoDB Streams quando o serviço sair da Lambda; ganha o que o passo pede sem código sem uso; perde a prova dos dois drivers. 2) o worker de container já: um leitor de shards com checkpoint próprio (o que a Lambda faz pelo mapeamento), sem consumidor que precise dele.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o contrato do `apps/backend/AGENTS.md` fala em dois drivers para fila; no stream, o checkpoint é do serviço gerenciado, e o ADR 0008 adia o container até o gatilho dele. Quando o barramento existir, as políticas podem passar a consumir uma fila, que tem o driver de long-polling conhecido.

### 01.18b: Estado da tabela `process-platform-local-board` no Floci

- **Opções**: 1) medir a causa e recriar só a tabela pelo Terraform do `infra-local-data` (`apply -replace=module.board_table.aws_dynamodb_table.this`), depois de conferir que só havia itens `w-floci-*`: ganha a tabela rápida para os testes e o contrato SSM atualizado pelo próprio Terraform; perde os 53 itens de teste. 2) manter a tabela: os testes do consumidor e o `flociTest` do `board` seguiriam com cerca de 160 ms por gravação.
- **Escolhida**: 1 (recomendada, autorizada pelo mantenedor para este caso).
- **Por quê**: medida antes (boto3, sem a partida do CLI): leitura em 2 ms, `PutItem` e `DeleteItem` em cerca de 160 ms, transação de 1 ação em 154 ms, de 10 em 1.609 ms e de 100 em 16.757 ms; o stream tinha um shard, guardava os últimos 1.000 registros e já tinha passado de 20.700 números de sequência. Depois de recriar: transação de 1 ação em 4 ms, de 10 em 21 ms e de 100 em 229 ms, `PutItem` em 6 ms. A exclusão da tabela antiga levou 31 min 18 s no Floci (CPU em 100% depois do backup de sistema). Depois dos testes deste passo, com cerca de 4.270 registros no stream novo, o `PutItem` já estava em 34 ms: no Floci 2.6.0, o custo de cada gravação cresce com o número de registros já escritos no stream da tabela (cerca de 8 µs por registro, nas duas medidas), e a lentidão volta com o uso.

### 01.18b: Teste de integração no Floci

- **Opções**: 1) o `flociTest` do `board-consumer`: um JUnit com a tag `floci`, sem `@QuarkusTest`, que grava pelos comandos do núcleo e pelos adaptadores de verdade na tabela do Floci, lê os registros do stream pelo SDK e os entrega ao handler montado como na aplicação; e o mesmo teste com `-Pdeployed=true`, com o consumidor implantado (`pnpm nx deploy board-consumer`), em que quem move o pai é a Lambda, pelo mapeamento do stream: ganha o caminho de ponta a ponta no Floci e a repetição do mesmo registro sob controle do teste; perde o deploy como passo à parte. 2) só o deploy, conferido por log: a repetição do registro não ficaria sob controle. 3) só o teste em processo: perderia a entrega do Floci à Lambda.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o Floci 2.6.0 entrega o stream à Lambda (sonda do `infra-local` e ADR 0032), e o mapeamento implantado ficou com `LATEST`, lote de 100, 5 tentativas, divisão do lote, `ReportBatchItemFailures` e a fila de falhas. O teste mostra o pai movido depois do último filho, um único fato causado pelo `eventId` mesmo com o registro repetido duas vezes (inclusive depois de uma pessoa tirar o pai da conclusão) e o pai parado enquanto há filho pendente; a rule `services-java` põe o teste com o Floci num arquivo próprio com a tag `floci`, fora do CI.

### 01.19: Onde a relação fica gravada

- **Opções**: 1) a lista dos ids da outra ponta no próprio cartão (`Card.relations`, atributo `relatedTo` do item `CARD`), gravada com os dois cartões inteiros e a condição da revisão lida: ganha a leitura do cartão numa `GetItem` só, a transação com 7 ações (2 cartões, recibo, 2 eventos e 2 itens de histórico) e o mesmo mecanismo dos bloqueadores (`blockedBy`); perde o desenho de itens `RELATION#` do README do `board` e cresce o item do cartão (cerca de 40 bytes por relação). 2) itens `RELATION#<outroCardId>` na partição de cada cartão, com a contagem no cartão (como os anexos): ganha espaço para dados por relação; perde uma consulta a mais na leitura do cartão e dois itens a mais na transação, sem dado por relação que alguém use, e o cartão precisaria do componente novo do mesmo jeito, para a contagem e a revisão.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o painel guarda a relação no próprio cartão (`BoardCard.relations`, `model/board.ts`) e o ADR 0037 já põe "os dois cartões" na transação; a revisão das duas pontas precisa mudar de qualquer jeito, então os itens dos cartões entram na transação nas duas opções. Quando só uma ponta muda (dado parcial anterior), as duas são gravadas, cada uma com a própria condição, e só a que mudou tem fato. O desenho da seção "Dados" do README do `board` foi atualizado (a linha `RELATION#` saiu).

### 01.19: Tipo da relação

- **Opções**: 1) uma relação só, simétrica e sem tipo, como no painel; o tipo entra depois, num campo opcional: ganha a regra de origem sem domínio inventado e a rota do plano (`PUT` e `DELETE .../relations/{id}`) sem corpo; perde a recusa "tipo inválido". 2) tipo numa lista fechada com só `related` hoje: ganha o campo pronto; perde porque é um contrato sem caso de uso. 3) tipos com espelho (bloqueia e é bloqueado, duplica): perde porque inventa regra que o painel não tem e mistura com os bloqueadores, que são do mesmo quadro.
- **Escolhida**: 1 (recomendada).
- **Por quê**: `relations.ts`, `relation-mirror.ts` e `CardRelation` (`board.ts`) não têm tipo; o espelho do painel é só a mesma relação vista da outra ponta. O ADR 0020 já listava "tipos de relação" como gatilho de revisão, e o ADR 0038 o mantém; acrescentar um campo opcional depois não quebra o contrato.

### 01.19: Cartão do mesmo quadro e relação entre workspaces

- **Opções**: 1) só cartões de outro quadro do mesmo workspace: o do mesmo quadro responde `400`, e o de outro workspace é lido como inexistente e responde `400`, sem revelar que existe: ganha a regra de origem e o isolamento por chave; perde a relação dentro do mesmo quadro. 2) aceitar o mesmo quadro: ganha um uso que o painel não oferece; perde a paridade (o painel escolhe só entre os outros quadros). 3) relação entre workspaces com `403`: perde porque a chave de todo item começa pelo workspace da rota e o `403` revelaria que o cartão existe.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o painel oferece só "os quadros que podem receber a outra ponta, sem o aberto" (`relations-scope.tsx`) e o título do ADR 0020 é "Relação entre cards de quadros diferentes"; dentro do quadro já existem o pai e os bloqueadores. O ADR 0033 manda responder o item de outro workspace como inexistente; o inexistente da outra ponta segue o bloqueador e o pai (`400`, porque está no caminho do pedido, e não é o recurso da rota). Aceitar o mesmo quadro depois é um acréscimo.

### 01.19: Permissão nos dois quadros

- **Opções**: 1) `boards:update` no workspace, conferida uma vez, que cobre as duas pontas: ganha a regra atual, sem consulta a mais ao `access`; perde nada hoje. 2) conferir por quadro: perde porque não existe permissão por quadro (`WorkspaceGrants`, `GET /me` do `access`).
- **Escolhida**: 1 (recomendada).
- **Por quê**: a permissão é do workspace (ADR 0033, `WorkspaceGrants.require`), e os dois quadros estão no mesmo workspace por construção; o ADR 0038 põe a permissão por quadro como gatilho de revisão.

### 01.19: Relação repetida e desfazer a que não existe

- **Opções**: 1) `200` sem gravar, como os outros comandos de política: ganha o `PUT` e o `DELETE` idempotentes e a regra de origem; perde a recusa "repetida". 2) `409` para a repetida: perde porque o painel trata a repetição como sem efeito (`addRelation` não duplica e a gravação "pode ser repetida sem efeito novo") e o README do `board` diz que comando sem efeito responde `200` sem gravar.
- **Escolhida**: 1 (recomendada).
- **Por quê**: `Card.addBlocker` já devolve `Change.none` para o bloqueador repetido; o desfazer da relação que o cartão não tem decide sem ler a outra ponta (`RelationChange.none`).

### 01.19: Cartão arquivado na relação

- **Opções**: 1) relacionar recusa o arquivado nas duas pontas (`409 conflict`); desfazer vale com a outra ponta arquivada, que perde a relação junto, com o fato no histórico dela; o comando sobre o arquivado da rota responde `409`, como todo comando dele: ganha as duas pontas sempre iguais e o desfazer sem restaurar; perde o "arquivado não muda" estrito na outra ponta. 2) recusar também o desfazer com a outra ponta arquivada: ganha o arquivado intocado; perde porque obriga a restaurar só para desfazer. 3) desfazer só a ponta viva: perde a garantia de duas pontas ou nenhuma.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o registro do 01.18 pede `CardLookup.requireLive` e a recusa da outra ponta arquivada, como no pai e no bloqueador; no painel, desfazer com a outra ponta fora das colunas é aceito (`planMirror` só recusa o `missing` ao acrescentar). A restauração que solta o pai arquivado já muda dado de um cartão arquivado como consequência (o índice dos filhos).

### 01.19: Arquivar, restaurar, copiar e excluir quadro

- **Opções**: 1) arquivar e restaurar mantêm as relações nas duas pontas; a cópia nasce sem relações; nada a fazer na exclusão do quadro: ganha a regra de origem sem código a mais; perde a relação que aponta para um arquivado até alguém a desfazer. 2) arquivar tira as relações: perde porque o painel não tira e o restaurado voltaria sem elas.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o ADR 0020 diz que arquivar não tira as relações, e `archive.spec.ts` e `card-tree-copy.spec.ts` fixam que a cópia não as leva; `Card.copyAs` nasce com a lista vazia. O quadro só é excluído sem cartões (`cardCount`, que conta os arquivados), e nenhum cartão é excluído, então nenhuma relação aponta para um cartão que sumiu; a leitura mostra a outra ponta arquivada com `archived`.

### 01.19: Teto de relações por cartão

- **Opções**: 1) 50 por cartão (`409 conflict` no seguinte, com o título do cartão cheio, que pode ser a outra ponta): ganha o mesmo teto dos anexos e do catálogo de etiquetas, o item longe dos 400 KB (cerca de 2 KB) e a leitura da lista em 13 rodadas de 4 leituras; perde um limite que o painel não tem. 2) 20, como os bloqueadores: perde porque o teto dos bloqueadores vem das ações da transação do movimento, e a relação não entra em transação nenhuma além da dela. 3) sem teto: perde o limite da leitura da lista e do item.
- **Escolhida**: 1 (recomendada).
- **Por quê**: a transação da relação tem 7 ações em qualquer caso, longe das 100; o que cresce com o teto é o item do cartão e a lista das relações, que lê cada outra ponta e o quadro dela (`CardGraph.existing`, quatro em paralelo). O número fica em `Card.RELATIONS_MAX`.

### 01.19: Como o painel lê a outra ponta

- **Opções**: 1) a resposta do cartão traz `relatedCardIds`, e uma rota de leitura `GET .../cards/{id}/relations` devolve cada outra ponta como está agora (`cardId`, `code` pelo prefixo atual, `title`, `boardId`, `boardName` e `archived`), num pedido só: ganha o selo de contagem sem leitura a mais, a outra ponta sempre atual e o padrão dos comentários e anexos (sub-recurso de leitura); perde um pedido a mais quando o painel abre a seção das relações. 2) o resumo dentro da leitura do cartão: perde porque `CardView` serve também à lista e a toda resposta de comando, que passariam a ler as outras pontas. 3) o painel lê cada cartão da outra ponta: perde um pedido por relação, cada um com a consulta ao `access`. 4) cópia do código, do título e do nome na relação, como no ADR 0020: perde porque mostra dado velho.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o ADR 0020 aponta a cópia velha como custo; a rule `services-bff` põe na API o que outro cliente também precisaria (a outra ponta é parte da relação, e não um recorte de tela). Os ids saem na ordem em que entraram, como os bloqueadores.

### 01.19: Fatos da relação

- **Opções**: 1) `card.relation-added.v1` e `card.relation-removed.v1`, um em cada ponta, com a outra (`RelationRef`: id, código, título, id e nome do quadro, do momento): ganha o texto do histórico do painel (`relationText`: "PES-3 Admissão (Pessoas)") e o fato no catálogo do ADR 0037 (`RelationAdded` e `RelationRemoved`); perde dois fatos por comando. 2) só ids: perde o que o histórico mostra, que pode mudar depois.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o catálogo do ADR 0037 já tinha os dois fatos; cada um leva no envelope a revisão nova do próprio cartão (`CommandRecords.Written.versions`, como o pai na conversão do item do checklist). O `board-consumer` só reage a `card.moved.v1` e `card.archived.v1` (`OutboxFacts`), então os fatos novos passam sem efeito.

### 01.19: Rotas e nomes do contrato

- **Opções**: 1) `PUT` e `DELETE {ws}/cards/{cardId}/relations/{relatedCardId}`, `GET {ws}/cards/{cardId}/relations` e `relatedCardIds` na resposta do cartão: ganha o formato das rotas do pai e dos bloqueadores (política com valor: `PUT` para pôr, `DELETE` para tirar, ADR 0037) e o nome que diz o que a lista tem, como `labelIds`; perde o nome `{otherCardId}` da tabela do plano. 2) `POST .../relations` com corpo: perde porque a relação não tem dado além do id.
- **Escolhida**: 1 (recomendada).
- **Por quê**: segue a tabela de rotas de política do ADR 0037, que ganhou a linha da relação.

### 01.19: Como o cartão ganhou a lista

- **Opções**: 1) componente novo `relations` no record `Card`, depois de `blockers`, com os dois construtores de compatibilidade que já existiam ("sem arquivamento" e "sem bloqueadores e sem filhos") passando a lista vazia, e as chamadas do construtor canônico levando a lista: ganha a regra no agregado, só 3 testes mudados e nenhum construtor a mais; perde que as chamadas pelos construtores de compatibilidade criam o cartão sem relações (o que os testes antigos querem). 2) um terceiro construtor de compatibilidade "sem relações", na forma antiga do canônico: perde porque só 3 testes usavam essa forma, e o construtor a mais deixaria uma reconstrução do cartão descartar as relações em silêncio.
- **Escolhida**: 1 (recomendada).
- **Por quê**: contadas as chamadas de teste: 26 pelo construtor "sem bloqueadores e sem filhos", 25 pelo "sem arquivamento" e 3 pelo canônico, que reconstroem o cartão lido e agora levam `card.relations()`; no código de produção, as 19 chamadas internas do `Card`, o `CardItem` e o `DynamoCards.revised` usam o canônico, como as falsificações `InMemoryCards` e o `PurchasesBoard.touchCard`.

### 01.19: Teste contra o Floci da recusa da segunda ponta

- **Opções**: 1) `FlociRelationsTest` com a tag `floci`: o caminho pela API (as duas pontas, os fatos e o histórico, e o desfazer) e, para a recusa, o adaptador `Cards.relate` chamado com a outra ponta lida antes de um `PATCH` que mudou a revisão dela, conferindo que nenhum item do workspace mudou: ganha a condição do DynamoDB de verdade e a prova de "as duas pontas ou nenhuma"; perde que a recusa não passa pelo HTTP. 2) só pela API: perde porque não há como pôr a mudança da outra ponta entre a leitura e a escrita do caso de uso sem um gancho de teste.
- **Escolhida**: 1 (recomendada).
- **Por quê**: a rule `services-java` põe o teste com o Floci num arquivo próprio com a tag `floci`; o perfil `FlociProfile` tira as falsificações, e o bean de `Cards` é o `DynamoCards`. O teste comparou as chaves e as revisões de todos os itens do workspace antes e depois da transação recusada.

### 01.19: IAM da role do `board`

- **Opções**: 1) sem ação nova: a transação usa `PutItem` (as duas pontas, o recibo, a outbox e o histórico) e a leitura, `GetItem`, que a role já tem; ganha a role do mesmo tamanho. 2) acrescentar `BatchGetItem` para ler as pontas de uma vez: perde porque a leitura usa a porta `Cards.find` e o `Boards.find`, quatro em paralelo, como as cadeias de bloqueadores.
- **Escolhida**: 1 (recomendada).
- **Por quê**: conferido à mão no `serverless.yml` (o Floci não confere IAM): `GetItem`, `PutItem`, `UpdateItem`, `DeleteItem`, `ConditionCheckItem` e `Query`; as 3 rotas novas entraram nos eventos da função.

### 01.19: ADR novo e o ADR 0020

- **Opções**: 1) ADR 0038 com a gravação, as regras e a leitura da relação no `board`, e o ADR 0020 "substituído em parte", valendo para o painel até ele usar as rotas do `board`: ganha o que está em vigor nos dois lados (o painel ainda grava o documento do quadro até o fim da entrega); perde dois ADRs sobre o mesmo assunto por um tempo. 2) o ADR 0020 inteiro como substituído: perde porque o painel segue gravando do jeito dele até a retirada.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o índice dos ADRs pede "Substituído por" só para a decisão que deixou de valer por inteiro, e já tem os casos "em parte" (ADR 0009 e ADR 0018); a retirada do quadro do navegador atualiza o status de novo.

### 01.20: Como o board sabe se a pessoa participa do workspace

- **Opções**: 1) rota nova no `access`, `GET /workspaces/{id}/members/{personId}`, com o caso de uso `ViewMember` (o workspace, os papéis e o vínculo de quem pede, o vínculo da pessoa e o perfil dela: leituras por chave, em número fixo): ganha a pergunta exata, o custo fixo e o `404` como "não participa"; perde uma rota a mais no `access`, com testes e contrato. 2) a lista de membros do `GET /workspaces/{id}`: ganha nenhuma mudança no `access`; perde porque lê todos os membros e um perfil por membro (`ViewWorkspace`, quatro em paralelo) a cada atribuição e traz ao `board` o nome e o e-mail de todos para conferir um. 3) a busca `GET /people`: perde porque exige `members:manage` ou a administração da plataforma e não diz nada sobre o workspace. 4) projeção por eventos: perde porque a P03 foi decidida pela opção A.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o ADR 0024 permite a consulta com prazo, endereço pelo SSM e sem ciclo (o `access` não consulta o `board`), e a rule `services-bff` pede rota nova por necessidade do domínio, e não de tela; o recurso `members/{personId}` já tinha `PUT` e `DELETE`, e a regra de quem vê é a da leitura do workspace ("Qualquer membro vê os papéis e os membros", README do `access`); a porta `Memberships.find` já existia. O perfil vazio da pessoa que sumiu do cadastro passou para `WorkspaceMember.of`, usado pelos dois casos de uso.

### 01.20: Porta do núcleo para a consulta

- **Opções**: 1) porta `People` no `board-core`, com `member(workspace, person)` emitindo o `WorkspaceMember` (pessoa e nome do momento) ou `null`, e o adaptador `AccessPeople` no mesmo REST Client (`AccessClient`, `configKey` `access`, prazos de 1 s e 2 s): ganha o nome que o plano já previa entre as portas, a língua do domínio e o `null` como nas outras portas; perde uma porta a mais. 2) estender a `Grants` com a pergunta sobre outra pessoa: perde porque a `Grants` responde por quem fez o pedido (NOTE da porta) e juntaria duas perguntas. 3) devolver `Uni<Boolean>`: perde o nome do momento, que o fato leva.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o Escopo do plano lista "`People` e `Grants`" entre as portas; o ADR 0024 manda a consulta entrar no núcleo como porta, na língua de quem consulta; `Cards.find` também emite `null` para o ausente. O `Card.assignTo` só aceita o `WorkspaceMember`, e o ausente é recusado no caso de uso, como o pai que não existe no `SetCardParent`.

### 01.20: Rota e corpo do comando

- **Opções**: 1) `PUT` e `DELETE {ws}/cards/{cardId}/assignee`, com `personId` no corpo do `PUT`: ganha a forma das políticas de um valor só (`parent`, `due` e `type`: corpo no `PUT` e `DELETE` sem corpo); perde nada. 2) `PUT .../assignee/{personId}`: é a forma das listas (etiquetas, bloqueadores e relações), mas o responsável é um só, e o `DELETE` pediria um id que não acrescenta nada. 3) campo no `PATCH`: perde porque o ADR 0037 deixa o `PATCH` só para texto.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o ADR 0037 diz que a política com valor é `PUT` no sub-recurso dela para definir e `DELETE` para tirar, e ganhou a linha da rota; o `CardParentRequest` leva o `parentId` no corpo; o painel tem um responsável por cartão (`assigneeId` em `board.ts`).

### 01.20: Código e status da recusa de quem não participa

- **Opções**: 1) `400 invalid_input`, com "A pessoa escolhida não participa deste espaço de trabalho": ganha a convenção do serviço para a referência inválida no pedido (o pai de outro quadro, a etiqueta fora do catálogo, o cartão de outro workspace na relação respondem `400`) e os códigos do `access` (`invalid_input`, `forbidden`, `not_found`, `conflict`); perde um código próprio para a tela. 2) `422` com código novo (`assignee_not_member`): perde porque o `422` do serviço é o dos valores que o esquema do tipo recusa (`invalid_card_fields`, `AGENTS.md` de `apps/backend`), e o código novo pediria tradução no `ErrorMapper` e no painel. 3) `409 conflict`: perde porque não é disputa nem estado do cartão. 4) `404`: perde porque o recurso da rota é o cartão, que existe.
- **Escolhida**: 1 (recomendada).
- **Por quê**: README do `board` (etiquetas, hierarquia e relações) e o corpo comum da lib `rest-errors`; o seletor da tela só oferece membros, então a recusa só aparece numa corrida com a remoção, e a tela mostra a mensagem que vem com o `code`.

### 01.20: O cartão cujo responsável saiu do workspace

- **Opções**: 1) o cartão mantém o id; pôr de novo a mesma pessoa é recusado (`400`), e o cartão fica como estava; tirar vale sem consultar o `access`; a leitura traz só o `assigneeId`, e a tela procura o nome nos membros do workspace (quem não está na lista aparece como fora do workspace): ganha a P03 = A sem consumidor nem projeção e nenhuma consulta a mais na leitura; perde a limpeza automática que o painel faz hoje (`setPeople`, em `people.ts`, tira o responsável de quem sai da lista do quadro, inclusive nos arquivados). 2) limpar os cartões quando a pessoa sai: perde porque exige o evento do `access` e um consumidor (a opção B da P03, recusada) ou uma varredura. 3) a leitura consulta o `access` e marca se o responsável participa: perde porque soma a lista de membros a toda leitura e a toda página de cartões, para o que a tela já resolve com a lista de membros que precisa ter para os nomes e o seletor.
- **Escolhida**: 1 (recomendada).
- **Por quê**: P03 = A (ADR 0033, que ganhou o item "Outra pessoa do workspace"); na regra de origem, `setAssignee` recusa quem não está na lista, e a lista vem agora dos membros do `access`; o "pronto quando" (membro, não membro e pessoa removida) está no `CardAssigneeCommandsTest` e no `CardAssigneeResourceTest`.

### 01.20: Pôr o mesmo responsável e a ordem das conferências

- **Opções**: 1) a conferência no `access` roda a cada `PUT`, também quando a pessoa já é a responsável, depois da permissão de quem pede, da leitura do cartão (`404`, e o arquivado `409`) e do `If-Match` (`412`); o mesmo responsável que participa responde `200` sem gravar: ganha nunca confirmar quem saiu e o `403` antes de qualquer consulta sobre outra pessoa; perde uma consulta no comando sem efeito. 2) pular a consulta quando nada muda: perde porque responderia `200` confirmando quem já saiu.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o ADR 0033 confere a permissão antes de tocar no dado, e o README do `board` responde `200` sem gravar ao comando sem efeito; o fluxo é o do `CardPolicy.planned`.

### 01.20: Uma consulta por pedido nas novas tentativas

- **Opções**: 1) `Uni.createFrom().deferred(...).memoize().indefinitely()` no `AssignCard`: a porta só é chamada quando a primeira tentativa pede, depois da permissão, e as novas tentativas (até 3, `WriteAttempts`) reaproveitam a resposta: ganha uma consulta por pedido, como o `GET /me` memoizado do `AccessGrants`; perde que uma saída do workspace no meio das tentativas não é vista. 2) consultar a cada tentativa: perde até duas consultas a mais por disputa. 3) memoizar no adaptador, por requisição: perde porque a ordem "permissão antes" passaria a depender de o cliente só chamar o `access` na assinatura.
- **Escolhida**: 1 (recomendada).
- **Por quê**: a primeira versão, sem o `deferred`, falhou no teste de recurso `refusesWithoutPermissionBeforeAskingTheAccess`: o cliente era chamado na montagem do `Uni`, antes da permissão; com o `deferred`, passou, e a falsificação `FixedPeople` passou a contar a chamada da porta, e não a assinatura.

### 01.20: Fatos do responsável

- **Opções**: 1) `card.assigned.v1` com `personId` e `name` (o nome do momento, vindo do `access`; texto vazio sem nome) e `card.unassigned.v1` com o `personId` de quem deixou de ser: ganha o texto do histórico do painel ("Responsável: Ana Souza." e "Responsável retirado.", em `activity-text.ts`) sem consulta ao ler o histórico, mesmo depois que a pessoa sai; perde guardar o nome, dado pessoal, no histórico permanente. 2) só os ids: perde o nome de quem saiu do workspace no histórico. 3) o nome também ao tirar: perde porque tirar não consulta o `access`, e o painel não mostra o nome ao tirar.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o catálogo do ADR 0037 já tinha `CardAssigned` e `CardUnassigned`; o painel grava o nome no registro (`activity-changes.ts`, `to: personName(...)`), e os fatos de etiqueta e de relação também levam o nome do momento (`LabelRef` e `RelationRef`).

### 01.20: Herança do filho e cópia

- **Opções**: 1) levam o responsável sem consultar o `access`, como já fazem (`Card.inheritFrom` e `Card.copyAs`): ganha a criação e a cópia sem consulta a mais e sem recusa nova; perde que o filho ou a cópia podem nascer com quem já saiu. 2) consultar e soltar quem saiu: perde uma consulta por criação sob o pai e por cópia, e muda a herança do painel, que copia o `assigneeId` do pai.
- **Escolhida**: 1 (recomendada).
- **Por quê**: regra de origem (`child-inherit.ts` e a cópia da árvore); a escolha de uma pessoa é a única intenção que a põe no cartão, e quem saiu já fica no pai pela decisão do cartão cujo responsável saiu.

### 01.20: Falha do `access` na consulta do membro

- **Opções**: 1) `500`, sem efeito, como na permissão: o adaptador transforma a falha que não é `404` em erro interno, com a causa no log: ganha o mesmo tratamento do `AccessGrants`; perde a atribuição enquanto o `access` estiver fora. 2) aceitar sem conferir: perde a regra. 3) `503`: perde porque a lib `rest-errors` só tem `internal` para a falha inesperada.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o ADR 0033 manda falhar com erro controlado, sem efeito, quando o comando não consegue confirmar o que precisa; o ADR 0024 pede falha controlada com erro claro; o README do `board` já responde `500` quando o `access` não responde à permissão.

### 01.20: Filtro de cartões por responsável

- **Opções**: 1) sem filtro nesta entrega: ganha nenhum índice nem parâmetro novo; perde o filtro no servidor. 2) `assigneeId` na lista por coluna, filtrando as páginas como a busca: perde porque a regra de origem não filtra por pessoa (`views.ts` só ordena por responsável a lista já carregada, e `search.ts` busca no título, no código e nas etiquetas) e o filtro leria páginas a mais, como a busca (até 10). 3) índice por responsável: perde pelo custo de escrita sem uso.
- **Escolhida**: 1 (recomendada).
- **Por quê**: a regra de origem não tem o gancho; o filtro entra depois como parâmetro novo da lista, sem quebrar o contrato.

### 01.20: IAM, transação e teste contra o Floci

- **Opções**: 1) sem ação nova nas roles e sem teste novo no Floci: o comando grava pelo `cards.save` (o cartão inteiro com a condição da revisão, recibo, outbox e histórico, como o prazo), e o `CardItem` já guardava o `assigneeId`: ganha as roles do mesmo tamanho; perde a prova no Floci da gravação do responsável. 2) teste novo no Floci: perde porque a transação é a mesma do prazo, coberta pelo `FlociCardExtrasTest`.
- **Escolhida**: 1 (recomendada).
- **Por quê**: conferido à mão nos `serverless.yml` (o Floci não confere IAM): a role do `board` tem `GetItem` e `PutItem`, e a do `access`, `GetItem` e `Query`, que a rota nova usa; as 2 rotas do `board` e a do `access` entraram nos eventos das funções. O `flociTest` é pedido quando a transação muda.

### 01.20: Testes de recurso do `access` e a lista do administrador

- **Opções**: 1) a rota nova testada como administrador (`WorkspacesResourceTest`: o membro e o `404`) e as regras de quem vê no núcleo (`ViewMemberTest`: o membro sem `members:manage`, a pessoa que não participa, quem pede sem participar e o workspace que não existe), sem workspace a mais no `WorkspaceMembersTest`: ganha a suíte do `access` passando; perde dois testes de recurso (o `403` e o membro comum). 2) manter os dois testes de recurso: perde porque, com eles, a lista do `GET /workspaces` do administrador passa de cerca de 8 KB no armazenamento que os testes dividem, e o servidor de eventos simulado da Lambda (`MockHttpEventServer`, do `quarkus-amazon-lambda-http-event-server` 3.40.1.2, que copia os cabeçalhos da resposta da função) entrega a resposta sem tamanho e sem `chunked`: o cliente espera o fim da conexão, e o `listsEveryWorkspaceForThePlatformAdmin` estoura os 30 s sempre que a suíte roda inteira. 3) corrigir o harness: fora do escopo do passo.
- **Escolhida**: 1 (recomendada).
- **Por quê**: medido: a suíte inteira passa sem os dois testes e falha com eles (duas rodadas), a classe sozinha passa (a lista em 0,065 s), e o `jstack` no meio da espera mostrou o servidor ocioso e o cliente em `IdentityInputStream.read`; são cerca de 25 itens de 344 bytes. Fica como risco no Registro.

### 01.21: Ordem do histórico

- **Opções**: 1) do mais recente ao mais antigo, com a consulta da faixa `ACTIVITY#` de trás para frente (`ScanIndexForward=false`): ganha a primeira página com o que acabou de acontecer, como a tela mostra (`activity-list.tsx` inverte a lista, "do mais recente para o mais antigo") e como o arquivo do quadro já lê; perde a ordem dos comentários, que vai do mais antigo. 2) do mais antigo ao mais recente, como a chave: ganha a mesma ordem dos comentários; perde porque o painel teria de ler todas as páginas para mostrar o mais recente.
- **Escolhida**: 1 (recomendada).
- **Por quê**: `apps/frontend/backoffice/src/app/(painel)/quadro/details/activity-list.tsx` (`recentFirst`) e o `archived` do `DynamoCards`, que já usa `scanIndexForward(false)`; a chave `ACTIVITY#<instante>#<eventId>` do ADR 0037 serve às duas ordens sem índice novo.

### 01.21: Tamanho da página e cursor

- **Opções**: 1) 20 por página e o cursor como a chave de ordenação do último registro em base64url, numa classe própria (`ActivityCursor`) com a mesma forma do `CommentsCursor`: ganha o mesmo contrato de todas as listas do `board` (quadros, cartões, arquivo e comentários, de 20 em 20) e o cursor que não se lê como `400 invalid_input`; perde umas 50 linhas parecidas com as do cursor dos comentários. 2) um cursor genérico que os dois usassem: ganha menos código; perde porque mexe no cursor dos comentários e nos testes dele, fora do escopo. 3) 50 por página, o teto do histórico no painel (`ACTIVITY_LIMIT`): perde a uniformidade com as outras listas.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o repositório tem um cursor por lista (`BoardsCursor`, `CardsCursor`, `CommentsCursor`) e o `PAGE_SIZE` de 20 em todos os casos de uso de lista; o `ACTIVITY_LIMIT` de 50 do painel era o teto do que o navegador guardava, e o backend guarda tudo.

### 01.21: Formato de cada registro

- **Opções**: 1) `eventId`, `type`, `occurredAt`, `actor` (o ID interno ou `system`), `correlationId`, `causationId` e `body`, o corpo do fato como objeto JSON, como foi gravado: ganha a projeção do fato sem tradução, um esquema só para todos os tipos e nenhuma regra nova no backend; perde o tipo de cada corpo no OpenAPI, que fica como objeto livre. 2) um esquema por tipo de fato no OpenAPI: ganha a validação do corpo no cliente; perde porque congela cerca de 30 corpos internos, contra o ADR 0037 (só `card.created.v1` e `card.moved.v1` viram contrato). 3) `actor` com nome da pessoa: perde porque o `board` não guarda nome (só o `card.assigned.v1` leva o do momento), e quem mostra o nome o procura nos membros do workspace, como o `assigneeId`.
- **Escolhida**: 1 (recomendada).
- **Por quê**: ADR 0037, "Histórico" (projeção dos fatos) e "Fatos e eventos" (só os dois fatos com consumidor ganham esquema); o `body` é o texto que o `CommandRecords.body` grava, devolvido como objeto pelo `RawJson`; o mesmo critério do `assigneeId` do 01.20.

### 01.21: O motivo de cada registro

- **Opções**: 1) gravar no registro a causa do evento (`causationId`, a `Idempotency-Key` do pedido da pessoa ou o `eventId` do fato que acionou a política), ao lado da correlação, e devolvê-la (`null` nos registros gravados antes): ganha o par correlação e causa do envelope do ADR 0032 também no histórico, e o movimento do pai pela regra aponta o fato do filho que o causou; perde um atributo a mais em cada registro e a mudança do item que a projeção grava. 2) não gravar nada novo e tirar o motivo do autor `system` e dos registros do mesmo `correlationId` (o limite excedido junto do movimento): ganha nenhuma mudança na gravação; perde a ligação do registro com o fato que o causou. 3) um campo `reason` nos fatos: perde porque muda o corpo do `card.moved.v1`, que é contrato com o `run`.
- **Escolhida**: 1 (recomendada).
- **Por quê**: a proposta citada no passo (seção 6) não existe no repositório (registro do 01.3); "motivo e correlação" corresponde à causa e à correlação do envelope (ADR 0032), que a outbox já grava, e o `CommandRecords` passou a gravar o registro pelo `ActivityItem`, com a mesma causa do evento. Só há dados de teste no Floci, e o registro antigo sai com `causationId` nulo.

### 01.21: Texto legível do histórico

- **Opções**: 1) o texto fica no painel (`activity-text.ts`), que monta a frase pelo `type` e resolve os nomes de coluna e de tipo pelos ids do quadro, com um texto próprio para a coluna ou o tipo que não existe mais: ganha o contrato sem texto de tela (rule `services-bff`) e o histórico sem mudança nos fatos; perde o nome da coluna removida, que o fato não guarda. 2) o backend devolve a frase: perde porque a API de domínio passaria a ter texto de tela. 3) pôr o nome da coluna e do tipo nos fatos: perde porque muda o corpo do `card.moved.v1`, contrato do `run`, e regrava os fatos.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o inventário do plano marca `activity-text.ts` como "painel: frase de cada registro do histórico, agora lido da API"; a rule `services-bff` ("rota, campo ou formato novo nasce do domínio, e não de uma tela"). Os fatos de etiqueta, relação, pai, bloqueio e responsável já levam o nome do momento.

### 01.21: Permissão, cartão arquivado e cartão inexistente

- **Opções**: 1) `boards:read`, o cartão lido antes pela chave (`404` para o que não existe e para o de outro workspace) e o arquivado com histórico: ganha o mesmo comportamento da lista de comentários, que o arquivado também mantém; perde uma leitura do cartão por página. 2) ler a faixa sem conferir o cartão: ganha uma leitura a menos; perde o `404` (a página vazia não distingue o cartão que não existe).
- **Escolhida**: 1 (recomendada).
- **Por quê**: README do `board`, "Arquivo" ("a leitura, os anexos e os comentários continuam"), o `ListComments` (`CardLookup.require`, e não o `requireLive`) e o ADR 0033 (o de outro workspace responde como inexistente).

### 01.21: Fatos do mesmo instante

- **Opções**: 1) o `eventId` desempata, como a chave do ADR 0037 já faz, e a ordem entre os fatos de um mesmo comando não é a ordem em que ele os produziu (o `eventId` é aleatório): ganha nada a mudar na gravação; perde a ordem causal dentro do comando (o limite excedido pode vir antes do movimento). 2) `eventId` ordenado no tempo (UUID v7 ou ULID): ganha a ordem de gravação; perde porque troca o gerador dos ids dos eventos, com dependência nova ou código próprio, fora do escopo. 3) um contador no fim da chave: perde porque muda a chave que a projeção grava desde o 01.12c.
- **Escolhida**: 1 (recomendada).
- **Por quê**: a chave `ACTIVITY#<instante>#<eventId>` do ADR 0037 e o texto do passo ("desempatados pelo `eventId`"); os fatos de um mesmo pedido têm o mesmo `correlationId` e o mesmo instante, e o painel pode agrupá-los. Registrado no README e no ADR 0037.

### 01.21: Leitura do item e teste da ordem

- **Opções**: 1) um bean `ActivityItem` que o `CommandRecords` usa para gravar e o `DynamoCardActivities` para ler, com a ordem e a paginação provadas no `flociTest` (`FlociActivityTest`: 23 registros em duas páginas, o movimento e o limite excedido no mesmo instante, desempatados pelo `eventId`) e a chave testada como texto no `DynamoCardActivitiesTest`: ganha uma definição só dos atributos e a ordem conferida no DynamoDB do Floci; perde a refatoração do `CommandRecords.activity`. 2) ler o mapa de atributos à mão: perde porque duplica os nomes dos atributos. 3) só o teste de unidade com o cliente simulado: perde porque a ordem é do DynamoDB, e o simulado só confere os parâmetros.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o padrão dos outros itens (`CommentItem`, `CardItem`) e a rule `services-java` (teste de integração contra o Floci com a tag `floci`).

### 01.22: Onde ficam os campos de transição

- **Opções**: 1) no item `CARD` (`legacyProcess` e `legacyStepOf`) e no item `BOARD` (`legacyBindings`), como componentes do `Card` e do `Board`: ganha os campos em toda leitura do cartão (vista, lista por coluna, arquivo e respostas dos comandos) e do quadro, sem leitura a mais, como a lista de execuções do painel precisa (achado 7: ler pelas rotas de listagem, sem rota nova); perde tamanho no item e na transação que grava 20 cartões. 2) itens próprios na partição do cartão e do quadro: ganha o item do cartão pequeno; perde porque a lista por coluna (o `gsi1`) não traz o item separado, e a lista de execuções faria uma leitura por cartão. 3) dentro do fato `card.moved.v1`: perde porque o campo não é do movimento e mudaria o contrato do `run`.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o desenho da tabela do 01.3 (README do `board`, "Dados", já previa os três campos nesses itens), o ADR 0028 e o achado 7 do inventário; o `gsi1` projeta todos os atributos (`projection_type = "ALL"` no módulo `dynamodb-table`).

### 01.22: Como os campos se gravam

- **Opções**: 1) comandos de política por campo, `PUT` e `DELETE` em `{ws}/cards/{id}/legacy-process`, `.../legacy-step-of` e `{ws}/boards/{id}/legacy-bindings`, com o objeto JSON no corpo, `If-Match` opcional, `Idempotency-Key`, revisão nova e um caso de uso por intenção e agregado (`StoreCardLegacy`, `ClearCardLegacy`, `StoreBoardLegacy`, `ClearBoardLegacy`, com o campo como parâmetro): ganha o modelo do ADR 0037 (política com valor é `PUT` e `DELETE`) e a gravação do motor sem `412` por mudança alheia; perde 6 rotas. 2) campos no `PATCH` do cartão e do quadro: perde porque o ADR 0037 deixa o `PATCH` só para texto descritivo e exige `If-Match`, e o motor grava a cada passo da execução. 3) uma rota só com os dois campos do cartão: perde porque o motor grava a execução e a etapa em momentos e cartões diferentes.
- **Escolhida**: 1 (recomendada).
- **Por quê**: ADR 0037, "Comandos"; `CardPolicy` e `BoardPolicy` já fazem a leitura, a conferência opcional da revisão e as 3 tentativas. A gravação muda a revisão de propósito: o cartão é gravado inteiro nos outros comandos, e uma gravação sem revisão nova perderia o campo para o comando que leu antes.

### 01.22: Fatos dos campos de transição

- **Opções**: 1) fatos próprios (`LegacyFact`: `card.legacy-stored.v1`, `card.legacy-cleared.v1`, `board.legacy-stored.v1`, `board.legacy-cleared.v1`), só com o nome do campo, só na outbox e sem histórico: ganha a regra "todo comando produz fato" (a `Change` sem fato não grava) e o histórico sem um registro por passo do motor; perde itens de outbox a cada gravação (com TTL de 7 dias). 2) fatos de cartão (`CardFact`): perde porque cada passo da execução viraria registro permanente do histórico, que já tem os registros do processo dentro do `legacyProcess` (achado 8). 3) o valor inteiro no fato: perde porque levaria até 256 KB a cada evento, que o serviço nem lê.
- **Escolhida**: 1 (recomendada).
- **Por quê**: `Change` ("Sem fatos, nada mudou e nada é gravado"), o `CommandRecords` (só o `CardFact` vai ao histórico) e o achado 8 do inventário; o `board-consumer` só reage a `card.moved.v1` e `card.archived.v1` (`OutboxFacts`) e ignora os tipos novos. Catálogo atualizado no ADR 0037.

### 01.22: Teto de cada campo

- **Opções**: 1) 128 KB no `legacyProcess`, 4 KB no `legacyStepOf` e 256 KB no `legacyBindings`, em bytes do JSON compacto em UTF-8: ganha folga de cerca de 2 vezes sobre a execução com o log no limite e o item do cartão e a transação de 20 cartões abaixo dos limites do DynamoDB; perde a execução que passar de 128 KB, que o painel terá de podar. 2) um teto só de 64 KB: perde porque a execução com o log no limite já chega perto disso. 3) um teto só perto dos 400 KB: perde porque o item do cartão tem outros campos e a transação de 20 cartões passaria dos 4 MB.
- **Escolhida**: 1 (recomendada).
- **Por quê**: medido no `seed/boards.json` do mock: a maior execução tem 4,3 KB, cada entrada do log cerca de 210 bytes e o `RUN_LOG_LIMIT` é 300 (`shared/process/run.ts`), cerca de 63 KB só de log; os roteiros de um quadro somam até 16,6 KB nas amostras, com o roteiro maior de 8,2 KB (`seed/process-definitions.json`), e o `legacyBindings` repete o roteiro em cada vínculo; o `stepOf` tem 39 bytes. Limites conferidos no 01.3: 400 KB por item e 4 MB por transação; o ADR 0023 (5 MiB por corpo) não pesa. Com os tetos, 22 cartões de 140 KB somam cerca de 3,1 MB.

### 01.22: Recusa acima do teto

- **Opções**: 1) `413 legacy_field_too_large`, código novo no `BoardError`: ganha o status exato (o corpo do `PUT` é o próprio valor) e o mesmo critério do `attachment_too_large` do ADR 0036; perde um código a mais no contrato. 2) `400 invalid_input` com o campo em `fields`, como o título longo: ganha nenhum código novo; perde porque o corpo inteiro é o valor recusado, e o painel distingue melhor o excesso de tamanho da entrada malformada.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o `ErrorMapper` já traduz o `attachment_too_large` em 413 (`CONTENT_TOO_LARGE`), e a convenção do `rest-errors` (ADR 0034) é o código estável do núcleo com o status no mapper do serviço; o valor que não é objeto continua `400 invalid_input`.

### 01.22: Formato do valor e como ele volta

- **Opções**: 1) só objeto JSON, guardado como o texto compacto do valor que chegou e devolvido como o mesmo valor JSON (o número passa como o painel o escreve, em ponto flutuante): ganha o esquema `JsonObject` no OpenAPI e o JSON sempre válido no item; perde os espaços do texto original. 2) qualquer valor JSON: perde porque os três campos são objetos no painel (`ProcessRun`, `CardStepLink`, os vínculos) e o contrato ficaria sem tipo. 3) o texto do corpo como chegou, sem passar pelo Jackson: perde porque um texto inválido gravado quebraria a resposta.
- **Escolhida**: 1 (recomendada).
- **Por quê**: `board.ts` do painel (`process?: ProcessRun`, `stepOf?: CardStepLink`) e o `mp.openapi.schema` do `JsonNode` no `application.properties`; o painel é JavaScript, e os números dele já são de ponto flutuante, que ida e volta mantêm.

### 01.22: Cópia, arquivo e restauração

- **Opções**: 1) a cópia não leva os campos, o cartão arquivado recusa a gravação (`409 conflict`), e arquivar e restaurar os mantêm: ganha o comportamento do painel e a regra de que o arquivado não muda; perde a gravação do motor num cartão arquivado. 2) aceitar a gravação no arquivado: perde a regra "o cartão arquivado não muda" do README.
- **Escolhida**: 1 (recomendada).
- **Por quê**: `card-tree-copy.ts` do painel ("sem processo, etapa, bloqueadores nem histórico"), o `CardPolicy` (`CardLookup.requireLive`) e o README do `board`, "Arquivo".

### 01.22: Componente novo no Card e no Board

- **Opções**: 1) componente `legacy` (`LegacyFields`) no fim do `Card` e do `Board`, com um construtor de conveniência sem ele, e os 22 pontos do `Card`, os 9 do `Board` e os fakes que reconstroem o agregado passando o campo adiante: ganha os cerca de 140 usos nos testes sem mudança e a retirada na 03 limitada ao componente e ao construtor; perde o risco de um código novo usar o construtor curto e perder o campo, coberto pelo teste que confere os campos depois de renomear, mover, arquivar e restaurar. 2) acrescentar o componente em todos os usos: perde porque muda cerca de 40 arquivos de teste por um campo que sai na 03.
- **Escolhida**: 1 (recomendada).
- **Por quê**: contados 87 usos de `new Card(` e 56 de `new Board(`; o `Card` já tinha construtores de conveniência (sem relações, sem bloqueadores). O teste `LegacyStateTest` cobre o risco.

### 01.22: Gravação do legacyBindings no quadro

- **Opções**: 1) o `legacyBindings` entra na atualização da configuração do quadro (`BoardConfigurationUpdate`) só quando muda, com `SET` ou `REMOVE`: ganha as outras configurações sem reenviar até 256 KB e o item nunca reescrito inteiro; perde uma comparação a mais. 2) sempre no `SET`, como as etiquetas: perde porque cada renomeação reenviaria o campo inteiro.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o `BoardConfigurationUpdate` já monta a expressão à mão para não reescrever o item (`nextNumber` e `cardCount`), e a criação de cartão só soma no quadro (`ADD`), sem tocar no campo.

### 01.22: Teste no teto e o servidor de eventos simulado

- **Opções**: 1) o teto do `legacyStepOf` (4 KB) e as recusas acima do teto nos testes de recurso, e os valores no teto do `legacyProcess` e do `legacyBindings` no `flociTest`, que roda no runtime container: ganha a suíte do `board` passando e o teto conferido de ponta a ponta no Floci; perde o `legacyProcess` no teto no `test`. 2) o `legacyProcess` no teto no teste de recurso: perde porque a resposta acima de cerca de 8 KB fica sem tamanho no `MockHttpEventServer` do runtime Lambda, e o cliente espera 30 s (medido: `SocketTimeoutException`, o mesmo do 01.20).
- **Escolhida**: 1 (recomendada).
- **Por quê**: a falha medida na primeira rodada e o registro do 01.20; o teto em bytes também está no `LegacyFieldsTest` do núcleo.

### 01.22: IAM e serverless.yml

- **Opções**: 1) as 7 rotas novas nos eventos da função e nenhuma ação nova na role: ganha a role do mesmo tamanho; perde nada. 2) uma rota coringa: perde a lista explícita de rotas do `serverless.yml`.
- **Escolhida**: 1 (recomendada).
- **Por quê**: conferido à mão (o Floci não confere IAM): a leitura do histórico usa `Query` na tabela, e os campos de transição gravam pelo `TransactWriteItems` com `PutItem` (cartão) e `UpdateItem` (quadro), ações que a role já tem.

### 01.23: Base do diff do OpenAPI

- **Opções**: 1) o `origin/main` (`a9181c4`), o merge-base da branch, onde a entrega começou (o commit seguinte, `fa70294`, é o primeiro da entrega): ganha a comparação com o contrato que existia antes da entrega; perde nada. 2) a `main` local (`84557c9`): perde porque está atrás do remoto e nem tem o `board`. 3) o primeiro commit da branch: perde porque já traz mudanças da entrega.
- **Escolhida**: 1 (recomendada).
- **Por quê**: `git merge-base HEAD origin/main` = `a9181c4`; `git ls-tree main -- apps/backend/board` vazio. Resultado: o contrato da base tinha 1 caminho e 1 operação (`GET {ws}/boards`); o de agora tem 49 caminhos e 72 operações, com 71 operações novas, nenhuma removida e a de listagem mantida (com `cursor`, `400`, `500` e os itens tipados). As 72 batem uma a uma com os eventos `httpApi` do `serverless.yml`; só o `GET /health` fica fora do OpenAPI. Todas são rotas `/v1/workspaces/{workspaceId}/...` desta entrega.

### 01.23: Desencontros entre a resposta declarada e a devolvida

- **Opções**: 1) corrigir nas anotações dos recursos e regenerar pelo build: a leitura do quadro declara `BoardDetailsResponse`; `409` em `DELETE done-column`, `PUT` e `DELETE rules/{rule}` e no `PATCH` do cartão (chave reaproveitada e disputa); `400` no `DELETE` do tipo do cartão (sem `Idempotency-Key`); `500` na leitura do histórico: ganha o contrato fiel com uma fonte só; perde nada. 2) editar o YAML à mão: perde no build seguinte.
- **Escolhida**: 1 (recomendada).
- **Por quê**: ADR 0031 (OpenAPI gerado do código). A varredura comparou o tipo de retorno de cada método com o esquema do `2xx`, os códigos de método e de classe com os cabeçalhos aceitos e o que o núcleo lança; o `412` dos `POST` de coluna e de tipo ficou, porque a transação disputada (`TransactionConflict`) responde `412` nesses comandos sem novas tentativas (`CommandRecords.disputedOr`). O `ErrorResponse` já trazia `fields`, e o `Idempotency-Key` e o `If-Match` já saíam como cabeçalhos do pedido.

### 01.23: Campos que podem vir `null`

- **Opções**: 1) `@Schema(nullable = true)` nos componentes que o serviço devolve `null` (`doneColumnId`, `legacyBindings`, `wip`, `typeId`, `dueDate`, `assigneeId`, `parentId`, `archived`, `legacyProcess`, `legacyStepOf`, `mediaType`, `size`, `url`, `causationId` e os `nextCursor`): ganha o tipo com `null` (`["string","null"]` ou `anyOf` com `null`), sem mudar a resposta; perde 20 anotações. 2) tirar os `null` da resposta (`NON_NULL` no Jackson): perde porque muda o que o painel e os testes leem hoje. 3) deixar: perde porque um validador do contrato recusaria a resposta real.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o Jackson do Quarkus escreve `null` por padrão (sem `quarkus.jackson.serialization-inclusion`), e o e2e vai conferir as respostas contra o OpenAPI; o smallrye-openapi 4.3.5 gerou as duas formas, conferidas no YAML.

### 01.23: O `ETag` como cabeçalho da resposta

- **Opções**: 1) declarar o cabeçalho uma vez em `components.headers` de um `META-INF/openapi.yaml`, que o Quarkus junta ao gerado, e referenciá-lo nas 56 respostas `2xx` que levam a revisão (`@Header(ref = Revisions.ETAG)`): ganha o cabeçalho no contrato com uma linha por resposta; perde um arquivo estático. 2) o cabeçalho escrito por inteiro em cada resposta: perde em repetição. 3) só na descrição, como estava: perde porque o contrato não diz que o cabeçalho existe.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o guia do Quarkus ("Loading OpenAPI Schema From Static Files": o documento servido junta o arquivo estático ao gerado) e o YAML conferido (`$ref: '#/components/headers/ETag'` nas 56). As respostas escolhidas são as que já diziam "revisão no ETag", feitas pelos `reply` que chamam `tag(...)`.

### 01.23: Esquema de segurança do OpenAPI

- **Opções**: 1) `quarkus.smallrye-openapi.security-scheme=jwt` (`http`, `bearer`, `JWT`): ganha um documento OpenAPI 3.1 válido e fiel ao `Authorization: Bearer`; perde nada. 2) o `openIdConnect` deduzido do OIDC com `openIdConnectUrl` por configuração: perde porque o endereço muda por ambiente e entraria no arquivo versionado. 3) deixar: perde porque o documento é recusado pelo validador.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o `@seriousme/openapi-schema-validator` (do catálogo, que o e2e vai usar) recusava o documento por falta de `openIdConnectUrl` (o mesmo acontece no `access`, fora desta entrega); com a opção 1, o documento passa.

### 01.23: Quais mensagens ganham esquema

- **Opções**: 1) só os eventos de integração `card.created.v1` e `card.moved.v1`: ganha o que tem consumidor fora do serviço; perde nada. 2) todos os fatos da outbox: perde porque congela o modelo interno em cerca de 46 esquemas sem consumidor.
- **Escolhida**: 1 (recomendada).
- **Por quê**: ADR 0037 ("Fatos e eventos" e a alternativa recusada "Todo fato como evento de integração"); o "e demais" do passo se lê pelo ADR, e os registros do 01.21 e do 01.22 já deixavam os fatos novos fora de `packages/contracts`.

### 01.23: O autor no envelope

- **Opções**: 1) gravar o `actor` no item de outbox, no envelope, ao lado do `occurredAt`, e exigi-lo no esquema: ganha o que o ADR 0037 promete ("os dois levam o autor"); perde uma linha no `CommandRecords`. 2) esquema sem o autor: perde porque contradiz o ADR e o `run` não saberia se o movimento foi de uma pessoa ou de uma política. 3) autor opcional: perde porque o produtor sempre o tem.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o `CommandRecords` tirava a `Occurrence` do corpo ("que o envelope já leva"), mas o envelope só levava o workspace, o agregado e o instante; o item de histórico já gravava o `actor`. Mudança compatível: os itens antigos sem o campo expiram em 7 dias e nenhum consumidor os lê. ADR 0032 (envelope) e ADR 0037 atualizados.

### 01.23: O corpo do evento: objeto ou texto

- **Opções**: 1) `body` como objeto JSON na mensagem, com os campos do fato: ganha o corpo validado pelo esquema, como o ADR 0032 descreve; perde o publicador ter de ler o texto da outbox. 2) `body` como o texto JSON, como a outbox grava: perde porque o esquema não validaria o conteúdo.
- **Escolhida**: 1 (recomendada).
- **Por quê**: ADR 0032 ("mais o corpo validado pelo esquema"); o texto da outbox é detalhe de armazenamento do DynamoDB. O exemplo inválido `body-as-text.json` fixa a diferença.

### 01.23: Envelope repetido ou referenciado

- **Opções**: 1) o envelope inteiro em cada esquema, com um teste que confere que ele é o mesmo em todos: ganha cada arquivo lido sozinho pelo Java (como recurso) e pelo Go (copiado); perde repetição. 2) `$ref` para um arquivo comum: perde porque cada validador precisaria resolver referências entre arquivos (mapeamento de `$id` no `networknt`, cópia junto no Go).
- **Escolhida**: 1 (recomendada).
- **Por quê**: ADR 0031 ("um arquivo por mensagem e versão" e a leitura por linguagem); são dois esquemas, e o teste do envelope pega a divergência.

### 01.23: Rigor dos esquemas

- **Opções**: 1) objeto aberto (sem `additionalProperties: false`), identificadores como texto não vazio, `aggregateVersion` e `number` inteiros a partir de 1, `type` e `origin` fixos, `occurredAt` com `format: date-time` só como anotação e um `pattern` de instante UTC, sem tetos de tamanho: ganha a evolução compatível do ADR 0031 e a mesma resposta no Ajv e no `networknt`; perde a recusa de campo a mais. 2) objeto fechado: perde porque o campo opcional novo quebraria o consumidor com o esquema antigo. 3) `format` conferido (com `ajv-formats`): perde porque traz dependência nova e o `networknt` trata `format` como anotação por padrão na 2020-12.
- **Escolhida**: 1 (recomendada).
- **Por quê**: ADR 0031 ("Compatível: acrescentar campo opcional na mesma versão"); o `validateFormats: false` segue o validador do `backoffice-mock` (`src/contract.mjs`); o `pattern` cobre o `Instant.toString()` do `Authorship`, com ou sem fração.

### 01.23: Gerador e forma do projeto `contracts`

- **Opções**: 1) `@nx/js:library packages/contracts --bundler=none --unitTestRunner=vitest --linter=eslint`, com `project.json` e tags `type:lib` e `scope:shared`: ganha o projeto TypeScript do setup de solução (referência no `tsconfig.json`, `typecheck` inferido, Vitest e ESLint como o `tools/serverless`); perde ajustes no que o gerador escreve. 2) pasta com `project.json` à mão e `.mjs`, como o `backoffice-mock`: perde porque projeto novo nasce de gerador (`AGENTS.md` da raiz). 3) o `lib-java` do plugin local: perde porque o projeto não é Java.
- **Escolhida**: 1 (recomendada).
- **Por quê**: `AGENTS.md` da raiz ("Projeto ou lib nova nasce de um gerador do Nx") e `docs/guides/nx-tarefas.md` (`pnpm nx g @nx/js:lib packages/my-lib`); dry-run antes. Desfeito do que o gerador escreveu: a reformatação do `nx.json` e do `eslint.config.mjs` da raiz e um `targetDefaults.test` com `^build` sem filtro, que passaria a valer para os testes Go e Java (contra o `AGENTS.md`, que limita o `^build` ao `@nx/vitest`); o exemplo gerado deu lugar à conferência.

### 01.23: O target `validate`

- **Opções**: 1) `node src/check-contracts.ts`, pelo Node 24, que roda TypeScript apagando os tipos (`erasableSyntaxOnly`), com a conferência num arquivo só e os testes Vitest sobre as mesmas funções: ganha o `validate` no CI (`nx affected -t validate`) sem dependência nova; perde um arquivo de cerca de 360 linhas, porque o Node não troca `.js` por `.ts` num import relativo. 2) `validate` como outro nome do `test`: perde a conferência própria. 3) `ajv-cli`: perde porque é dependência nova e não confere nomes nem exemplos.
- **Escolhida**: 1 (recomendada).
- **Por quê**: Node 24.16.0 conferido (`node arquivo.ts` roda e `import.meta.main` existe); `ci.yml` já roda `nx affected -t ... validate`. A conferência cobre o nome `<nome>.v<n>.json`, `$schema`, `$id`, `type`, a compilação no `Ajv2020` estrito e os exemplos válidos e inválidos.

### 01.23: Ajv

- **Opções**: 1) o `ajv` do catálogo (`8.20.0`), com `catalog:` no `package.json` do projeto: ganha a versão que o repositório já usa; perde nada. 2) outra versão: perde porque não há mais nova.
- **Escolhida**: 1 (recomendada).
- **Por quê**: `pnpm-workspace.yaml` (`ajv: 8.20.0`); `pnpm view ajv version` = `8.20.0`, `dist-tags.latest` = `8.20.0`, `time.modified` = `2026-04-24`. O `ajv-formats` não entrou (decisão acima).

### 01.23: Validar na saída do `board` agora ou no publicador

- **Opções**: 1) a leitura dos esquemas como recurso e a validação com o `networknt` entram no publicador, com o barramento e o primeiro consumidor (o `run`): ganha a validação onde o evento sai do serviço, como o ADR 0032 descreve, sem custo no comando; perde a conferência do produtor até lá. 2) validar agora, no `CommandRecords`, a cada comando: perde latência na transação de todo comando por eventos que ainda não saem do serviço, e o `networknt` entraria na lib `board-persistence` com lock e checksums. 3) um teste do Java contra o esquema agora: perde porque pede a mesma dependência e o recurso no Gradle para um contrato sem consumidor.
- **Escolhida**: 1 (recomendada).
- **Por quê**: ADR 0037 (publicado no barramento quando ele existir) e ADR 0032 (o publicador lê a outbox); até lá, o `CommandRecordsTest` fixa o envelope gravado e os exemplos do `contracts` seguem a forma da outbox, com o `body` como objeto.

### 01.23: Cobertura do TypeScript de `packages/` no Sonar

- **Opções**: 1) acrescentar `packages/**/test-output/vitest/coverage/lcov.info` no `sonar.javascript.lcov.reportPaths` e `packages` na correção dos caminhos do lcov do `sonar.yml`: ganha a cobertura do `contracts` no gate; perde nada. 2) deixar: perde porque o Sonar contaria o código novo do `contracts` com 0%.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o `sonar.yml` já roda o `test` do `contracts` com cobertura (ele entra na lista `ts`), mas o lcov só era lido em `apps` e `tools`; `bash tools/lint-actions.sh` passou.

### 01.24: O que reimplantar e em que ordem

- **Opções**: 1) implantar os três, na ordem `access`, `board` e `board-consumer`: ganha a rota do membro no `access` antes de o `board` consultá-la e o consumidor com a mesma lib `board-persistence` da API; perde cerca de 17 s de deploy do consumidor. 2) só o `access` e o `board`, deixando o `board-consumer` como estava: perde porque a função dele era de antes das relações, dos campos de transição e do `actor` na outbox, e o movimento do pai grava o cartão inteiro, sem os atributos que o build antigo não conhece. 3) o `board` antes do `access`: perde porque o `board` chamaria um `access` sem `GET /workspaces/{id}/members/{personId}`, e pôr o responsável responderia erro.
- **Escolhida**: 1 (recomendada).
- **Por quê**: `lambda get-function` antes do deploy: `access-local-handler` de 04/12 08:44 UTC (a rota do membro é do commit `01ad27e`, de 06/12), `board-local-handler` de 03/12 (a rota mínima da entrega 00) e `board-consumer-local-stream` de 06/12 04:35 UTC, antes dos commits `98334dc` (relações), `b63c1a3` (campos de transição no item) e `10e67dc` (`actor`); o movimento grava o cartão inteiro (`BoardTable.put`, README do `board`, "Movimento"). O `serverless.yml` do `board` monta o endereço do `access` com o id da API dele. Depois do deploy, o mapeamento do stream continuou o mesmo (`Enabled`, `LATEST`, o ARN do stream da tabela recriada).

### 01.24: Como o smoke obtém o token

- **Opções**: 1) pessoa descartável no Cognito do Floci, no grupo `platform-admins`, com o login de código com PKCE de `infra/terraform/scripts/cognito-code-login.sh`, como o smoke do `access`: ganha o token que o BFF obteria e o script que já existe; perde nada. 2) `AdminInitiateAuth` com usuário e senha: perde porque a rule `services-bff` proíbe chamada de login própria de um provedor, e o token sairia por outro caminho que o do painel. 3) usuário fixo de teste: perde porque seria credencial versionada (rule `security`).
- **Escolhida**: 1 (recomendada).
- **Por quê**: `apps/backend/access/scripts/smoke-local.sh` e o smoke anterior do `board` já faziam assim; o grupo é preciso para criar o workspace no `access` (`POST /workspaces`, só para quem administra a plataforma, README do `access`).

### 01.24: Workspace do smoke

- **Opções**: 1) criar a cada execução um workspace pelo `POST /workspaces` do `access` e pôr a pessoa como membro com o papel `Administrador`: ganha o `board` lendo a permissão do `access` de verdade e um membro para o responsável; perde três chamadas ao `access`. 2) um id sem workspace no `access`, como o `smoke-workspace` do smoke anterior: perde porque toda escrita responderia `403`, já que o `GET /me` não traz o workspace. 3) um workspace fixo, reaproveitado: perde o isolamento entre execuções e deixa dado no Floci.
- **Escolhida**: 1 (recomendada).
- **Por quê**: ADR 0033 (a permissão vem do `access` a cada comando, e a outra pessoa é conferida no membro); README do `access` (quem administra a plataforma recebe todos os workspaces no `/me`, mas só é membro depois do `PUT .../members/{personId}`, e o membro é o que o responsável exige).

### 01.24: O que o smoke cobre além do pedido

- **Opções**: 1) o pedido (quadro, colunas, cartões e movimento, com status e corpo) mais o que só o ambiente implantado prova: o responsável conferido no `access` (o membro entra, quem não participa recebe `400`), o anexo binário de ida e volta pelo API Gateway com os bytes e os cabeçalhos intactos, o pai levado à conclusão pelo `board-consumer` com o autor `system` no histórico, a mesma `Idempotency-Key` repetida e o `ETag`: ganha a ligação real entre as três funções e o API Gateway do Floci em 47 conferências, em 17 a 19 s; perde nada que a suíte já não cubra. 2) só o pedido: perde a prova do endereço do `access` pelo DNS do Floci, do base64 da resposta binária e do mapeamento do stream, que nenhum teste local alcança. 3) todas as rotas: perde porque repetiria o `@QuarkusTest` e o `flociTest` e deixaria o smoke em minutos e mais frágil.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o Registro deixou para este passo a resposta binária na Lambda (01.17), o pai acompanhando os filhos pela rota (01.18b) e o `board` implantado chamando o `access` de verdade (01.20). Ficam fora, cobertos pelo `flociTest` contra a mesma tabela e pela conferência na tela: limite de WIP, revisão velha, arquivo, cópia, relações, etiquetas, checklist, comentários e campos de transição.

### 01.24: Tamanho do anexo no smoke

- **Opções**: 1) 500 KB (512.000 bytes, o teto) de bytes aleatórios, conferidos pelo SHA-256: ganha o maior envio permitido (cerca de 683 KB em base64) e a maior resposta binária passando pelo API Gateway e pela Lambda, com todos os valores de byte; perde cerca de 0,6 s por execução. 2) 64 KB aleatórios: ganha meio segundo; perde a prova no teto. 3) um arquivo de texto: perde porque texto não exercita o base64 da resposta binária.
- **Escolhida**: 1 (recomendada).
- **Por quê**: ADR 0036 (teto de 500 KB, download como `application/octet-stream`); medido no Floci: envio de 554 a 764 ms e download de 56 a 221 ms no teto; a primeira execução, com 64 KB, também passou.

### 01.24: Como esperar o board-consumer

- **Opções**: 1) ler o cartão pai pela rota a cada 1 s, até 30 s, e conferir no histórico dele o `card.moved.v1` com `actor` `system`: ganha o efeito visto como o painel o veria, sem depender do formato do log; perde até 30 s quando falha. 2) pausa fixa: perde porque seria lenta ou frágil (o primeiro lote depois do deploy soma o cold start da função). 3) procurar o log `Parent card followed its children` da função: perde porque amarra o smoke ao texto do log e ao CloudWatch do Floci.
- **Escolhida**: 1 (recomendada).
- **Por quê**: Registro do 01.18b (o pai na conclusão cerca de 1 s depois); medido: 2.118 ms com a função fria (o Quarkus partiu em 0,768 s) e de 1.065 a 2.108 ms com ela quente; o log mostra o Floci entregando um lote por segundo (`Stream batch handled` de segundo em segundo).

### 01.24: Limpeza dos dados do smoke

- **Opções**: 1) tirar o anexo pela rota (o `DELETE` apaga também o objeto) e apagar o resto direto: os itens da tabela do `board` com `pk` começando por `WS#<ws>#` (a varredura do `flociTest`), as versões e os marcadores de exclusão do bucket com o prefixo `<ws>/`, a partição do workspace e a pessoa na tabela do `access` (como o smoke dele) e a pessoa no Cognito: ganha o Floci limpo a cada execução; perde nada. 2) deixar os dados: perde porque cada execução somaria um workspace na lista de quem administra a plataforma, que já está perto do limite do `listsEveryWorkspaceForThePlatformAdmin` do `access` (Registro do 01.20). 3) rotas novas de exclusão de cartão e de workspace: perde porque seriam capacidades de domínio fora da entrega (o cartão é arquivado, e o quadro com cartões recusa a exclusão).
- **Escolhida**: 1 (recomendada).
- **Por quê**: o `cardCount` conta os arquivados e sustenta o `board_has_cards` (README do `board`, "Contadores"), então nenhuma rota tira o quadro do smoke; o `access` não tem `DELETE` de workspace nem de pessoa. Conferido depois das execuções: nenhum item na tabela do `board`, nenhuma versão no bucket, nenhum workspace `Smoke board` nem pessoa no `access` e nenhum usuário `board-smoke` no Cognito. Os arquivos temporários ficam num `mktemp -d`, sem exclusão, como no smoke do BFF e no `cognito-code-login.sh`.

### 01.24: Como medir o cold start e a resposta

- **Opções**: 1) a primeira chamada depois do deploy (o `time_total` do `curl`) com o `started in` do log de cada função, e a resposta quente em 6 chamadas por rota com um script descartável, fora do smoke: ganha os números sem mudar o smoke; perde a medida automática a cada execução. 2) imprimir o tempo de cada chamada no smoke: perde porque o smoke viraria medição, e a saída mudaria a cada execução. 3) as métricas da Lambda no CloudWatch do Floci: perde porque o Floci 2.6.0 não as publica.
- **Escolhida**: 1 (recomendada).
- **Por quê**: conferido no Floci: `cloudwatch list-metrics --namespace AWS/Lambda` vazio e nenhuma linha `REPORT` nos logs das funções. Os números estão no Registro do plano (01.24).

### 01.24: IAM conferida à mão

- **Opções**: 1) nada muda: a role do `board` tem as ações que o código chama (`GetItem`, `Query` e, dentro da `TransactWriteItems`, `Put`, `Update`, `Delete` e `ConditionCheck`; `PutObject`, `GetObject` e `DeleteObject` no bucket), e a do `board-consumer`, as do movimento (`GetItem`, `Query`, `PutItem` e `ConditionCheckItem`): ganha o privilégio mínimo como está; perde nada. 2) acrescentar ações por precaução (`BatchGetItem`, `Scan`, `ListBucket`): perde o privilégio mínimo (rule `security`) sem uso no código.
- **Escolhida**: 1 (recomendada).
- **Por quê**: busca nas chamadas do SDK em `packages/board-persistence`, `apps/backend/board/src/main` e `apps/backend/board/consumer/src/main` (só `getItem`, `query`, `transactWriteItems`, `putObject`, `getObject` e `deleteObject`; as ações da transação montadas em `BoardTable`, `DynamoCards`, `DynamoCardTypes` e `DynamoBoards`); o movimento do consumidor só monta `Put` e `ConditionCheck`. O Floci não aplica IAM, então a conferência é esta leitura.

### 01.24: Prazo do board para o access frio

- **Opções**: 1) subir o prazo de resposta do REST Client do `access` de 2 s para 5 s, em todos os stages: ganha o primeiro pedido depois de uma pausa respondendo, com duas consultas por comando (o responsável) no pior caso em 12 s, bem abaixo dos 29 s da função e dos 10 s que o BFF espera hoje pela API do painel; perde 3 s a mais de espera antes do `500` quando o `access` está fora do ar. 2) 10 s, como o BFF espera pelo `access`: ganha a mesma folga; perde porque duas consultas no pior caso (22 s) mais a transação chegam perto dos 29 s e passam dos 10 s do BFF, que desistiria antes. 3) prazo por stage (5 s só no `local`): ganha os 2 s na AWS, onde o build é nativo; perde porque é mais um parâmetro para um stage que ainda não existe, e o Floci deixaria de exercitar o valor da AWS. 4) deixar 2 s e registrar: perde porque a conferência pela tela bateria em "Erro interno" depois de cada pausa de cerca de 5 min.
- **Escolhida**: 1 (recomendada).
- **Por quê**: medido no Floci com o `access` sem container (o Floci tira o container parado depois de `FLOCI_SERVICES_LAMBDA_CONTAINER_IDLE_TIMEOUT_SECONDS`, padrão 300, na documentação do Floci; aqui, depois de 331 s): dois `GET .../boards` seguidos responderam `500` em 2.019 e 2.020 ms (`IllegalStateException` "o access não respondeu com as permissões da pessoa", log `request_failed`), porque o segundo pedido achou o primeiro container do `access` ainda partindo e o Floci abriu outro, também frio; o terceiro respondeu `200` em 42 ms. A partida a frio do `access` leva cerca de 2,7 s (o Quarkus parte em 1,5 a 1,6 s). O BFF segue o mesmo critério (`accessTimeout` em `apps/backend/backoffice-bff/cmd/backoffice-bff/main.go`: "o prazo cobre a partida a frio dele"). O teste novo `AccessClientDeadlineTest` fixa as duas condições (acima da partida a frio medida; duas consultas abaixo dos 29 s). Depois da correção, implantada, com o `access` de novo sem container (330 s), o primeiro `GET .../boards` respondeu `200` em 2.183 ms e os seguintes em 39 ms.

### 01.25: Lista explícita de padrões ou prefixo com conferência

- **Opções**: 1) lista explícita de método e caminho, um padrão do `http.ServeMux` por operação do contrato, com os mesmos nomes de parâmetro do OpenAPI: ganha o que o BFF já faz no `access` e nas definições de processo, a recusa por padrão (o que não está na lista não chega ao `board`), o `405`/`404` sem código próprio e o padrão da rota no log (`route`); perde 72 linhas a manter junto do contrato. 2) prefixo `/panel-api/v1/workspaces/{workspaceId}/` com conferência própria do método e do caminho contra uma tabela: ganha uma rota só no mux; perde porque reescreve à mão o casamento de caminho que o `ServeMux` do Go 1.22 já faz, e o log passa a mostrar só o prefixo. 3) prefixo sem conferência: perde porque faria do BFF um proxy aberto para qualquer rota do `board` (README do BFF: "o BFF não é um proxy aberto").
- **Escolhida**: 1 (recomendada).
- **Por quê**: `cmd/backoffice-bff/access_routes.go` e `panel_api_routes.go` já usam a lista explícita; o contrato do `board` tem 72 operações em 49 caminhos, todas sob `/v1/workspaces/{workspaceId}` (lidas de `apps/backend/board/openapi/openapi.yaml`), todas da entrega e usadas pela tela, sem rota só sistêmica.

### 01.25: Como conferir a lista contra o contrato do board

- **Opções**: 1) teste Go que lê o `openapi.yaml` do `board` com um leitor de linhas (sem biblioteca de YAML) e compara as duas listas nos dois sentidos, com o arquivo nos `inputs` do target `test` do BFF no `project.json`: ganha a divergência pega no `nx affected` e no CI, sem dependência nova, e o cache do Nx invalidado quando o contrato muda; perde o acoplamento do teste a um arquivo de outro projeto e a sobrescrita dos `inputs` inferidos pelo plugin. 2) tabela fixa das rotas no teste, conferida à mão uma vez: perde porque a rota nova do `board` só apareceria quebrando a tela. 3) `gopkg.in/yaml.v3` para ler o contrato: ganha um leitor completo; perde porque é dependência nova para ler duas indentações fixas (rule `reuse-before-build`).
- **Escolhida**: 1 (recomendada).
- **Por quê**: o OpenAPI gerado pelo Quarkus tem os caminhos em duas colunas e os métodos em quatro (conferido no arquivo); o teste falha também se não ler nenhuma operação, para o formato não mudar em silêncio. `pnpm nx show project backoffice-bff --json` confirmou os `inputs` mesclados (os quatro inferidos e o contrato).

### 01.25: BOARD_BASE_URL obrigatória ou opcional

- **Opções**: 1) obrigatória, lida em `loadConfig` com as outras e validada na partida, como a `ACCESS_BASE_URL`: ganha a falha cedo, com a lista do que falta, e nenhuma tela do quadro sem destino; perde o BFF local sem o `board` implantado. 2) opcional, como a `PANEL_API_BASE_URL`, sem registrar as rotas quando vazia: perde porque o quadro sem destino responderia `404` em vez de impedir a partida, e o `board` é o dono do quadro desde esta entrega.
- **Escolhida**: 1 (recomendada).
- **Por quê**: `AGENTS.md` de `apps/backend` ("leia o ambiente em um ponto do entrypoint, valide na partida e falhe cedo se faltar item obrigatório"); ADR 0030 (um destino por serviço, lido do SSM `board/api/base-url`). No Floci, o `serverless.yml` monta o endereço com `board/api/id`, como o do `access`, e o `scripts/local-env.sh` lê `board/api/base-url`.

### 01.25: Cabeçalhos repassados e onde fica a lista

- **Opções**: 1) uma lista de permissão só, no `internal/relay`, para os três destinos: na ida, `If-Match`, `If-None-Match` e `Idempotency-Key`, o `Content-Type` e o `Accept` do painel (sem eles, `application/json`) e o `X-Request-Id` (o transporte que já existe); na volta, `Content-Type`, `ETag`, `Location` (sob `/panel-api`), `Content-Disposition`, `X-Content-Type-Options` e `Cache-Control`: ganha uma regra só e um lugar só para conferir; perde nada, porque o `access` e o mock ignoram o que não usam. 2) lista por destino, passada ao `relay.NewClient`: ganha o mínimo exato por serviço; perde porque é mais configuração para a mesma regra ("o que uma API de domínio entende"). 3) manter o `Accept` e o `Content-Type` fixos em JSON: perde porque o download do anexo (`@Produces(APPLICATION_OCTET_STREAM)` em `CardAttachmentsResource.download`) responderia `406` ao `Accept: application/json`.
- **Escolhida**: 1 (recomendada).
- **Por quê**: smoke do `board` (download sem `Accept: application/json`); Registro do 01.17 e do 01.24 (os quatro cabeçalhos do download); 01.23 (o `board` não manda `Location`, e o `ETag` sai em 56 respostas). O `Cache-Control` do serviço vale sobre o `no-store` do BFF só quando o serviço o manda (hoje, só o download, com `no-store`). Cookie, `Authorization` do navegador, cabeçalhos de salto e `Set-Cookie` do serviço ficam fora por construção (o pedido ao serviço é montado do zero).

### 01.25: X-Request-Id na resposta

- **Opções**: 1) em toda resposta do BFF, no middleware `assignRequestID`: ganha a correlação da resposta sem erro com o log do BFF, em um ponto só; perde nada (o id já sai no corpo de erro). 2) só nas respostas do repasse: perde porque espalha a mesma regra pelo `writeReply`. 3) não devolver: perde a correlação das respostas de sucesso, pedida no passo.
- **Escolhida**: 1 (recomendada).
- **Por quê**: `runtime.go` já escolhe o id (o da invocação da Lambda, o `X-Request-Id` do painel ou um gerado) e o manda ao serviço (`forward_request_id.go`). Na Lambda, o corpo de erro do `board` traz o id da invocação dele (`ErrorReplies.requestId` da lib `rest-errors`), e o `board` recebe o id do BFF no `X-Request-Id`; no container, os dois coincidem.

### 01.25: Tetos de corpo no repasse do board

- **Opções**: 1) pedido até 1 MiB e resposta até 5 MiB: ganha folga de cerca de 50% sobre o maior pedido legítimo (anexo de 500 KB em base64 no JSON, cerca de 683 KB; campo de transição de 256 KB), a memória da função protegida e, mesmo com o corpo em base64 no evento da Lambda, menos de 1,4 MB; a resposta cobre a página de cartões com os campos de transição, abaixo dos 6 MB da Lambda; perde que o arquivo acima de cerca de 768 KiB (que passa de 1 MiB em base64 no JSON) recebe o `413 payload_too_large` do BFF, e não o `413 attachment_too_large` do `board`, que responde ao que fica entre 500 KB e esse tamanho. 2) 5 MiB nos dois sentidos, como no ADR 0023: ganha o mesmo número das definições de processo; perde porque o teto foi dimensionado para o documento inteiro com anexos, que não existe mais no `board`, e deixa um pedido de 5 MiB ocupar a função. 3) 768 KiB: perde porque fica só cerca de 15% acima do anexo no teto.
- **Escolhida**: 1 (recomendada).
- **Por quê**: ADR 0036 (teto de 500 KB, envio em base64 no JSON); Registro do 01.22 (campos de transição de 128 KB no cartão e 256 KB no quadro); o `access` já segue o critério do teto justo (`accessMaxRequestBytes`, 64 KiB). O painel confere o tamanho antes de enviar; os dois `413` dizem "grande demais". As definições de processo mantêm 5 MiB (documento inteiro), com o comentário reescrito.

### 01.25: Prazo da chamada ao board

- **Opções**: 1) 10 s, como o `access` e a API do painel: ganha a partida a frio do `board` e do `access` juntos (cerca de 5,5 s no 01.24; medido neste passo pela Lambda do BFF, com o BFF, o `board` e o `access` frios depois de 340 s sem uso: 5,2 s no primeiro pedido e 43 e 31 ms nos seguintes) e o pior caminho do BFF (chamar, renovar o token no provedor, até 5 s, e chamar de novo) em 25 s, abaixo dos 29 s da função; perde o comando cujo `board` espera duas consultas lentas ao `access` (até 5 s cada), que o BFF abandona com `502` (o comando tem `Idempotency-Key`, e repetir devolve o recibo). 2) 15 s: ganha esse caso raro; perde porque o pior caminho do BFF chega a 35 s, acima dos 29 s da função. 3) 5 s: perde porque fica abaixo da partida a frio dos dois juntos.
- **Escolhida**: 1 (recomendada).
- **Por quê**: Registro do 01.24 (o `board` frio em cerca de 3,2 s; com o `access` frio, cerca de 5,5 s; prazo do `board` para o `access` de 5 s); `providerTimeout` de 5 s em `main.go`. O teste `TestBoardTimeoutCobreAPartidaAFrioEFicaAbaixoDoLimiteDaFuncao` fixa as duas condições.

### 01.25: Erro do BFF para a rota fora da lista

- **Opções**: 1) uma rota de reserva por prefixo de repasse (`/access/` e `/panel-api/`) que responde `404 not_found` no corpo comum `{"error":{...}}`, também para o método que a lista não tem: ganha o painel lendo todo erro do BFF no mesmo formato; perde o `405` com `Allow` do `ServeMux`. 2) deixar o `404 page not found` e o `405` em texto do `ServeMux`: perde porque o cliente do painel receberia um erro do BFF fora do formato comum. 3) reserva que distingue `404` de `405`: perde porque reescreve o casamento de rota do mux para um caso que é erro de programação do cliente.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o passo pede "o erro do próprio BFF no formato comum"; `AGENTS.md` de `apps/backend` (corpo de erro HTTP com `code` estável). Os padrões com método e caminho continuam mais específicos que a reserva, então nada da lista muda de dono (testes de tabela das 72 rotas e das recusadas).

### 01.25: Corpo binário na Lambda: como conferir

- **Opções**: 1) teste Go pelo `httpadapter.NewV2` com 500 KB de bytes fixos que não formam UTF-8 (download em base64 e envio com `IsBase64Encoded`), e a rota do `board` declarada no API Gateway do BFF para o smoke repetir envio e download na Lambda implantada, com o SHA-256: ganha a prova no CI e a prova no Floci, pelo API Gateway, pelo `aws-lambda-go-api-proxy` e pelo endereço `localhost.floci.io` do `board`; perde uma rota a mais no API Gateway. 2) só o teste Go: perde a conferência do API Gateway do Floci e do `BOARD_BASE_URL` implantado, que nenhum teste local alcança. 3) só o smoke: perde a prova no CI.
- **Escolhida**: 1 (recomendada).
- **Por quê**: `core/responsev2.go` do `aws-lambda-go-api-proxy` v0.16.2 (`GetProxyResponse` põe em base64 o corpo que não passa em `utf8.Valid`) e `core/requestv2.go` (`EventToRequest` decodifica o corpo com `IsBase64Encoded`), lidos no cache de módulos; medido: o smoke conferiu na Lambda a lista, o envio de 500 KB e o download com os mesmos bytes e os quatro cabeçalhos.

### 01.25: Rota do board no API Gateway do BFF

- **Opções**: 1) `ANY /panel-api/v1/workspaces/{proxy+}`, com a lista conferida no BFF: ganha uma linha no `serverless.yml`, sem repetir as 72 rotas; perde que o API Gateway entrega à função também o que a lista recusa (o BFF responde `404`). 2) as 72 rotas explícitas, como o `serverless.yml` do `board`: perde porque duplica a lista do BFF num segundo lugar. 3) `/panel-api/{proxy+}` e `/access/{proxy+}`: perde porque leva à Lambda rotas que ela não atende (as definições de processo, sem destino na Lambda) e muda o `access`, fora do passo.
- **Escolhida**: 1 (recomendada).
- **Por quê**: conferido no Floci 2.6.0: depois do deploy, `get-routes` mostrou `ANY /panel-api/v1/workspaces/{proxy+}`, e a função respondeu `401 unauthenticated` sem sessão, `404 not_found` fora da lista e no método `PUT` da lista de quadros. O ADR 0023 foi atualizado: `/access/*` e as definições de processo seguem só no modo HTTP, e nada roteia na borda.

### 01.25: Código do erro com o board fora do ar

- **Opções**: 1) `board_unavailable` ("Não foi possível falar com o serviço de quadros agora"), log `board_relay_failed`: ganha o destino no código e no log, como o `access_unavailable`; perde nada. 2) reaproveitar `panel_api_unavailable`: perde porque esconde qual serviço falhou, e o painel precisaria de um código por destino quando houver `process`, `run` e `task`.
- **Escolhida**: 1 (recomendada).
- **Por quê**: `unavailableReply` em `relay_routes.go` já é por destino; ADR 0030 (um destino por serviço).

### 01.25: O que o smoke do BFF cobre e com que sessão

- **Opções**: 1) a sessão real do smoke (login com PKCE pelo BFF, pessoa descartável no grupo `platform-admins`) e um workspace criado pelo próprio BFF (`POST /access/workspaces`): lista, quadro com `ETag` e chave repetida, coluna, cartão, `412` do `board`, anexo de 500 KB com SHA-256 e os quatro cabeçalhos, `413 attachment_too_large`, `404 not_found` do BFF (fora da lista e `/panel-api/boards`), remoção do anexo e, com os mesmos cookies, lista, envio e download na Lambda: ganha o caminho painel, BFF, `board` e `access` de ponta a ponta, nos dois runtimes, em 33 conferências novas; perde alguns segundos por execução (a execução inteira, com o `go build` e a Lambda recém-implantada fria, levou 43 s). 2) token direto do `cognito-code-login.sh`, sem o login do BFF: perde porque pularia o cookie, que é o que o repasse lê. 3) só a lista de quadros: perde a prova do binário e dos cabeçalhos.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o smoke já tinha a sessão e o pote de cookies; quem administra a plataforma recebe todos os workspaces, com as permissões, no `/me` (README do `access`), então o `board` autoriza sem membro. Ficam fora, cobertos pelo smoke do `board` e pelo `flociTest`: WIP, movimento, responsável e o consumidor.

### 01.25: Limpeza dos dados do smoke do BFF

- **Opções**: 1) as mesmas funções do smoke do `board` (itens do `board` com `pk` `WS#<ws>#`, versões do bucket com o prefixo do workspace e a partição do workspace no `access`), copiadas para o smoke do BFF: ganha o Floci sem o workspace a cada execução; perde cerca de 30 linhas repetidas entre os dois scripts. 2) um script de limpeza compartilhado entre os smokes: ganha uma cópia só; perde porque muda o smoke do `board`, fora do passo. 3) não limpar: perde porque cada execução somaria um workspace na lista de quem administra a plataforma, perto do limite do teste do `access` (Registro do 01.20).
- **Escolhida**: 1 (recomendada).
- **Por quê**: decisão "Limpeza dos dados do smoke" do 01.24. Conferido depois das execuções: nenhum item na tabela do `board`, nenhuma versão nem marcador no bucket, nenhum workspace `Smoke BFF` e nenhum usuário `bff-smoke` no Cognito. O perfil da pessoa no `access`, que o `GET /me` da sessão registra, já ficava antes deste passo (6 perfis `bff-smoke` no Floci): fica como achado, fora do passo.

### 01.25: ADR e rule

- **Opções**: 1) atualizar o ADR 0023 (rotas, cabeçalhos, tetos por destino, rota no API Gateway, gatilho de revisão) e manter a rule `services-bff`: ganha o ADR descrevendo a decisão em vigor, como pede a rule `process-enforcement`; perde nada, porque a regra do BFF (sessão, tradução e composição; sem decisão de permissão) não mudou. 2) ADR novo para o repasse do `board`: perde porque o repasse é o do ADR 0023, com outro destino, e o ADR 0030 já decidiu um destino por serviço. 3) acrescentar à rule a lista explícita: perde porque é detalhe do BFF, já no README dele.
- **Escolhida**: 1 (recomendada).
- **Por quê**: rule `process-enforcement` ("ADR descreve a decisão em vigor e o estado atual"); ADR 0030 (destino por serviço); rule `services-bff` (o BFF não confere permissão nem WIP, o que segue igual).

### 01.26: Divisão do passo em duas partes

- **Opções**: 1) o passo inteiro numa execução: ganha uma entrega só; perde porque não cabe (a tela do quadro tem cerca de 15 mil linhas fora do `model`, 49 arquivos de teste de tela a migrar e 72 operações no contrato). 2) parte 1 com a camada abaixo da tela (o cliente das rotas de quadro, coluna e cartão com movimento, as mensagens dos `code`, a leitura paginada e os comandos por intenção na porta, testados com o serviço simulado na porta) e parte 2 com as demais capacidades e a troca da tela: ganha a fronteira natural da porta, sem quebrar a tela, o modo do navegador nem o e2e; perde porque a tela segue gravando o documento até a parte 2. 3) parte 1 com o cliente e a tela do núcleo, parte 2 com as demais capacidades: ganha a tela usável antes; perde porque a tela usa o `BoardCommands` inteiro, e trocar só parte dos comandos deixaria os outros gravando o documento que o BFF já não serve (`404` desde o 01.25) ou sem gravar, em silêncio.
- **Escolhida**: 2 (recomendada).
- **Por quê**: o pedido autoriza dividir por uma fronteira natural; a porta é a fronteira que o inventário já desenha (`board-store.ts` e `workspace-store.ts`, "ganham o adaptador por comandos"); a rule `frontend-delivery` exige a tela na mesma entrega (a 01), e a parte 2 a entrega dentro dela.

### 01.26: Forma da porta por comandos

- **Opções**: 1) acrescentar `BoardCommandStore` e `WorkspaceCommandStore` nos mesmos arquivos das portas, ao lado das formas de documento, que saem na 01.28: ganha não tocar a tela, os adaptadores do navegador nem os testes na parte 1; perde dois formatos por um tempo. 2) trocar `BoardStore` e `WorkspaceStore` por uma união documento ou comandos: perde porque obriga a tela e o `useBoardStorage` a estreitar o tipo já agora. 3) manter a porta igual e traduzir a diferença entre dois quadros em comandos no `save(board)`: perde porque as regras continuariam rodando no navegador (critério de aceite "nenhuma regra de quadro roda mais no navegador"), a intenção seria adivinhada pelo estado e a reação `parentFollowsChildren` sairia duas vezes (no navegador e no `board-consumer`).
- **Escolhida**: 1 (recomendada).
- **Por quê**: inventário do plano (as portas ficam e ganham o adaptador; os adaptadores de documento e do navegador saem na 01.28); ADR 0037 (um comando por intenção).

### 01.26: Cliente das rotas: onde e com que forma

- **Opções**: 1) `src/shared/api/board-api.ts` (quadro, colunas e políticas) e `card-api.ts` (cartões), com `board-routes.ts` comum, um método por intenção sobre o `HttpClient` do painel, e `PATCH` e `Idempotency-Key` acrescentados ao `HttpClient`: ganha o padrão do `access-api.ts`, arquivos abaixo de ~300 linhas e o lugar dos extras da parte 2 (`card-api.ts`); perde nada relevante. 2) um `send(command)` genérico com tabela de rotas: perde o tipo da resposta por comando e a leitura. 3) cliente gerado do OpenAPI (`openapi-fetch` ou semelhante): perde porque é dependência nova sem necessidade (rule `reuse-before-build`) e não traz a tradução de erro nem a sessão expirada que o cliente do painel já tem.
- **Escolhida**: 1 (recomendada).
- **Por quê**: `AGENTS.md` do painel (`fetch` só em `src/shared/api`, erro como valor `ApiResult`); `http-client.ts` já trata tempo limite, corpo de erro, `ETag` no formato `"<inteiro>"` e `If-Match`; rule `file-size-limits`.

### 01.26: Prazo do cliente acima dos 10 s do BFF

- **Opções**: 1) `PANEL_API_TIMEOUT_MS` de 15 s para toda a `/panel-api`: ganha mostrar o `502 board_unavailable` do BFF, com o `code`, em vez do tempo esgotado do próprio painel; perde 5 s a mais de espera antes de desistir. 2) 15 s só no cliente do `board`: perde porque o mesmo BFF responde as definições de processo com o mesmo prazo de 10 s. 3) 30 s: perde porque segura a tela tempo demais sem ganho, já que o BFF desiste em 10 s.
- **Escolhida**: 1 (recomendada).
- **Por quê**: Registro do 01.25 ("o BFF espera até 10 s pelo `board`, e o cliente do painel hoje desiste em 10 s"); ADR 0023 (prazo por destino); teste novo em `panel-api.spec.ts` confere que aos 10 s a chamada ainda espera.

### 01.26: Texto dos erros pelo code

- **Opções**: 1) tabela do painel por `code` (`board-errors.ts`) com os 19 `code` do `board` e do BFF, os campos de `fields` juntados ao texto do `invalid_input` e do `invalid_card_fields`, o `401` como sessão expirada e, para `code` desconhecido, a mensagem padrão do painel pelo tipo de falha: ganha texto PT-BR estável e testado; perde manter a tabela quando o serviço ganhar um `code`. 2) mostrar a `message` do serviço, como o `accessErrorMessage` faz: perde porque o Escopo pede "erro com a mensagem do `code`" e o texto do serviço é de diagnóstico, sem compromisso de tela.
- **Escolhida**: 1 (recomendada).
- **Por quê**: Escopo do plano (seção Painel); `BoardError.Code` e `ErrorMapper.java` do `board` (lista dos `code`); Registro do 01.25 (códigos do BFF); `problem.ts` passou a ler os `fields` do corpo comum.

### 01.26: Ocupação no 409 column_wip_limit

- **Opções**: 1) no `409`, reler o quadro e montar "Em andamento está com 3 de 3 cartões. Seu cartão continua em A fazer." com o `cardCount` e o `wip.limit` da coluna de destino lidos agora e a coluna de origem do cartão na tela; sem a releitura, o texto do `code`: ganha número atual sem mudar o backend; perde uma leitura a mais no caminho da recusa. 2) usar a contagem que a tela já tem: perde porque pode estar velha (outra pessoa moveu). 3) mudar o `board` para mandar os detalhes no corpo do erro: perde porque mexe no contrato, no `rest-errors` e no BFF fora deste passo.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o corpo HTTP não leva os `details()` do `BoardError` (o `ErrorMapper` só escreve `code`, `message` e `fields`, conferido no código); fica como achado para o contrato. Texto do Escopo e da proposta (seção 6).

### 01.26: Fila de intenções e efeito na hora

- **Opções**: 1) uma intenção de cada vez, na ordem pedida, com o efeito provável na tela (mover, reordenar, renomear, editar o texto e as políticas da coluna e do quadro), desfeito se o serviço recusar; criar e remover esperam a resposta: ganha ordem garantida (criar e depois mover o mesmo cartão), revisões coerentes e arrastar sem espera; perde a soma das latências numa sequência longa de ações. 2) enviar em paralelo: perde a ordem e cria `412` entre comandos do mesmo recurso. 3) esperar o serviço em tudo: perde o arrastar fluido.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o `serial-writer` do painel já envia um por vez; ADR 0037 (uma intenção, um comando); é o serviço quem dá o id e confere permissão e WIP (rule `security`).

### 01.26: Chave da intenção e nova tentativa

- **Opções**: 1) a chave (`crypto.randomUUID()`) nasce quando a intenção entra na fila; a falha passageira (rede, tempo esgotado, 5xx, inclusive o `502 board_unavailable`) para a fila no status `failed`, e `retry()` reenvia a mesma chave; a recusa (4xx) descarta a intenção e devolve o texto; nos comandos da lista de quadros, a tela pode mandar a chave dela para repetir a mesma ação: ganha a idempotência do ADR 0037 e a decisão com a pessoa; perde a fila parada até a pessoa pedir. 2) repetir sozinho com espera crescente: perde porque a pessoa não vê o problema, e o painel já tem "Tentar de novo" na gravação. 3) chave nova a cada tentativa: perde a idempotência (a repetição criaria outro cartão).
- **Escolhida**: 1 (recomendada).
- **Por quê**: pedido do passo ("repetida nas tentativas da mesma ação"); ADR 0037 (`Idempotency-Key` em todo comando de escrita); rule global de engenharia (repetir só o que é idempotente).

### 01.26: If-Match em quais comandos

- **Opções**: 1) as edições (`PATCH` do quadro, da coluna e do cartão) e as exclusões (`DELETE` do quadro e da coluna) levam a revisão lida; o movimento e os comandos de política vão sem ela: ganha a proteção da edição concorrente sem recusar o movimento de um cartão que só mudou de texto; perde nada, porque as barreiras do movimento (WIP, trava, bloqueio) ficam no serviço. 2) `If-Match` em todos: perde porque o movimento e as políticas responderiam `412` a qualquer mudança paralela. 3) em nenhum: perde o critério de aceite "dois editores que salvam a mesma revisão recebem um sucesso e um conflito recuperável".
- **Escolhida**: 1 (recomendada).
- **Por quê**: README do `board` (`If-Match` opcional no movimento, no arquivo e nas políticas); Registro do 01.25; critérios de aceite do plano.

### 01.26: O que reler no 412

- **Opções**: 1) na edição do cartão, reler o cartão; na coluna e no quadro, reler o quadro com as colunas, mantendo os cartões já lidos; nos dois casos, a intenção volta recusada com "faça a mudança de novo": ganha a tela com a versão atual e a decisão com a pessoa; perde refazer à mão. 2) reler o quadro inteiro com todas as páginas: perde custo e a posição de leitura de cada coluna. 3) reler e reenviar sozinho: perde porque gravaria por cima da mudança da outra pessoa.
- **Escolhida**: 1 (recomendada).
- **Por quê**: Escopo do plano ("`412` recarrega o cartão"); critério de aceite do conflito recuperável. Na lista de quadros, o `412` da renomeação e da exclusão relê o quadro para a próxima tentativa sair com a revisão nova.

### 01.26: Leitura paginada por coluna

- **Opções**: 1) a abertura lê o quadro (colunas na ordem do serviço) e a primeira página de cada coluna, 4 colunas por vez; a situação fica em `BoardLane.page` (`loading`, `ready` com `hasMore`, `failed` com o texto) e o total em `BoardLane.cardCount`, e `loadMore(columnId)` lê a página seguinte ou de novo a primeira depois da falha: ganha os estados por coluna do Escopo e a contagem do WIP sem ter todos os cartões; perde o modelo da tela com dois campos a mais. 2) ler todas as páginas na abertura: perde o propósito da paginação. 3) ler a coluna só quando ela aparece: perde porque a visão em colunas mostra todas juntas.
- **Escolhida**: 1 (recomendada).
- **Por quê**: Escopo ("carregando por coluna (paginação)"); rule `performance` (paginar e paralelo com limite); `board.ts` é "painel, muda" no inventário.

### 01.26: Lista de quadros vazia e revisões divididas

- **Opções**: 1) a porta por comandos devolve a lista como o serviço a tem, inclusive vazia (sem criar quadro padrão, como o adaptador do documento fazia), lendo até 20 páginas, e divide um caderno de revisões entre a lista e os quadros abertos: ganha o estado vazio do Escopo ("Nenhum quadro neste espaço") e a renomeação com a revisão que as políticas acabaram de mudar; perde nada. 2) criar um quadro padrão na lista vazia: perde porque criar é ação de quem tem `boards:create`, e o Escopo pede a ação de criar na tela vazia. 3) um caderno por adaptador: perde porque a renomeação depois de uma política daria `412`.
- **Escolhida**: 1 (recomendada).
- **Por quê**: Escopo (estado vazio com ação de criar se `boards:create`); README do `board` (políticas e `PATCH` mudam a mesma revisão do quadro).

### 01.26: Kit de teste na porta

- **Opções**: 1) `board-service-test-kit.ts`: o serviço simulado em memória atrás das interfaces do cliente (quadros, colunas e cartões, revisão, limite rígido, coluna travada, recibo da mesma chave, páginas e falha pedida por método): ganha testes do adaptador sem `fetch` e reaproveitáveis pela tela na parte 2; perde reproduzir parte da regra do serviço no teste. 2) simular o `fetch` com o JSON do contrato: perde porque esse é o teste do cliente, já coberto pelos specs dele com o `apiResponse`. 3) MSW: perde porque é dependência nova.
- **Escolhida**: 1 (recomendada).
- **Por quê**: rule `testing-conventions` (mock só na porta, preferindo um fake simples); inventário ("um kit novo simula as rotas do `board` na porta").

### 01.26: Forma da porta da tela (`BoardCommands`) nesta parte

- **Opções**: 1) manter o `BoardCommands` como está e mudá-lo na parte 3, junto com os chamadores, quando o `use-board.ts` passar a implementá-lo sobre o `BoardCommandStore`: ganha a tela, o adaptador do documento e os testes de hoje intactos; perde deixar para a parte 3 a lista das mudanças de forma. 2) mudar já os retornos síncronos (`addLane`, `addCard`, `duplicateCard`, `createLabel`, `createCardType`, `convertChecklistItem`, `duplicateCardTree`, `addBlocker` e os de processo) para `Promise`: perde porque obriga a mudar os cerca de 20 chamadores e os testes de tela agora, com o adaptador do documento ainda em uso, e a parte 3 os mudaria de novo. 3) criar uma segunda porta de tela: perde porque duplica o contrato que a parte 3 vai trocar.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o pedido desta parte proíbe trocar a tela e manda manter o adaptador do documento com os testes de hoje; a porta por comandos (`BoardCommandStore`) já cobre tudo, e a mudança de forma do `BoardCommands` é consequência da troca do adaptador (contagem de chamadores conferida com `grep` nos 13 métodos de retorno síncrono). O que muda fica listado no Registro, para a parte 3.

### 01.26: Clientes das capacidades novas

- **Opções**: 1) um arquivo por capacidade em `src/shared/api` (`card-details-api.ts`, `card-tree-api.ts`, `card-extras-api.ts`, `legacy-api.ts`, `board-catalog-api.ts`, com `card-extras-contract.ts`), cada um com a própria interface, e `CardApi` e `BoardApi` estendendo essas interfaces, com o `createX` espalhando os clientes: ganha arquivos abaixo de 300 linhas, o `PanelApi` sem campo novo e os testes que montam o `PanelApi` sem mudança; perde a leitura de uma interface espalhada em seis arquivos. 2) tudo em `card-api.ts` e `board-api.ts`: perde porque passariam de 600 linhas. 3) um campo novo no `PanelApi` por capacidade: perde porque obriga a mudar todos os testes que montam o `PanelApi`.
- **Escolhida**: 1 (recomendada).
- **Por quê**: decisão "Cliente das rotas: onde e com que forma" (o lugar dos extras); rule `file-size-limits`; `AGENTS.md` do painel (`fetch` só em `src/shared/api`).

### 01.26: Download do anexo

- **Opções**: 1) método `download(path)` no `HttpClient`, com o mesmo tempo limite e a mesma tradução de erro, que lê o corpo como `Blob`, pede `application/octet-stream` (com JSON de menor peso para o corpo de erro) e tira o nome do `Content-Disposition`, primeiro do `filename*` em UTF-8 (RFC 8187) e depois do `filename`: ganha um só lugar com `fetch` e a sessão expirada também no download (o `withSessionExpiry` embrulha os dois); perde um método a mais na interface. 2) `fetch` direto no cliente dos anexos: perde a tradução de erro e o tempo limite. 3) abrir o endereço do arquivo numa aba: perde o nome do arquivo e mostra a falha como página.
- **Escolhida**: 1 (recomendada).
- **Por quê**: a rota do arquivo só produz `application/octet-stream` (`@Produces` em `CardAttachmentsResource.java`; pedir só JSON daria `406`); o `ContentDisposition.java` do `board` escreve `filename` em ASCII e `filename*` em UTF-8; `AGENTS.md` do painel (falha como valor, `fetch` só em `src/shared/api`).

### 01.26: Envio do arquivo anexado

- **Opções**: 1) a intenção `add-attachment` recebe o nome e a `data:` URL que a tela já lê com o `FileReader`; o adaptador separa o tipo de mídia (sem parâmetros) e o base64, confere os 512.000 bytes pelo tamanho do base64, sem decodificar, e recusa antes do envio com o texto do `413 attachment_too_large`; o endereço que não é `data:` vira o link: ganha a tela de hoje sem mudança no envio e nenhuma chamada perdida com arquivo grande; perde aceitar só `data:` URL em base64 (a outra é recusada como `invalid_input`). 2) a intenção recebe os bytes (`Uint8Array`) e o painel codifica em base64: perde porque a tela teria de ler o arquivo de outro jeito e o painel ganharia um codificador. 3) mandar sem conferir e esperar o `413`: perde uma ida ao serviço com até cerca de 683 KB de corpo.
- **Escolhida**: 1 (recomendada).
- **Por quê**: `attachment-file-input.tsx` já usa `readAsDataURL`; README do `board` (teto de 512.000 bytes depois de decodificado, tipo de mídia `type/subtype`); ADR 0036; a constante `ATTACHMENT_MAX_BYTES` fica no cliente, com o porquê.

### 01.26: Campos por tipo na porta

- **Opções**: 1) a tela recebe e manda `CardFieldDefinition[]` (nome, rótulo, tipo, data, opções, valor inicial, obrigatório) e os valores como `string`, `number` ou `boolean`; o adaptador traduz o recorte de JSON Schema 2020-12 nos dois sentidos (`card-type-fields.ts`), e a recusa `422 invalid_card_fields` volta no desfecho com os `fields`, para o formulário marcar cada campo: ganha a porta na língua da tela e o JSON Schema só no adaptador; perde a tradução, que precisa acompanhar o recorte. 2) passar o esquema cru à tela: perde porque a tela teria de entender JSON Schema. 3) o `422` só como texto: perde a marcação por campo.
- **Escolhida**: 1 (recomendada).
- **Por quê**: ADR 0035 e README do `board` (o recorte: `type`, `title`, `format: date`, `enum`, `default`, `required`, `additionalProperties: false`); rule `reuse-before-build` (porta na língua do domínio); `problem.ts` já lê os `fields`.

### 01.26: Leituras à parte do quadro

- **Opções**: 1) porta `BoardReadings` dentro do `BoardCommandStore` (`readings`), com o arquivo do quadro, as relações, os comentários (paginados), os anexos, o download e o histórico (paginado) de um card, lidos quando a tela pede, e as pessoas do espaço: ganha a abertura do quadro sem essas leituras e um só objeto para a tela; perde a tela ter de pedir cada uma. 2) carregar tudo no cartão ao abrir o quadro: perde porque multiplica as leituras por cartão e o serviço não devolve esses itens na lista. 3) uma porta separada do `BoardCommandStore`: perde porque a tela precisaria de dois objetos com o mesmo escopo.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o contrato do `board` tem rotas próprias para cada item (OpenAPI); rule `performance` (selecionar só o que usa, paginar); o card mostra só as contagens (`attachmentCount`, `relatedCardIds`, `children`).

### 01.26: Nomes das pessoas

- **Opções**: 1) os membros do `GET /access/workspaces/{id}`, pela porta `people` do `BoardServiceApi` (que o `AccessApi` do painel já satisfaz), lidos uma vez por quadro aberto e de novo depois de uma falha; o autor, quem anexou, quem agiu e o responsável aparecem pelo nome, `system` como "Regra do quadro" e quem saiu como "Pessoa fora do espaço": ganha o responsável por `personId` e um nome para cada id; perde uma leitura do `access` por quadro aberto. 2) o nome gravado no fato (`card.assigned.v1`): perde porque só esse fato guarda o nome. 3) mandar o `board` devolver os nomes: perde porque muda o contrato do serviço, que guarda só o id (ADR 0033).
- **Escolhida**: 1 (recomendada).
- **Por quê**: README do `access` (`GET /workspaces/{id}` com os membros); README do `board` ("quem mostra o nome o procura nos membros do workspace"); o painel chama o `access` pela própria origem (`/access/*`).

### 01.26: Frase do histórico

- **Opções**: 1) `model/fact-text.ts`, uma frase por tipo de fato (`card.*.v1`) montada do `body`, com os nomes atuais de coluna, tipo e pessoa e a frase neutra para o fato desconhecido; o `activity-text.ts` fica como está até a retirada, porque a tela do documento ainda o usa: ganha as mesmas frases de hoje onde o fato traz o mesmo dado e nenhuma quebra na tela atual; perde dois arquivos de frase até a retirada. 2) traduzir o fato no `CardActivity` de hoje e reaproveitar o `activityText`: perde porque o fato não traz o título antigo, os nomes de coluna nem o dos campos, e o tipo teria de ganhar variantes. 3) mostrar o `type` cru: perde a leitura pela pessoa.
- **Escolhida**: 1 (recomendada).
- **Por quê**: README do `board` ("a frase e os nomes de coluna e de tipo são do painel"); inventário do plano (`activity-text.ts`, "painel"); corpo de cada fato conferido nos `record` de `CardFact.java` e na gravação em `CommandRecords.body` (Jackson, sem a ocorrência).

### 01.26: O que reler depois da resposta

- **Opções**: 1) cada resposta aceita diz o que reler, a partir do quadro de antes: o pai na tela, depois de criar filho, mover, trocar o pai, converter item, copiar e arquivar (a contagem dos filhos muda a revisão dele); as colunas, depois de arquivar; o quadro inteiro, depois de restaurar e de copiar card com filhos (os cartões que voltam não vêm na resposta); o card, depois de anexar e de tirar anexo: ganha a tela e as revisões coerentes sem reler tudo; perde uma leitura a mais nesses comandos. 2) reler o quadro inteiro depois de todo comando: perde o custo e a posição de leitura das colunas. 3) não reler: perde porque a próxima edição do pai daria `412`, e a contagem de filhos e a de anexos ficariam velhas.
- **Escolhida**: 1 (recomendada).
- **Por quê**: README do `board` (a contagem de filhos "muda também a revisão do pai"; restaurar e copiar levam os descendentes; anexar muda a revisão do cartão); decisão "O que reler no 412" (manter as páginas lidas); o card que não está na tela não é relido (`withKnownCard`).

### 01.26: If-Match nos comandos novos

- **Opções**: 1) a revisão vai só no `PATCH` e no `DELETE` do tipo de cartão (revisão do tipo) e da etiqueta do quadro (revisão do quadro, que o serviço devolve no corpo e no `ETag` da etiqueta), além do `PATCH` do cartão com os campos; os comandos de política do cartão, os campos do tipo, os anexos e os campos de transição vão sem ela: ganha a proteção da edição concorrente onde o serviço a exige; perde nada. 2) em todos: perde porque recusaria com `412` mudanças que não se sobrepõem.
- **Escolhida**: 1 (recomendada).
- **Por quê**: decisão "If-Match em quais comandos"; README do `board` (`PATCH` e `DELETE` exigem o `If-Match`; nas rotas de comando de política ele é opcional; a etiqueta usa a revisão do quadro, conferido em `BoardLabelResponse.java`); a leitura do quadro passou a anotar a revisão de cada tipo.

### 01.26: Efeito na hora das intenções novas

- **Opções**: 1) mostrar na hora as edições que não dependem do serviço para existir (etiqueta do cartão, prazo e cumprido, responsável, item marcado, tipo e campos do cartão, nome e cor da etiqueta e do tipo); criar, remover, arquivar, restaurar, copiar, pai, bloqueio, relação, anexo, comentário e campos de transição esperam a resposta: ganha o mesmo critério da parte 1; perde a espera nessas ações. 2) mostrar tudo na hora: perde porque o id é do serviço e as recusas (ciclo, limite, membro) viriam depois de a tela mostrar o contrário.
- **Escolhida**: 1 (recomendada).
- **Por quê**: decisão "Fila de intenções e efeito na hora" (criar e remover esperam a resposta); README do `board` (as recusas de pai, bloqueio, relação e responsável).

### 01.26: Arquivo do quadro na porta

- **Opções**: 1) a leitura do arquivo devolve `ArchiveEntry` de um cartão só (o cartão escolhido no arquivamento, com a coluna de onde saiu e a data do `archived`), e restaurar é a intenção `restore-card` com o id dele; não há exclusão definitiva: ganha o modelo de tela de hoje (`ArchiveEntry`) sem os descendentes, que o serviço restaura junto; perde o `deleteArchived` da tela, que a parte 3 tira. 2) ler os descendentes de cada entrada: perde porque o serviço lista só os arquivados escolhidos e não tem rota dos descendentes.
- **Escolhida**: 1 (recomendada).
- **Por quê**: README do `board` (a página do arquivo "sem os descendentes que saíram com eles"; só o cartão que foi arquivado é restaurado); Registro da parte 1 ("não há exclusão definitiva de cartão no serviço").

### 01.26: Campos de transição na porta

- **Opções**: 1) intenções na língua da tela: `card-process` (a `ProcessRun` ou `null`), `card-step-of` (o `CardStepLink` ou `null`) e `legacy-bindings` (os inícios automáticos e os roteiros); o `legacyBindings` guarda `{ startBindings, processes }`, as mesmas chaves que o documento usava, e os dois vazios tiram o campo; a leitura usa os leitores de hoje (`processCardData`, `toStartBinding`, `toProcesses`): ganha o motor do navegador lendo e gravando o mesmo formato até a 03; perde nada. 2) objeto JSON cru na intenção: perde porque a tela montaria o formato. 3) outro formato para o `legacyBindings`: perde os leitores prontos.
- **Escolhida**: 1 (recomendada).
- **Por quê**: ADR 0028 (campos opacos, lidos e gravados pelo motor do navegador até o `run`); inventário (`stored-process.ts` e `stored-bindings.ts`, "transição"); README do `board` (guardar o mesmo valor e tirar o ausente respondem `200` sem gravar).

### 01.26: Contagens do serviço no cartão da tela

- **Opções**: 1) o `BoardCard` ganha `children` (total e concluídos), `relatedCardIds`, `attachmentCount` e `fields`, e o `BoardCardType` ganha `fields` e `cardCount`, todos opcionais e só no cartão lido do serviço: ganha o progresso dos filhos, os selos e o formulário dos campos sem ler todos os cartões; perde o modelo com campos que o adaptador do documento não preenche. 2) a tela contar a partir dos cartões lidos: perde porque, com a leitura paginada, a tela não tem todos os cartões.
- **Escolhida**: 1 (recomendada).
- **Por quê**: `board.ts` é "painel, muda" no inventário; decisão "Leitura paginada por coluna"; README do `board` (`children` com `total` e `done`, `relatedCardIds`, `attachmentCount`).

### 01.26: Divisão do adaptador em módulos

- **Opções**: 1) dividir pela responsabilidade: `board-reads.ts` (as leituras do quadro, saídas do adaptador), `intent-refusal.ts` (a recusa), `board-readings.ts` (as leituras à parte), `intent-acceptance.ts` (tipos e respostas aceitas), um arquivo de envio por capacidade (`layout-`, `card-`, `card-extra-` e `catalog-intent-requests.ts`) com o despachante em `intent-requests.ts`, e `service-cards.ts` e `service-catalog.ts` ao lado de `service-board.ts`: ganha arquivos perto de 300 linhas e sem ciclo de import; perde mais arquivos. 2) acrescentar tudo aos arquivos da parte 1: perde porque `command-board-store.ts` e `intent-requests.ts` passariam de 500 linhas.
- **Escolhida**: 1 (recomendada).
- **Por quê**: rule `file-size-limits`; Biome com `noImportCycles` como erro (`AGENTS.md` da raiz); o Registro da parte 1 já apontava o `command-board-store.ts` acima da referência.

### 01.26: Modo do navegador do quadro até o 01.28

- **Opções**: 1) manter o modo do navegador compilando e funcionando com a forma nova da porta até o 01.28: ganha a tela e os testes de tela de hoje valendo (o quadro na memória e no `localStorage` é o que 59 arquivos de teste de tela, com 9.740 linhas, renderizam, 26 deles pelo `localStorage`); custa mover o adaptador do documento para `use-document-board.ts` (cerca de 130 linhas) e devolver `Promise` nos 12 comandos que criam ou esperam, em 8 módulos de `commands/`; perde manter duas implementações da porta da tela por mais um passo. 2) antecipar do 01.28 a retirada do modo do navegador: ganha uma implementação só; perde porque obrigaria a migrar já os 59 arquivos de teste de tela para o kit da porta (o quadro na memória também é o adaptador do documento) e a mandar para a lixeira cerca de 800 linhas de fontes do navegador, além de deixar o `AGENTS.md` do painel (os dois modos) errado até o 01.28.
- **Escolhida**: 1 (recomendada).
- **Por quê**: custo medido com `grep` e `wc -l` (59 specs de tela, 9.740 linhas; 26 com `localStorage`; fontes do navegador com cerca de 800 linhas); `AGENTS.md` do painel ("os dois modos precisam continuar funcionando") e ADR 0028 (a retirada é do 01.28); a forma nova da porta vale para os dois adaptadores.

### 01.26: Divisão da parte 3

- **Opções**: 1) uma parte só com a troca da tela inteira: perde porque não coube (a forma nova da porta, a tela do serviço, o motor de processos traduzido em comandos e a migração dos testes já somam cerca de 60 arquivos). 2) parte 3 com a forma nova do `BoardCommands`, a tela e a lista de quadros pelo `board` (colunas paginadas, WIP pelo `cardCount`, recusa pelo `code`, `412`, motor de processos pelos campos de transição) e os testes de tela da API no kit; parte 4 com os detalhes do card e o arquivo pelo `readings` e as leituras fora do quadro (relações, lista de execuções, tarefas): ganha um ponto em que teste, lint, build e os tipos dos specs passam, com o quadro do serviço já usável; perde os detalhes do card do serviço sem comentários, anexos, histórico e relações até a parte 4.
- **Escolhida**: 2 (recomendada).
- **Por quê**: o pedido manda parar num ponto verde e registrar "parte 3 de 4" quando o passo não couber; a fronteira entre a tela do quadro e as leituras à parte (`BoardReadings`) é a mesma que a parte 2 desenhou.

### 01.26: Como a tela escolhe quem guarda o quadro

- **Opções**: 1) dois contêineres finos, `KanbanBoard` (documento) e `ServiceKanbanBoard` (serviço), que montam o `BoardState` e desenham o mesmo `KanbanBoardLayout`, e `BoardWorkspace` escolhendo `ServiceBoardWorkspace` pela API do painel: ganha os hooks sempre na mesma ordem, os testes de hoje do `KanbanBoard` intactos e a retirada do 01.28 como apagar o contêiner do documento; perde dois arquivos pequenos a mais. 2) um `useBoard` que chama os dois adaptadores e escolhe um: perde porque leria e gravaria nos dois e deixaria hook sem uso rodando. 3) `if` em volta dos hooks: perde a regra dos hooks do React.
- **Escolhida**: 1 (recomendada).
- **Por quê**: skill `skill-react-best-practices` (hooks no topo, componente por papel); rule `file-size-limits`; o `useBoardScreen` passou a receber o `BoardState` e os avisos, sem saber quem guarda o quadro.

### 01.26: Arraste e passo pelo teclado como comando

- **Opções**: 1) o `setLanes` continua recebendo as colunas inteiras, e o adaptador do serviço tira delas a coluna que mudou de lugar (`move-column` com o índice) ou o card que mudou de coluna ou de posição (`move-card` com o `beforeCardId`, o card que ficou logo depois dele), em `store/lanes-move.ts`: ganha o arraste, o teclado e o Esc de hoje sem mudar quem chama; perde a comparação das duas ordens. 2) trocar o `setLanes` por `moveCard` e `moveLane` em toda a tela: perde porque mexe nos hooks de arraste e de teclado, que o adaptador do documento ainda usa.
- **Escolhida**: 1 (recomendada).
- **Por quê**: Registro da parte 2 ("o arraste (`setLanes`) vira `move-card` com o `beforeCardId`"); ADR 0037 (corpo `{columnId, beforeCardId}`, sem ele o fim da coluna).

### 01.26: Motor de processos no modo da API

- **Opções**: 1) o motor do navegador calcula a mudança como antes, sobre o quadro da tela, e a diferença vira comandos: os roteiros e os inícios automáticos (`legacy-bindings`, comparados pelo conteúdo), a execução (`card-process`), a ligação com a etapa (`card-step-of`) e o card que ele levou a outra coluna (`move-card`); o card filho de uma etapa é criado antes (`add-card`) e a delegação é refeita com o id do serviço; depois de um movimento ou de uma criação da pessoa, as reações que seguem no navegador (início automático, etapa concluída pelo filho, marcos e processo concluído que leva o card) viram os mesmos comandos, sem a `parentFollowsChildren`, que é do `board-consumer`; na tela, só a coluna protegida e a "conclusão espera o processo" são conferidas antes: ganha o motor de hoje até a 03 e uma regra em um lugar só; perde a atomicidade entre o campo de transição e o movimento (risco aceito no achado 4). 2) mandar o quadro calculado inteiro: perde porque o serviço não grava documento. 3) desligar os processos no quadro do serviço até a 03: perde porque a P06 escolheu os campos de transição.
- **Escolhida**: 1 (recomendada).
- **Por quê**: ADR 0028 (campos de transição gravados pelo motor do navegador); achados 4 e 8 do inventário; inventário de `reactions.ts` (`parentFollowsChildren` no backend, o resto na transição); `store/transition-intents.ts` e `service-process-commands.ts` com testes.

### 01.26: Conferência do limite e da trava na tela

- **Opções**: 1) manter na tela o aviso de coluna bloqueada e de coluna cheia, contando pelo `cardCount`, e deixar o `409 column_wip_limit` do serviço para quando outra pessoa encheu a coluna, com a ocupação relida: ganha a resposta na hora para o que a tela já sabe e a decisão final do serviço; perde dois textos para a coluna cheia (o da tela e o do `code`). 2) tirar a conferência da tela no modo da API: perde a resposta na hora e manda ao serviço um pedido que a tela já sabe que volta recusado.
- **Escolhida**: 1 (recomendada).
- **Por quê**: rule `security` (a decisão é do backend; a tela só antecipa); `laneCardCount` em `model/board.ts` usa o total do serviço e, sem ele, os cards da tela; o teste de tela do `409` simula outra pessoa criando o card.

### 01.26: Configuração do quadro por partes

- **Opções**: 1) o diálogo continua mandando a configuração inteira, e o adaptador do serviço manda um comando por parte que mudou (prefixo válido, coluna de conclusão, cada regra e os inícios automáticos), avisando "Não foi possível salvar <parte>: <motivo>" na recusa: ganha o diálogo de hoje e o que o ADR 0037 pede ("mostra quais partes não foram salvas"); perde nada. 2) um botão de salvar por parte: perde a janela única.
- **Escolhida**: 1 (recomendada).
- **Por quê**: ADR 0037 ("o diálogo de configuração do quadro manda um comando por parte mudada e mostra quais partes não foram salvas").

### 01.26: O que sai da tela nos dois modos

- **Opções**: 1) tirar da tela, nos dois modos, o desfazer e o refazer (botões, atalhos e o texto de ajuda), "Restaurar exemplo", "Excluir card", "Excluir de vez" do arquivo, as pessoas e as "colunas com limite" do diálogo de configuração e o autor do comentário, com os testes deles: ganha uma tela só e a forma nova da porta inteira; perde essas ações também no modo do navegador, que sai no 01.28. 2) tirar só no modo da API: perde porque a porta da tela teria duas formas.
- **Escolhida**: 1 (recomendada).
- **Por quê**: pedido do passo ("o que sai da tela sai com os testes dele e com o texto de ajuda que o cita"); P54 (desfazer sai na 01); o serviço não exclui cartão (Registro da parte 1); decisão do 01.11 (sem `wipEnabled`); o aviso do responsável sem pessoas passou a "Nenhuma pessoa pode ser responsável neste quadro.".

### 01.26: Cópia do card no serviço

- **Opções**: 1) "Duplicar card" e "Duplicar com filhos" mandam o mesmo `copy-card`, que copia com os descendentes: ganha usar a única rota que o serviço tem; perde a cópia só do card quando ele tem filhos. 2) criar o card novo com o mesmo título e copiar campo a campo: perde porque refaz no navegador a regra da cópia.
- **Escolhida**: 1 (recomendada).
- **Por quê**: README do `board` e ADR 0037 (`POST {ws}/cards/{id}/copies`, com os descendentes); o botão "Duplicar com filhos" passa a contar os filhos pelo `children` que o serviço dá.

### 01.26: Excluir coluna com cards no modo da API

- **Opções**: 1) mover para a coluna escolhida os cards já lidos e depois excluir a coluna; se ainda houver cards no serviço, a recusa dele aparece: ganha o diálogo de hoje; perde a exclusão de uma vez quando a coluna tem mais páginas. 2) ler todas as páginas antes: perde o custo e a espera.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o `RemoveColumn` recusa a coluna com cards (01.11); a fila manda um comando por vez, na ordem.

### 01.26: Coluna de arquivados oculta no modo da API

- **Opções**: 1) preferência desta tela, em estado do `useBoard`: ganha o botão de hoje sem comando novo; perde a preferência ao recarregar. 2) comando novo no serviço: perde porque é preferência de tela, e não regra do quadro.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o contrato do `board` não tem esse campo (OpenAPI); ADR 0018 (preferência de tela fica no navegador).

### 01.26: De onde vêm as pessoas do espaço

- **Opções**: 1) o `BoardWorkspace` recebe a porta `people` (`WorkspacePeopleApi`) e, sem ela, usa o `createAccessApi()` do painel; o teste passa a do serviço simulado: ganha a injeção para o teste sem `fetch`; perde uma prop só usada pelo teste. 2) contexto novo de pessoas: perde código a mais para um uso. 3) importar o `defaultAccessApi` de `administracao`: perde a fronteira entre as rotas.
- **Escolhida**: 1 (recomendada).
- **Por quê**: Registro da parte 2 (o `AccessApi` do painel como `people`); rule `testing-conventions` (injete o que varia); `AGENTS.md` do painel (as rotas de `app` não se importam).

### 01.26: Testes de tela que esperam a resposta

- **Opções**: 1) depois da ação que chama um comando que agora devolve `Promise`, o teste espera a fila de microtarefas com `await act(() => Promise.resolve())`, só onde há resposta; nos testes do serviço, `settle` repete a espera algumas vezes: ganha os testes de hoje com o mesmo comportamento; perde algumas linhas por teste. 2) relógio simulado em todos: perde porque o painel de detalhes recebe o foco num `requestAnimationFrame`, e avançar o relógio muda o foco que os testes conferem.
- **Escolhida**: 1 (recomendada).
- **Por quê**: conferido nos testes de foco (a espera por macrotarefa deixava o foco do painel chegar antes); rule `testing-conventions` (determinismo); o `useCardProcess` marca a ação antes de esperar, para o foco ir ao título no mesmo desenho em que o botão sai.

### 01.26: Testes da API de documento na tela

- **Opções**: 1) reescrever no kit da porta os testes de tela da API (`board-workspace-api.spec.tsx`, `kanban-process-api.spec.tsx`) e criar `use-service-workspace.spec.tsx` para a lista do serviço; o conflito de documento (`keepMine`, `takeTheirs`) sai da tela, porque o serviço não tem; os testes de `useWorkspace` sobre o adaptador de documento ficam até ele sair, no 01.28: ganha a tela do serviço coberta e nenhum teste apagado do que ainda existe; perde manter por um passo testes de um adaptador que a tela não usa. 2) apagar já os testes do adaptador de documento: perde porque o código dele ainda está no projeto.
- **Escolhida**: 1 (recomendada).
- **Por quê**: inventário (os testes de tela passam ao cliente simulado na porta; os do documento saem com ele no 01.28); rule `testing-conventions` (não apagar teste do que existe).

### 01.26: Quem é a pessoa logada, para excluir só o próprio comentário

- **Opções**: 1) o BFF devolve `user.personId` em `GET /auth/session`, lido do `id` que o `GET /v1/me` do `access` já responde, e o painel o guarda opcional em `SessionUser`: ganha a fonte de verdade, o mesmo ID que o `board` grava como `authorId`; perde uma mudança pequena no BFF (cliente do `access`, `core.Authorization`, resposta da sessão, testes e README) dentro de um passo do painel. 2) casar o `email` da sessão com o dos membros do espaço: ganha ficar só no painel; perde a confiabilidade (e-mail vazio ou repetido vindo do provedor) e é código esperto. 3) mostrar "Excluir" em todo comentário e deixar o `403` recusar: ganha zero código; perde o pedido do passo ("remover só o próprio pelo `authorId`") e mostra um botão que falha.
- **Escolhida**: 1 (recomendada).
- **Por quê**: `MeResponse.java` do `access` já devolve `id`; README do `board` ("Só quem escreveu remove o comentário (outra pessoa recebe `403`)", `authorId` é o ID interno); rule `services-bff` (o BFF cuida da sessão); o campo é opcional e aditivo, então o e2e e as sessões antigas seguem válidos.

### 01.26: Como os detalhes do card leem à parte

- **Opções**: 1) um contexto com as leituras da porta (`BoardReadingsProvider`, montado pelo layout só no quadro do serviço) e um hook por seção (`use-card-readings.ts`), que no modo do navegador devolve o que o próprio card traz: ganha os componentes de apresentação iguais nos dois modos e nenhum spec de tela do documento mudando; perde um ramo por hook até o 01.28. 2) um adaptador assíncrono de `BoardReadings` sobre o documento, usado nos dois modos: ganha um caminho só; perde a resposta síncrona do modo do navegador, e os specs de tela do documento passariam a esperar promessas (59 arquivos, medidos na parte 3). 3) passar as leituras por props desde a tela: ganha ser explícito; perde props atravessando seis níveis de componentes.
- **Escolhida**: 1 (recomendada).
- **Por quê**: decisão da parte 3 (o modo do navegador segue até o 01.28 sem migrar os 59 specs); skill `skill-react-best-practices` (estado lido no hook, componente de apresentação); `AGENTS.md` do painel ("os dois modos precisam continuar funcionando").

### 01.26: Releitura do que a tela lê à parte depois de um comando

- **Opções**: 1) versões por leitura (`reading-versions.ts`), marcadas por uma porta que embrulha o `send` (`trackReadings`) quando a resposta é aceita: o histórico em toda intenção aceita, e comentários, anexos, relações e arquivo nas intenções de cada um; os hooks releem quando a versão muda: ganha os comandos da tela sem mudar de assinatura e o motor de processos também marcando; perde uma releitura do histórico por comando aceito do card aberto. 2) os comandos de comentário, anexo, relação e arquivo devolvem `Promise` e cada seção relê ao fim: ganha precisão; perde a mudança de assinatura também nos comandos do documento e nos testes deles. 3) reler tudo a cada mudança do `snapshot`: ganha simplicidade; perde dezenas de leituras por digitação, porque a prévia recria o card a cada publicação.
- **Escolhida**: 1 (recomendada).
- **Por quê**: README do `board` (o comentário não entra no histórico; o anexo e a relação entram); rule `performance` (evitar leitura desnecessária); a fila já junta as edições seguidas, então a releitura do histórico acontece uma vez por comando enviado.

### 01.26: Arquivo do quadro no modo da API

- **Opções**: 1) o `useBoard` do serviço lê `readings.archive` aos poucos (`useServiceReadings`, `useReadPages`) e põe o que leu em `board.archive`; a coluna, a janela, a contagem e `use-archive-view.ts` seguem lendo `board.archive`, e o modo do navegador segue com o arquivo do documento: ganha nenhum consumidor mudando de forma e nenhum adaptador novo; perde a contagem total, que o serviço não dá (a tela mostra "+" enquanto há mais). 2) um adaptador de `BoardReadings` sobre o documento, como o pedido sugeria, e os quatro consumidores lendo pela porta: ganha o mesmo caminho nos dois modos; perde a leitura síncrona do documento, com os specs de arquivo do documento esperando promessas, e um arquivo novo que sai no 01.28.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o objetivo do pedido ("o modo do navegador seguir igual até o 01.28") é atendido sem adaptador, porque o documento já é a fonte do arquivo no navegador; OpenAPI do `board` (`GET .../archive` paginado, sem total); restaurar continua por `restore-card`, e a releitura do arquivo vem da versão `archive`.

### 01.26: Contagem do que vem aos poucos

- **Opções**: 1) a contagem do que já foi lido, com "+" enquanto há página seguinte ("Arquivados (20+)", "Comentários (20+)"); os anexos usam o `attachmentCount` do card: ganha um número honesto sem rota nova; perde o total exato. 2) ler todas as páginas para contar: ganha o total; perde leituras que a pessoa não pediu. 3) esconder a contagem: perde a informação que a tela já mostrava.
- **Escolhida**: 1 (recomendada).
- **Por quê**: OpenAPI do `board` (as listas paginadas não trazem total; o card traz `attachmentCount` e `children`); rule `performance` (paginar e ler só o que usa).

### 01.26: Junção das edições seguidas na fila

- **Opções**: 1) no `send` do adaptador por comandos, a intenção `edit-card` se junta à última da fila quando é do mesmo card e essa última ainda não foi enviada (`intent-merge.ts`); o que a segunda traz vale, os campos se somam, a chave é a da que ficou na fila e as duas esperas terminam com o mesmo desfecho: ganha um `PATCH` por pausa de digitação e a nova tentativa repetindo o pedido já enviado igual, com a mesma chave; perde nada que a tela use. 2) esperar a digitação parar na tela (`setTimeout`): ganha menos intenções; perde a prévia na hora e reimplementa um agendador, que a rule global de reatividade pede para não fazer. 3) juntar também com a intenção já enviada: perde a garantia da `Idempotency-Key` (a mesma chave com outro corpo responde `409 idempotency_key_reused`).
- **Escolhida**: 1 (recomendada).
- **Por quê**: ADR 0037 (a mesma chave repete o mesmo pedido); `board-service-test-kit.ts` (o recibo da mesma chave em outro corpo responde `409`); decisão "Chave da intenção e nova tentativa" da parte 1; os testes cobrem a junção e a edição já enviada.

### 01.26: Campos do tipo no card

- **Opções**: 1) uma seção "Campos de <tipo>" no card, com um campo por definição na forma do valor (caixa de marcação pelo `CheckField`, lista de opções, data, número ou texto), que grava sozinho ao sair do campo pelo comando novo `setCardFields` (intenção `edit-card` com `fields`) e marca o campo recusado com o motivo do `422 invalid_card_fields`; a troca de tipo leva os valores iniciais do tipo: ganha a edição dos valores pela tela e a recusa no lugar certo; perde nada no modo do navegador, onde o tipo não tem campos e o comando devolve vazio. 2) um formulário com "Salvar" para todos os campos: ganha um comando por formulário; perde o padrão do painel, em que cada campo do card grava sozinho. 3) só mostrar os valores: perde o pedido do passo.
- **Escolhida**: 1 (recomendada).
- **Por quê**: README do `board` (valores pelo nome do campo, `422 invalid_card_fields` com cada campo em `fields`, `null` tira o valor); modelo `CardFieldDefinition` ("valor inicial que a tela mostra; o serviço não o grava sozinho"); `AGENTS.md` do painel (`CheckField` para caixa de marcação).

### 01.26: Download do anexo na tela

- **Opções**: 1) `saveFile` em `details/save-file.ts`: endereço do `Blob` (`URL.createObjectURL`), um link com `download` e o nome que o serviço deu, liberado 40 s depois: ganha zero dependência; perde poucas linhas próprias. 2) a biblioteca `file-saver`: ganha o tratamento de navegadores antigos; perde uma dependência nova para o que o navegador atual já faz e pede a apresentação de opções ao mantenedor.
- **Escolhida**: 1 (recomendada).
- **Por quê**: rule `process-enforcement` (biblioteca padrão antes de pacote novo); o FileSaver.js, a referência, libera o endereço depois de 40 s, porque liberar na hora pode cancelar o download.

### 01.26: Relações no modo da API

- **Opções**: 1) o `ServiceBoardWorkspace` monta o `RelationsProvider` com um `RelatedBoards` do serviço (`createServiceRelatedBoards`): as opções são os cards de todas as colunas e páginas do outro quadro, e a outra ponta não é gravada pela tela, porque o serviço grava as duas numa transação; a lista vem de `readings.relations`, com o "(arquivado)" da outra ponta: ganha a seção de relações de volta no modo da API, com a mesma tela; perde a leitura de todas as páginas do outro quadro ao escolhê-lo. 2) uma busca por título no outro quadro (`listCards` com `query`): ganha menos leitura; perde a escolha por lista que a tela tem hoje e pede um componente novo.
- **Escolhida**: 1 (recomendada).
- **Por quê**: ADR 0038 (as duas pontas numa transação, com `boards:update` nos dois quadros); achado 7 do inventário (o custo de percorrer páginas é aceito na fase beta); o adaptador HTTP do documento (`createHttpRelatedBoards`) saiu, porque o BFF real responde `404` nas rotas antigas, e os testes dele saíram com ele.

### 01.26: Progresso dos filhos no modo da API

- **Opções**: 1) `countedProgress` em `model/completion.ts` e `boardProgress` em `model/card-lookups.ts`: o card que traz `children` usa a contagem do serviço, e o do documento segue com a contagem das colunas, tanto no painel de detalhes quanto no selo do card: ganha o número certo com as colunas paginadas; perde os netos, que o serviço não conta (o texto fala em filhos). 2) só nos detalhes: perde a mesma informação errada no selo do card.
- **Escolhida**: 1 (recomendada).
- **Por quê**: achado 5 do inventário ("com as colunas paginadas, a contagem de filhos concluídos precisa vir do backend"); contrato do `board` (`children` com `total` e `done` dos filhos diretos).

### 01.26: Divisão de `service-board-commands.ts`

- **Opções**: 1) por papel: `service-command-kit.ts` (como mandar), `service-board-configure.ts` (a janela de configuração), `service-card-commands.ts` (conteúdo do card), `service-catalog-commands.ts` (etiquetas e tipos), `service-tree-commands.ts` (pai, cópias, arquivo, bloqueios e relações) e `service-board-commands.ts` (colunas, lugar dos cards e a composição): ganha arquivos de 50 a 135 linhas, cada um com um assunto; perde imports a mais. 2) cortar o arquivo ao meio: perde a coesão, que a rule pede para não quebrar de forma mecânica.
- **Escolhida**: 1 (recomendada).
- **Por quê**: rule `file-size-limits` (referência de ~300 linhas, dividir por papel); o arquivo nasceu com 365 linhas na parte 3.

### 01.26: Leitura das execuções e das tarefas pelo `board`

- **Opções**: 1) `createHttpBoardsSource` lê todas as páginas da lista de quadros do workspace e, de cada quadro, as colunas e os cards de todas as páginas, em turnos de até 4 quadros (`BOARD_READ_LIMIT`) com as colunas em sequência e um teto de 20 páginas por lista; a tradução para o formato que `collectRuns` e `boardTasksOf` já leem (`config.keyPrefix`, `config.people`, `processes`, `lanes[].cards[]` com `process` e `stepOf` dos campos de transição) fica em `board-service-content.ts`; a coluna que responde `404` (saiu depois da leitura do quadro) é pulada, e o quadro que falha vai para os não lidos: ganha a lista de execuções e a caixa de tarefas de volta no modo da API, sem rota nova; perde o custo de percorrer quadros e páginas. 2) uma rota de listagem dos campos de transição no `board`: ganha uma chamada só; perde o escopo da entrega (o achado 7 manda ler pelas rotas de listagem, sem rota nova). 3) ler só a primeira página de cada coluna: perde execuções sem aviso.
- **Escolhida**: 1 (recomendada).
- **Por quê**: achado 7 do inventário ("passam a ler pelas rotas de listagem do `board` (quadros e cartões), sem rota nova; o custo de percorrer quadros e páginas é aceito na fase beta"); rule `performance` (concorrência com limite); o teto repete o `MAX_LIST_PAGES` que o arquivo já tinha.

### 01.26: Situação da execução de um card pelo `board`

- **Opções**: 1) `loadRemoteRunView` lê o card (`viewCard`, que acha também o arquivado) e o quadro (`viewBoard`, pelo prefixo e pelos processos dos campos de transição) em paralelo; `404` do quadro é "quadro não encontrado", `404` do card ou o card de outro quadro é "card não encontrado": ganha duas chamadas no lugar do documento inteiro; perde nada que a tela use. 2) percorrer as colunas do quadro até achar o card: perde o card arquivado e lê páginas à toa.
- **Escolhida**: 1 (recomendada).
- **Por quê**: README do `board` (`GET {ws}/cards/{id}` devolve o cartão, inclusive o arquivado); rule `performance` (chamadas independentes em paralelo).

### 01.26: Workspace e nomes nas leituras de processos

- **Opções**: 1) os hooks de `processos` (`use-boards-reading.ts`, `use-remote-run.ts`) leem o workspace ativo da sessão e relêem ao trocá-lo; sem workspace, a tela mostra a falha "Escolha um espaço de trabalho para ver os quadros.", a mesma frase do quadro; `shared/process` recebe o workspace obrigatório; o nome do responsável vem dos membros do espaço pelo `access` e, se essa leitura falhar, a lista segue sem nomes; os testes de tela simulam o BFF com `fetch` falso para os membros: ganha `shared` sem conhecer a sessão e nenhum componente de `processos` mudando de forma; perde uma leitura do `access` por carga da lista. 2) `shared` aceitar o workspace opcional e decidir sozinho: perde a fronteira (o que é da tela fica na tela). 3) uma prop `people` atravessando `RunList`, `TaskInbox` e o hook: perde o escopo, mudando componentes fora do pedido.
- **Escolhida**: 1 (recomendada).
- **Por quê**: `AGENTS.md` do painel (a dependência aponta para dentro; `quadro` e `processos` não se importam); rule `login-required` (o teste simula o BFF com `fetch` falso); o texto de erro passa por `boardErrorMessage`, como no quadro.

### 01.27: Onde fica a barreira por permissão da rota

- **Opções**: 1) a `permission` do item do menu vale também para a rota dele e as de baixo (`allowsRoute` em `layout/nav.ts`, pelo mesmo item ativo de `activeHref`), e o `SessionGate` leva para `/sem-acesso` quem não a tem no workspace ativo, como já faz com quem não tem workspace, conferindo a cada troca de rota e de sessão: ganha uma declaração só por área (o item) para o menu e a rota, e a próxima entrega só declara a `permission`; perde a rota sem item no menu, que confere na própria tela. 2) um mapa de permissões por rota ao lado de `routes.ts`: ganha a rota sem item; perde a mesma permissão escrita em dois lugares, que podem divergir. 3) um componente de barreira em cada página: perde a página de servidor intacta e repete a ida para `/sem-acesso` por tela. 4) no `proxy.ts`: perde porque o painel nunca lê o token, e o proxy só confere a presença do cookie.
- **Escolhida**: 1 (recomendada).
- **Por quê**: plano ("criar mecanismo de `permission` nos itens de `layout/nav.ts` e a barreira por permissão na rota [...] O mesmo mecanismo serve às entregas seguintes"); o padrão da barreira que o painel já tinha (`useNoAccessRedirect` em `layout/default-layout.tsx`, com o `WHY:` da checagem a cada troca de rota); ADR 0023 (o `proxy.ts` confere só a presença do cookie); `AGENTS.md` do painel (o menu é conveniência; a autorização é do servidor, e o `board` confere `boards:read`).

### 01.27: Quais rotas pedem permissão agora

- **Opções**: 1) só o "Quadro", com `boards:read`; "Execuções" e "Tarefas", que hoje também leem quadros, ficam livres e, sem a permissão, mostram a recusa do `board` pelo texto do `forbidden`: ganha a permissão de cada área na entrega dona dela; perde a tela aberta que falha com `403` para quem não lê quadros. 2) `boards:read` também em "Execuções" e "Tarefas": perde porque essas áreas passam a ter permissões próprias, e quem tiver `tasks:read` sem `boards:read` perderia o item. 3) já `executions:read` e `tasks:read`: perde porque o dado dessas telas ainda vem do `board`, que pede `boards:read`.
- **Escolhida**: 1 (recomendada).
- **Por quê**: plano desta entrega (só o item "Quadro" com `boards:read`); `plans/backend/03-execucao-e-vinculo.md` ("Item de menu com `permission: 'executions:read'`") e `04-tarefas-humanas.md` ("Item de menu com `permission: 'tasks:read'`"); catálogo do `access` (`Permission.java`).

### 01.27: O que a página sem acesso diz

- **Opções**: 1) um componente de cliente na página lê a sessão: sem workspace, o texto de hoje ("Nenhuma área do painel está liberada para você"); com workspace, "Esta área não está liberada para você", com o nome do workspace ativo e as saídas (trocar de workspace no cabeçalho ou pedir o acesso): ganha o motivo certo nos dois casos, com a página ainda estática; perde um arquivo pequeno. 2) um texto genérico para os dois casos: perde a informação do workspace, que muda as permissões. 3) o `ErrorState` no lugar da página, sem ir para `/sem-acesso`: perde o pedido do plano ("quem não tem vai para `/sem-acesso`").
- **Escolhida**: 1 (recomendada).
- **Por quê**: plano (o destino é `/sem-acesso`); `AGENTS.md` do painel (as `permissions` são do workspace ativo, escolhido no cabeçalho); o texto antigo diria "nenhuma área" a quem tem outras.

### 01.27: Testes de tela que abriam o quadro sem permissão

- **Opções**: 1) os testes do `SessionGate` sobre os estados da sessão passam a abrir `/`, que não pede permissão, e ganham os casos com e sem `boards:read` em `/quadro`; a sessão do teste do menu lateral passa a ter `boards:read`, porque ele confere o item "Quadro", e ganha o caso sem a permissão; a página sem acesso é testada com a sessão: ganha os testes no comportamento novo, sem mudar o que cada um confere; perde nada. 2) dar `boards:read` a toda sessão desses testes: perde o caso de quem não tem a permissão.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o que os testes conferiam (estado da sessão, item ativo) não dependia da rota `/quadro` estar livre; rule `testing-conventions` (um comportamento por teste); o `AGENTS.md` da raiz pede explicar a mudança de teste, e o motivo é a regra nova, e não um teste errado.

### 01.27: Como a tela grava os campos do tipo

- **Opções**: 1) cada ação (criar, salvar a edição, subir, descer, remover) grava a lista inteira pelo comando novo `defineCardTypeFields` da porta e trava as outras até a resposta; o formulário confere antes só o que impede montar o campo (rótulo vazio, lista sem opções): ganha nenhum rascunho para perder ao fechar a janela e nenhuma lista incompleta enviada; perde um pedido por ação. 2) um rascunho da lista com "Salvar campos": ganha um pedido por sessão de edição; perde o estado não salvo, que pede aviso ao fechar, e foge do padrão do painel, em que cada ação grava sozinha. 3) editar em linha, gravando a cada tecla: perde porque mandaria listas fora do recorte no meio da digitação.
- **Escolhida**: 1 (recomendada).
- **Por quê**: OpenAPI do `board` (`PUT {ws}/boards/{boardId}/card-types/{typeId}/fields` troca o esquema inteiro); ADR 0035 (quem decide se serve é o `board`); decisão "Campos do tipo no card" do 01.26 (cada campo grava sozinho); decisão "If-Match nos comandos novos" do 01.26 (os campos do tipo vão sem revisão).

### 01.27: Nome do campo nos valores do card

- **Opções**: 1) tirado do rótulo ao criar, por `suggestDataKey` e `uniqueDataKey` de `shared/process/data-keys.ts` ("Nota fiscal" vira `nota_fiscal`; repetido, `nota_fiscal_2`), e fixo depois: editar muda o rótulo, e não o nome: ganha a regra que o painel já usa para as chaves dos dados de um processo e os valores dos cards preservados; perde o nome escolhido pela pessoa. 2) a pessoa digita o nome: perde porque expõe um identificador técnico na tela. 3) o nome acompanha o rótulo: perde os valores gravados, que ficam pelo nome.
- **Escolhida**: 1 (recomendada).
- **Por quê**: rule `process-enforcement` (o que o repositório já tem); a regra de `data-keys.ts` (letra no começo, letras minúsculas, números e `_`, até 40) cabe na do `board` (`CardField.NAME`, README do `board`: "começa por letra e tem só letras, números e `_`, até 40 caracteres"); README do `board` (os valores ficam pelo nome, e os de campos que o tipo não tem mais saem).

### 01.27: Mudar os campos de lugar

- **Opções**: 1) "Subir" e "Descer" em cada campo, com o primeiro sem subir e o último sem descer: ganha o uso pelo teclado, sem biblioteca; perde o arraste. 2) arrastar e soltar: perde o teclado sem trabalho a mais. 3) sem reordenar: perde o pedido, já que o contrato guarda a ordem.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o contrato guarda a ordem (`CardFields`, "na ordem da tela", e `LinkedHashMap` na leitura e na escrita de `CardFieldsSchema.java`; README do `board`: tipos lidos com `fields` na ordem); `AGENTS.md` do painel (acessível por papel e rótulo).

### 01.27: Recusa dos campos do tipo na tela

- **Opções**: 1) o comando devolve a recusa (`CardTypeFieldsRefusal`: a frase e os pontos recusados); com pontos, a frase do `invalid_input` sem os caminhos, e cada ponto (`properties.<campo>.<palavra>`) vai para a parte do formulário (`title` ao rótulo, `type` e `format` ao formato, `enum` às opções, `default` ao valor inicial) ou, se é de outro campo ou da raiz, para o aviso da janela com o rótulo do campo; sem pontos, a frase do `code` (`403`, `409`, `412`); o aviso do quadro não é usado: ganha o motivo no lugar certo, dentro da janela; perde a tradução do caminho. 2) o aviso do quadro, como nos outros comandos: perde porque fica atrás da janela aberta. 3) só a frase: perde a marca por campo.
- **Escolhida**: 1 (recomendada).
- **Por quê**: ADR 0035 e README do `board` (o esquema fora do recorte responde `400 invalid_input` com cada ponto em `fields`, como `properties.valor.type`); `board-errors.ts` (texto da tela pelo `code`); decisão "Campos por tipo na porta" do 01.26 (a recusa volta com os `fields`).

### 01.27: Onde a tela dos campos aparece, e o modo do navegador

- **Opções**: 1) um botão "Campos (n)" em cada tipo da janela "Tipos de card do quadro", só no tipo que tem `fields` (o lido do serviço), com um tipo aberto por vez; no modo do navegador o botão não aparece, e o comando do documento devolve `undefined`, como o `setCardFields` dele: ganha a tela no lugar em que a pessoa já cuida dos tipos, sem quebrar o modo que sai no 01.28; perde nada. 2) uma janela própria para os campos: perde a ligação com a lista dos tipos e mais um caminho de foco. 3) o comando opcional na porta: perde a porta igual nos dois adaptadores.
- **Escolhida**: 1 (recomendada).
- **Por quê**: `model/board.ts` (`BoardCardType.fields`: "só o tipo lido do serviço tem"); `commands/card-type-commands.ts` (o `noCardFields` do documento); pedido do passo (o modo do navegador pode ficar sem a seção).

### 01.27: Recorte no serviço simulado

- **Opções**: 1) o `defineCardTypeFields` do kit `fake-*` recusa com `400 invalid_input` e o caminho de cada ponto o rótulo vazio ou acima de 80 caracteres, a lista de opções vazia ou acima de 50 e mais de 30 campos: ganha os testes da tela com a recusa por parte, como o serviço responde; perde nada, porque o resto do recorte continua com o `board`. 2) só o `failNext`, sem os pontos: perde o teste da marca por parte.
- **Escolhida**: 1 (recomendada).
- **Por quê**: limites do README do `board` e mensagens de `CardFieldsSchema.java`; o cliente (`board-catalog-api.ts`, `defineCardTypeFields`) e o adaptador (`card-type-fields` em `catalog-intent-requests.ts`) já existiam e foram conferidos contra o OpenAPI do `board` (corpo `object`, resposta `CardTypeResponse`, `400`, `403`, `404`, `409`, `412`).

### 01.27: Nome do responsável no card da coluna

- **Opções**: 1) o `BoardViews` lê as pessoas por `useBoardPeople(board)` (no quadro do serviço, `readings.people`, que guarda os membros lidos e serve também ao painel de detalhes; no documento, `config.people`) e as passa a `cardLookups`, que monta os nomes do card da coluna, das linhas por card pai e da lista: ganha uma leitura do `access` por quadro aberto, nenhuma por card; perde nada. 2) pôr os membros em `board.config.people` ao carregar o quadro: perde porque mistura no quadro um dado que o serviço não guarda. 3) cada card procura o nome: perde uma leitura por card.
- **Escolhida**: 1 (recomendada).
- **Por quê**: decisão "Nomes das pessoas" do 01.26 (os membros pelo `access`, uma vez por quadro aberto); `createBoardReadings` em `store/board-readings.ts` (guarda as pessoas lidas); pedido do passo ("sem nova chamada por card").

### 01.28: O que o painel faz com a API desligada

- **Opções**: 1) a flag continua até a modelagem de processos, e o quadro deixa de ter onde guardar sem ela: `/quadro` mostra no lugar dos quadros "Os quadros precisam da API do painel, que está desligada neste ambiente.", e a lista de execuções, as tarefas e o diagrama da execução mostram a mesma frase, sem "Tentar de novo", que não mudaria nada; o editor de processos segue no navegador: ganha o passo alinhado à retirada por capacidade, sem sessão fixa nem modo sem login, e o editor de processos intacto até sair; perde o quadro de quem roda o painel sem o BFF. 2) tornar a API obrigatória no painel (`app-config.ts` falha o build sem `on`, `.env.example` com `on`): ganha um modo só; perde o editor de processos no navegador antes da hora, porque o catálogo ainda tem os dois modos. 3) manter o quadro do navegador só para leitura: perde porque mantém o adaptador que o passo tira, e o quadro do navegador não teria como mudar.
- **Escolhida**: 1 (recomendada).
- **Por quê**: ADR 0028 ("a flag deixa de valer para o quadro"; a flag, o mock e a regra dos dois modos saem com a modelagem e publicação de processos); plano, P20 ("A flag `NEXT_PUBLIC_PANEL_API` deixa de valer para o quadro aqui e sai na 02"); rule `login-required` (nenhum atalho sem login; a frase não abre o quadro sem sessão); `use-boards-reading.ts` já tinha a falha com frase para o caso sem workspace.

### 01.28: Como os specs de tela do documento passam à porta

- **Opções**: 1) um kit que traduz o `Board` da tela, que os specs já montam, na semente do serviço simulado e renderiza o quadro do serviço (`renderBoard`), com os ajudantes de tela de antes; os specs trocam a montagem e esperam as respostas: ganha os dados de teste de hoje e o mesmo comportamento conferido, com a tradução testada uma vez; perde um arquivo de tradução só de teste. 2) reescrever cada spec com sementes do serviço à mão: perde porque repete a semente em 30 arquivos e muda o que cada teste monta. 3) apagar os specs do documento e escrever novos: perde cobertura do que a tela continua fazendo.
- **Escolhida**: 1 (recomendada).
- **Por quê**: pedido do passo (os specs passam ao kit da porta sem perder o comportamento); rule `testing-conventions` (fake na porta, não apagar teste do que existe); o `kanban-process-api.spec.tsx` já traduzia um `Board` à mão para semear o serviço.

### 01.28: O que sai além da lista do inventário, e o que fica

- **Opções**: 1) conferir pelo grafo de imports a partir das rotas (um script de alcance sobre `src`) e com `rg`, mandar para a lixeira o que só o modo do navegador alcançava (`commands/` inteiro, `model/card-tree-copy.ts`, `store/status-channel.ts` e `execucao/use-run-view.ts`) e manter o que ainda tem uso: `browser-storage.ts` (as preferências de tela) e, até o `/boards` sair do mock, o que monta as amostras e a demonstração dele (`model/board-document.ts`, `board-document-sample.ts`, `demo/`, `model/storage.ts`, `stored-items.ts`, `process-consistency.ts`, `board-settings.ts`, `checklist-convert.ts`, `sample-board.ts`, `history.ts`, `board-change.ts`, o `mirrorRelation` de `relation-mirror.ts` e o `BoardDocument` de `shared/api/contract.ts`): ganha nenhum arquivo morto e nenhum uso real quebrado; perde nada. 2) só a lista do inventário: perde porque deixaria `commands/` e modelos sem nenhum uso. 3) tirar também o que serve ao mock: perde porque o `samples/board-document.json` e o `seed/boards.json` do mock e o apoio do e2e dependem deles, e o mock é do passo seguinte.
- **Escolhida**: 1 (recomendada).
- **Por quê**: inventário ("o arquivo sai" para os destinos backend; "Cada `*.spec.ts` segue o arquivo que testa"; `board-document.ts` e `demo/` saem com o `/boards` do mock); pedido do passo ("confira cada um antes de mandar para a lixeira"); `apps/frontend/backoffice-mock/src/project-files.mjs` (a amostra `board-document.json`) e o apoio do e2e (`support/board-documents.ts`); `use-collapsed-lanes.ts` e `use-board-view.ts` (as preferências pelo `browser-storage.ts`).

### 01.28: Testes da lista de quadros do navegador

- **Opções**: 1) os testes de `board-workspace.spec.tsx` que conferiam o que a tela continua fazendo (abrir o primeiro quadro e pô-lo no endereço, criar com o prefixo sugerido e numerar por ele, trocar de quadro sem misturar os cards e tirar o card do endereço, recusar nome repetido) passam a `board-workspace-switch.spec.tsx`, sobre o serviço simulado; os de outra aba (eventos do `localStorage`) saem com o adaptador: ganha o comportamento da tela coberto sem o navegador; perde nada. 2) apagar o spec inteiro, porque `board-workspace-api.spec.tsx` cobre a lista do serviço: perde o endereço, a troca de quadro e a recusa do nome repetido, que nenhum spec do serviço conferia.
- **Escolhida**: 1 (recomendada).
- **Por quê**: pedido do passo (o que a tela continua fazendo continua testado); rule `testing-conventions` (não apagar teste do que existe); `board-workspace-api.spec.tsx` e `use-service-workspace.spec.tsx` conferidos teste a teste.

### 01.28: Nome do responsável nas "Etapas pendentes"

- **Opções**: 1) `pendingSteps` recebe as pessoas que a `BoardViews` já lê por `useBoardPeople` (os membros do espaço, lidos uma vez pela porta), e `personName` procura nelas: ganha o mesmo caminho das iniciais do card, sem leitura nova; perde nada. 2) pôr os membros em `board.config.people` ao carregar: perde porque mistura no quadro um dado que o serviço não guarda. 3) cada linha procura o nome: perde uma leitura por linha.
- **Escolhida**: 1 (recomendada).
- **Por quê**: decisão "Nome do responsável no card da coluna" do 01.27; commit `715a492` (`cardLookups` com as pessoas); `useBoardPeople` em `details/use-card-readings.ts`.

### 01.28: Aviso de gravação sem o conflito do documento

- **Opções**: 1) o aviso fica só com a falha e "Tentar de novo"; saem `keepMine`, `takeTheirs`, a variante `conflict` do estado de gravação e o aviso de armazenamento cheio do navegador: ganha o aviso igual ao que o serviço produz; perde nada, porque o serviço relê o card no `412` em vez de pedir a escolha. 2) manter as saídas sem uso: perde porque o `use-board.ts` só as preenchia com `noConflict`.
- **Escolhida**: 1 (recomendada).
- **Por quê**: decisão "O que reler no 412" do 01.26; `use-board.ts` (`noConflict`); Registro da parte 3 do 01.26 ("o `SaveActions` perde `keepMine` e `takeTheirs`").

### 01.28: Relação com outro quadro sem a gravação da outra ponta pela tela

- **Opções**: 1) sai o `mirror` da porta `RelatedBoards`, e a seção de relações manda só o comando; o serviço grava as duas pontas numa transação: ganha a porta com o que o serviço faz; perde nada. 2) manter o `mirror` que não faz nada: perde porque a tela esperaria uma gravação que não existe.
- **Escolhida**: 1 (recomendada).
- **Por quê**: ADR 0038 (as duas pontas numa transação); `createServiceRelatedBoards` (o `mirror` já devolvia sem gravar).

### 01.28: Chaves que ficam no navegador

- **Opções**: 1) saem as chaves do conteúdo do quadro (`backoffice:quadro:v1`, `backoffice:quadros:v1` e `backoffice:quadro:<id>:v1` com o quadro) e `shared/board/storage-keys.ts`; ficam as preferências de tela (visão e colunas recolhidas) numa chave por quadro, `backoffice:quadro:<id>:v1`, sem a exceção do quadro principal; o quadro aberto fica no endereço, como o serviço já fazia: ganha o que o ADR 0018 deixa no navegador (preferências de tela) sem o conteúdo; perde a preferência gravada do antigo quadro principal do navegador, que não existe no serviço. 2) tirar também as preferências: perde a preferência de tela, que o ADR deixa no navegador. 3) manter `storage-keys.ts` para as preferências: perde porque a pasta `shared/board` existia só para a lista de execuções ler o quadro do navegador.
- **Escolhida**: 1 (recomendada).
- **Por quê**: ADR 0018 ("Continuam só no navegador: qual quadro e qual processo estão abertos, as preferências de tela"); inventário (`shared/board/storage-keys.ts` sai); `use-board-view.ts` e `use-collapsed-lanes.ts` derivam as chaves da chave do quadro.

### 01.28: Status dos ADRs 0018 e 0020

- **Opções**: 1) o status diz o que foi substituído e por qual ADR: no 0018, o documento inteiro e os dois modos do quadro (ADRs 0028, 0030 e 0037), com o mock de `/boards` ainda servindo só o e2e; no 0020, a gravação e a leitura (ADR 0038), com a decisão reescrita no estado atual (a relação nos dois cards e a porta `RelatedBoards` só lendo os cards do outro quadro); e os trechos dos ADRs 0017 e 0023 que citavam o quadro no navegador: ganha os ADRs com o estado atual, como a rule `process-enforcement` pede; perde nada. 2) marcar os dois como substituídos por inteiro: perde porque o contrato das definições de processo (0018) e o vínculo entre cards de quadros diferentes (0020) seguem valendo.
- **Escolhida**: 1 (recomendada).
- **Por quê**: rule `process-enforcement` ("ADR descreve a decisão em vigor e o estado atual"); ADR 0028 (a parte do quadro dos ADRs 0018 e 0023 sai com a capacidade de quadros); ADR 0038.

### 01.29: Como o e2e simula o serviço `board`

- **Opções**: 1) um fake em memória, novo em cada teste, no processo do Playwright, que responde às rotas do `board` por `page.route` com um handler por operação do contrato e guarda o estado no formato do serviço: ganha estado por teste (sem `workers: 1` por causa do quadro), sem container nem porta nova, e os specs semeiam e leem direto; perde cerca de 2,7 mil linhas de apoio de teste. 2) importar o fake da porta que o painel já tem (`quadro/store/fake-*.ts`): perde porque a regra de fronteiras do Nx não deixa o e2e importar o app por caminho relativo, e o fake da porta fala os tipos do painel, e não HTTP. 3) respostas fixas por rota, montadas em cada spec: perde porque os fluxos de mais de um comando (criar coluna, renomear, mover) precisariam de dezenas de respostas encadeadas por teste.
- **Escolhida**: 1 (recomendada).
- **Por quê**: ADR 0028 ("o e2e passa a simular no navegador (`page.route`) a rota do BFF que a tela usa"); `apps/frontend/backoffice-e2e/AGENTS.md` (o apoio não importa código do painel); `@nx/enforce-module-boundaries` no `eslint.config.mjs` da raiz; registro do 01.25 (o que o BFF repassa: só as operações do contrato, `If-Match`, `ETag`, `Idempotency-Key`, status e corpo sem mudança, `404 not_found` fora da lista).

### 01.29: Como conferir o fake contra o OpenAPI do `board`

- **Opções**: 1) Ajv 2020 (do catálogo) com o `openapi.yaml` inteiro registrado como schema e as referências locais apontadas para ele, conferindo o corpo do pedido, os parâmetros obrigatórios (cabeçalho e consulta), o status e o corpo de cada resposta; cada desvio entra numa lista, e a fixture falha o teste no fim: ganha a conferência dos dois sentidos (a tela que manda campo fora do contrato e o fake que responde fora dele); perde nada. 2) só as respostas: perde o pedido fora do contrato (por exemplo, a falta de `Idempotency-Key`). 3) o `@seriousme/openapi-schema-validator`: perde porque ele valida o documento OpenAPI, e não as instâncias.
- **Escolhida**: 1 (recomendada).
- **Por quê**: plano, 01.29 ("o que o catálogo já tem (Ajv, `@seriousme/openapi-schema-validator`) antes de qualquer dependência nova"); `apps/frontend/backoffice-mock/src/contract.mjs`, que já registra o contrato inteiro no Ajv 2020 com o vocabulário da raiz do OpenAPI; conferido num script com os 498 schemas de pedido e resposta do contrato do `board` compilando no modo estrito.

### 01.29: Dependências e grafo do e2e

- **Opções**: 1) `ajv` e `yaml` com `catalog:` nas `devDependencies` do `backoffice-e2e` (pelo `pnpm install`) e `board` nas `implicitDependencies`: ganha o e2e afetado quando o contrato do `board` muda, e o contrato no hash da tarefa; perde o e2e rodando no CI também quando só o Java do `board` muda. 2) só as dependências: perde porque a mudança do contrato não afetaria o e2e no `nx affected` do CI. 3) pôr o contrato só nos `inputs` do `e2e`: perde o mesmo, porque `affected` olha o dono do arquivo, e não os inputs.
- **Escolhida**: 1 (recomendada).
- **Por quê**: `AGENTS.md` da raiz (dependência nova entra no catálogo; `ajv` 8.20.0 e `yaml` 2.9.0 já estão nele); `.github/workflows/ci.yml` (o e2e roda só com projeto de e2e afetado); o BFF fez o mesmo pelo contrato nos inputs do `test` (01.25), mas o BFF já depende do `board` pelo grafo.

### 01.29: Onde mora a fixture do `board`

- **Opções**: 1) automática no `session-test.ts`, em todo teste, com o quadro principal da base e as pessoas do workspace; o `mock-test.ts` continua só para as definições de processo: ganha todo spec abrindo `/quadro` sem semear nada e os specs de quadro sem depender do mock; perde nada (o fake é em memória). 2) só no `mock-test.ts`: perde porque os specs de quadro sem processo continuariam presos ao reset do mock. 3) fixture opcional: perde porque o spec que abre o quadro sem pedi-la cairia no rewrite do Next sem BFF.
- **Escolhida**: 1 (recomendada).
- **Por quê**: rule `login-required` (o e2e simula o BFF no navegador pela fixture de `src/support`); `session-test.ts` já era a simulação do BFF (`/auth/session` e o repasse); o painel lê as pessoas por `GET /access/workspaces/{id}` (registro do 01.26, parte 4), que a mesma fixture responde.

### 01.29: Falha e lentidão no `board` simulado

- **Opções**: 1) o fake lê o mesmo `x-mock-scenario` que o `mockScenario` já põe nas chamadas a `/panel-api/*`: `slow` atrasa o sucesso em 1,5 s, `error` responde 500 e `unavailable` responde 502 `board_unavailable` (o que o BFF devolve quando o `board` não responde), no corpo de erro do `board`: ganha os specs de falha sem apoio novo; perde nada. 2) um apoio próprio do `board` (`board.failNext`): perde porque duplica o `mockScenario` e muda os specs de falha sem ganho.
- **Escolhida**: 1 (recomendada).
- **Por quê**: `support/mock-scenario.ts` (o cabeçalho entra só em `/panel-api/*` e segue pelo `fallback`); registro do 01.25 (`502 board_unavailable` do BFF); `api-result.ts` do painel (500 e 502 são `server`, falha passageira do `command-board-store.ts`).

### 01.29: O conflito do documento no e2e

- **Opções**: 1) os dois testes de "Recarregar do servidor" e "Manter a minha versão" saem com o aviso do documento (saiu no 01.28), e entra o cenário do `412`: com o card aberto, o registro muda direto no `board` simulado (a mudança de outra pessoa), a edição da descrição sai com a revisão antiga, e a tela mostra "Este item mudou em outro lugar..." e o título do servidor, sem gravar a descrição: ganha o comportamento atual coberto; perde nada. 2) apagar os testes de conflito sem substituto: perde a cobertura do `412`, que o plano pede.
- **Escolhida**: 1 (recomendada).
- **Por quê**: decisões "O que reler no 412" (01.26) e "Aviso de gravação sem o conflito do documento" (01.28); plano, 01.29 ("`412` de revisão velha ganha ou ajusta cenário"); `board-errors.ts` (mensagem do `precondition_failed`).

### 01.29: Specs que mudaram de forma com o serviço

- **Opções**: 1) ajustar cada spec ao que a tela faz com o serviço: a gravação com falha usa o arraste (que a tela mostra na hora), porque o card criado só aparece com a resposta; o quadro novo ganha a primeira coluna pela tela, porque o `board` cria o quadro vazio; o progresso do pai conta os filhos diretos (`1/2 filhos`), como o serviço conta; a barreira "Conclusão espera as dependências" mostra a recusa do serviço (`409 card_blocked`); o "Ver diagrama" com a gravação pendente ou com falha conclui a etapa sem esperar a próxima, porque a transição do processo só aparece depois da resposta; o limite rígido passa a ser ligado só pelo menu da coluna e confere o `409 column_wip_limit`: ganha o e2e conferindo o que a tela faz hoje; perde nada. 2) mudar o painel para se comportar como antes: perde porque contraria as decisões do 01.26 ao 01.28 e o modelo do `board` (CopyCard, contagem dos filhos, quadro sem colunas).
- **Escolhida**: 1 (recomendada).
- **Por quê**: rule `testing-conventions` (teste errado de fato se ajusta, com o motivo); `intent-preview.ts` (sem prévia para `add-card` nem para a transição do processo); `CardView` do `board` (`doneChildren` dos filhos diretos); `CodePrefix.DEFAULT` e `CreateBoard` (quadro sem colunas); `board-errors.ts` (`card_blocked`).

### 01.29: O que sai do e2e e o que entra

- **Opções**: 1) saem o teste de desfazer de `board-cards.spec.ts` e o passo de desfazer da conversão do checklist (P54), "pessoas" e "colunas com limite" do diálogo de configuração (saíram no 01.26), `support/board-documents.ts`, a semeadura de `/boards` do `mock-server.ts` e do `mock-samples.ts` e a base `baseline/boards.json`; o `board-unsaved.spec.ts` fica, porque o aviso de saída continua na tela (`use-unsaved-warning.ts`); entram `board-access.spec.ts` (sessão sem `platformAdmin` e sem `boards:read`, `/sem-acesso` e o menu sem o "Quadro"), o campo do tipo (`PUT .../card-types/{typeId}/fields`) e o valor dele no card, o "Excluir" do próprio comentário (pela `user.personId` da sessão) e as iniciais do responsável escolhido entre os membros: ganha a cobertura do que a tela faz hoje; perde nada que a tela ainda faça. 2) manter os testes retirados com `fixme`: perde porque testariam o que não existe.
- **Escolhida**: 1 (recomendada).
- **Por quê**: P54 e inventário (o teste de desfazer sai); registros do 01.26 (parte 3), 01.27 e 01.28 ("O que o 01.29 precisa saber"); `use-unsaved-warning.ts` e `board-save-notice.tsx` no painel.

### 01.29: O que sai do mock

- **Opções**: 1) `/boards` sai do contrato (caminhos, 27 schemas e 3 exemplos só dele), dos dados (`seed/boards.json`), da amostra (`samples/board-document.json`), do gerador do Mockoon (coleção `boards`, o `DELETE` com 204, que só o quadro usava) e dos testes; o `smoke.sh` passa a conferir em `/process-definitions` o que conferia de genérico (ETag, `If-Match`, 412, 428, CORS, cenários, troca da coleção e purge), com ids que não existem no seed; o limite de 20 MB do corpo fica, com o motivo novo: ganha o mock só com o que tem tela usando; perde nada. 2) deixar o gerador do `DELETE` genérico, com teste num contrato montado: perde porque seria ramo sem uso real.
- **Escolhida**: 1 (recomendada).
- **Por quê**: P20 e ADR 0028 ("as rotas `/boards` saem do mock... O mock nunca responde por uma rota que já tem serviço real"); `apps/frontend/backoffice-mock/AGENTS.md` (o ambiente do Mockoon é gerado); o padrão do Mockoon é 100 MB (Context7), acima do `mem_limit` de 256m do container.

### 01.29: O que sai do painel, e o que fica

- **Opções**: 1) saem `quadro/demo/` (12 arquivos, 2.637 linhas), `board-document*.ts`, `storage.ts`, `process-consistency.ts`, `checklist-convert.ts`, `sample-board.ts`, `contract-project-file.ts` do quadro e `relation-mirror.ts` inteiro (o `relatedCardsOf` também só tinha uso em teste), com os specs (13 arquivos, 1.626 linhas), o `toArchiveEntry` de `stored-items.ts`, os `describe` de `mirrorRelation` e `relatedCardsOf` e o `BoardDocument` e o `NewBoardDocument` de `shared/api/contract.ts`; ficam `stored-items.ts` (`toConfig` e `toLanes`), `board-settings.ts`, `history.ts` e `board-change.ts`, que montam as fixtures de specs de módulos que continuam (`card-types`, `lane-guard`, `milestones`, `start-bindings`, `wip-limit`, `delegated-step`): ganha nenhum uso quebrado; perde quatro arquivos de produção usados só por specs. 2) tirar também os quatro e reescrever as fixtures dos specs vizinhos: perde porque mexe em specs de módulos fora do passo.
- **Escolhida**: 1 (recomendada).
- **Por quê**: pedido do passo ("o que ainda tiver uso real fora do mock e do e2e fica, com o motivo registrado"); decisão "O que sai além da lista do inventário" (01.28); `rg` sem referência aos arquivos retirados.

### 01.29: A situação que o "Ver diagrama" gravava no navegador

- **Opções**: 1) sai a gravação da situação da execução no `localStorage` (`backoffice:processos:execucoes:v1`), que nenhuma página lia (`RunViewStore.load` sem chamador), com `createBrowserRunViewStore`, `RUN_VIEW_REFUSED` e as props `run`, `keyPrefix` e `store` que só a alimentavam; fica a espera da gravação do quadro (`flush`) antes de abrir o diagrama, que lê do servidor: ganha o hook só com o que a página usa; perde nada. 2) manter a gravação: perde porque grava no navegador um estado que ninguém lê, contra o ADR 0018 (só as preferências de tela ficam no navegador).
- **Escolhida**: 1 (recomendada).
- **Por quê**: achado do 01.28 ("ainda grava no navegador a situação que nenhuma página lê"); `rg` da chave e do `load` no repositório; ADR 0028 (o quadro não guarda nada no `localStorage`); o e2e do "Ver diagrama" passou com a espera mantida.

### 01.30: Workspace da conferência

- **Opções**: 1) criar o workspace pela tela, em Administração > Espaços de trabalho, com a pessoa A, que administra a plataforma: ganha a conferência da tela de espaços no mesmo caminho de quem usa o painel; perde nada. 2) criar pelo `access`, com `POST /access/workspaces` pelo BFF, como o `smoke-local.sh`: perde porque o painel tem a tela e a rule `frontend-delivery` pede a conferência pela tela.
- **Escolhida**: 1 (recomendada).
- **Por quê**: o briefing pede a tela quando ela existe; `workspaces-screen.tsx` cria o espaço pelo mesmo `POST /access/workspaces`; a limpeza continua a do smoke (partição `WORKSPACE#<ws>` do `access`).

### 01.30: Membros do workspace e a pessoa sem `boards:read`

- **Opções**: 1) pela tela do espaço (abas Membros e Papéis), a pessoa A entra como membro com o papel Administrador e a pessoa B com um papel novo, "Sem quadros", só com "Ver processos"; B entra uma vez antes, sem workspace, para existir no `access`: ganha o caso de quem participa do espaço sem `boards:read` (o menu sem o "Quadro" e `/sem-acesso` com "Esta área não está liberada para você"), o caso de quem não participa de nenhum (visto na primeira entrada de B), os responsáveis do quadro e os nomes no histórico; perde nada. 2) B fora de qualquer workspace e A só administradora da plataforma: perde porque B veria o texto de quem não tem acesso nenhum, e não o de quem não tem a permissão do quadro, e o quadro ficaria sem responsáveis possíveis (os nomes vêm dos membros).
- **Escolhida**: 1 (recomendada).
- **Por quê**: o caso do passo é "entrar sem `boards:read`" e o briefing pede "Esta área não está liberada para você"; `board-readings.ts` dá nome às pessoas pelos membros do espaço; a busca de pessoas do `access` só acha quem já entrou uma vez.

### 01.30: Mock no ar durante a conferência

- **Opções**: 1) subir o `backoffice-mock` (`pnpm nx run backoffice-mock:up`) antes do BFF e desligá-lo antes da validação: ganha as definições de processo, que o painel lê do mock pelo BFF (`PANEL_API_BASE_URL` do `local-env.sh`), e com elas os casos do processo no card (etapa concluída e card filho só depois da resposta, "Etapas pendentes" com o responsável, histórico sem os registros do processo); perde nada. 2) conferir sem o mock: perde porque o catálogo de processos não abre e esses casos ficam sem ver.
- **Escolhida**: 1 (recomendada).
- **Por quê**: `apps/backend/backoffice-bff/README.md` (tradução para a API do painel); o briefing lista os casos do processo para ver aqui; o mock não é emulador de AWS (ADR 0018).

### 01.30: Como ver a recusa do limite rígido pelo serviço

- **Opções**: 1) duas abas com a mesma sessão: a primeira sobe o limite de Fazendo para 2 (vê 1 de 2), a segunda enche a coluna (2 de 2) e a primeira, que não sabe, arrasta outro card para lá: ganha o `409 column_wip_limit` do `board` na tela, porque com a ocupação conhecida a tela antecipa a recusa sem pedido; perde nada. 2) só o arraste para a coluna que a tela já sabe cheia: perde porque não chega pedido ao serviço.
- **Escolhida**: 1 (recomendada).
- **Por quê**: decisão "01.26: Conferência do limite e da trava na tela" (a tela antecipa o que já sabe e o `409` fica para quando outra pessoa encheu a coluna); a lista de requisições do navegador mostrou o arraste antecipado sem `POST .../moves` e o da aba velha com o `409`.

### 01.30: Defeito, cards velhos depois da recusa do limite

- **Sintoma**: depois do `409 column_wip_limit`, a tela relia a ocupação (Fazendo "2 de 2", A fazer "1"), mas não os cards: A fazer mostrava 2 cards com o selo 1, e Fazendo, 1 card com "Coluna cheia: 2 de 2".
- **Causa**: `wipRefusal` (`store/intent-refusal.ts`) só chamava `readLayout`, que relê as colunas e mantém os cards lidos; `withLanePage` só soma cards novos, e não tira o que saiu.
- **Opções**: 1) a recusa relê também a primeira página das duas colunas do movimento (a de destino e a de origem), com `rereadColumns` em `store/board-reads.ts` e `withRereadLane` em `store/service-cards.ts`, que troca os cards da coluna pelos lidos: ganha a tela igual ao serviço nas colunas que o aviso cita, com 2 leituras a mais só nessa recusa; perde as páginas seguintes já carregadas dessas colunas, que voltam a "Carregar mais". 2) reler o quadro inteiro (`readBoard`): perde porque lê todas as colunas e descarta as páginas carregadas de todas. 3) manter só a ocupação: perde porque a tela fica contradizendo o próprio aviso.
- **Escolhida**: 1 (recomendada).
- **Por quê**: decisão "01.26: Conferência do limite e da trava na tela" (o `409` é o caso de outra pessoa ter enchido a coluna, e a ocupação já era relida); rule `performance` (ler só o que usa).
- **Teste**: `board-workspace-api.spec.tsx` (a recusa mostra "De outra pessoa" em Em andamento), `store/intent-refusal.spec.ts` (relê `['doing', 'todo']`) e `store/board-reads.spec.ts` (`rereadColumns` troca os cards); os três falharam antes da correção.

### 01.30: Defeito, nome interno do campo no histórico

- **Sintoma**: o histórico do card dizia "Campo alterado: nota_fiscal." e "Campo alterado: valor.", com o nome do campo nos valores, e não o rótulo do tipo.
- **Causa**: o fato `card.fields-changed.v1` do `board` guarda só os nomes (`CardFact.CardFieldsChanged`), e `fieldsText` (`model/fact-text.ts`) os mostrava como vieram.
- **Opções**: 1) a tela traduz o nome pelo rótulo do campo no tipo do card (`FactNames.field`, montado em `store/board-readings.ts`); sem o card na tela, como o arquivado, procura em qualquer tipo do quadro; sem rótulo, fica o nome: ganha o texto certo sem mudar o contrato, como a tela já faz com coluna e tipo; perde o rótulo de campo que saiu do tipo, que mostra o nome. 2) o `board` gravar o rótulo no fato: perde porque muda o contrato do fato e o histórico já gravado.
- **Escolhida**: 1 (recomendada).
- **Por quê**: `FactNames` já resolve coluna, tipo e pessoa pelo que a tela conhece ("Os nomes que o fato guarda só pelo id"); o briefing manda não decidir mudança de contrato.
- **Teste**: `model/fact-text.spec.ts` (linha com `nota_fiscal` e o rótulo) e `kanban-card-details-api.spec.tsx` ("Campos alterados: Nota fiscal, Urgente."); os dois falharam antes.

### 01.30: Defeito, recusa do limite na criação

- **Sintoma**: criar card filho na coluna cheia mostrava "A coluna de destino está no limite de cartões. Seu cartão continua onde estava.", que fala de um card que não existe.
- **Causa**: o texto do `column_wip_limit` em `shared/api/board-errors.ts` foi escrito para o movimento, e é o que vale para toda intenção que não é movimento (`refusalOf`).
- **Opções**: 1) texto neutro no `code`, "A coluna de destino está no limite de cartões: nada mudou no quadro.", que serve ao movimento sem os nomes e à criação; o movimento com os nomes continua com "<coluna> está com N de M cartões. Seu cartão continua em <coluna>.": ganha a frase certa nos dois casos com uma linha; perde nada. 2) um texto próprio por intenção de criação (card, filho, cópia, item convertido): perde porque soma ramos para dizer a mesma coisa.
- **Escolhida**: 1 (recomendada).
- **Por quê**: `wipLimitMessage` já cobre o movimento com nomes; o teste "só diz a ocupação quando é o movimento" fixa que a criação usa o texto do `code`.
- **Teste**: `store/intent-refusal.spec.ts` ("na criação, diz que o quadro não mudou..."), que falhou antes.

### 01.30: Defeito, "Histórico" duas vezes no card arquivado

- **Sintoma**: "Ver" do card arquivado mostrava o título "Histórico" duas vezes (um `h4` e um `h3`).
- **Causa**: `dialogs/archived-card-content.tsx` envolvia o `ActivityList`, que já traz a seção e o título, em outra seção com título.
- **Correção**: o arquivado usa o `ActivityList` direto, com a seção e o título dele (a região continua "Histórico").
- **Teste**: `kanban-archive-api.spec.tsx` ("mostra o histórico do card arquivado com um título só"), que falhou antes.

### 01.30: Defeito, indicador de carregamento dentro de parágrafo

- **Sintoma**: ao gravar os campos do tipo, o console do navegador acusava "In HTML, <div> cannot be a descendant of <p>. This will cause a hydration error."
- **Causa**: em `dialogs/card-type-fields-editor.tsx`, o aviso "Salvando os campos…" era um `<p>` com o `CSpinner`, que é um `<div>`.
- **Correção**: o aviso vira `<div role="status">`, como o de `lane-page-state.tsx`.
- **Teste**: `dialogs/card-type-fields-refusal.spec.tsx` ("avisa a gravação sem pôr o indicador de carregamento dentro de um parágrafo", sem erro no console), que falhou antes.

### 01.30: Limpeza dos dados da conferência

- **Opções**: 1) apagar como o smoke do `board` (o mais completo dos smokes): os dois usuários no Cognito, os itens do `board` com `pk` `WS#<ws>#` (150), as versões do bucket com o prefixo `<ws>/` (nenhuma, sem anexo), a partição `WORKSPACE#<ws>` do `access` (meta, 2 papéis e 2 membros) e, das duas pessoas, o `PERSON#<id>`/`PROFILE` e o `IDENTITY#...`/`LINK`: ganha o Floci como estava antes da conferência; perde nada. 2) como o smoke do BFF, sem a pessoa no `access`: perde porque deixaria dois perfis `tela-0130` na busca de pessoas da tela de membros.
- **Escolhida**: 1 (recomendada).
- **Por quê**: decisão "01.24: Limpeza dos dados do smoke" (a pessoa sai também do `access`); o `access` não tem rota de exclusão de workspace nem de pessoa. Conferido depois: só os 4 usuários de antes no Cognito, nenhum item do `board`, nenhuma versão no bucket e nenhum item do `access` com o workspace ou as pessoas. O smoke do BFF da validação deixou mais um perfil `bff-smoke` no `access` (8 `PERSON` e 8 `IDENTITY`), o achado já registrado no 01.25.

### 01.30: Provisão e implantações na validação de fechamento

- **Opções**: 1) implantar de novo só o `backoffice-bff`, que mudou depois da implantação do 01.24 (`7ed0c32`, o `personId` na sessão), antes da conferência e do smoke dele, e pular `infra-local:local:provision` e os deploys do `access` e do `board`, sem mudança desde o 01.24 (`git log c5c3f25..HEAD` vazio para `apps/backend/board`, `apps/backend/access` e `infra/`) e sem mudança nesta etapa: ganha o Floci com o código atual de cada serviço sem reaplicar o que não mudou; perde nada. 2) rodar a lista inteira: perde porque reaplica a plataforma e implanta duas funções iguais às que estão no ar.
- **Escolhida**: 1 (recomendada).
- **Por quê**: briefing ("só se algo deles mudou nesta etapa"); as correções desta etapa são só do painel. Os smokes do `board` (47 conferências) e do BFF (50, no modo HTTP e na Lambda) passaram contra as funções no ar.

### 01.30: Tamanho dos specs que cresceram

- **Opções**: 1) pôr cada teste novo no spec de quem ele testa, mesmo nos que já passavam de 300 linhas (`fact-text.spec.ts` foi de 313 para 320 e `board-workspace-api.spec.tsx`, de 481 para 482, com uma asserção a mais no teste que já existia): ganha o teste ao lado do caso vizinho; perde nada que não existisse. 2) dividir esses specs agora: perde porque é divisão por tamanho, fora do passo.
- **Escolhida**: 1 (recomendada).
- **Por quê**: rule `file-size-limits` ("não quebre módulo de forma mecânica sem alinhar"); rule `testing-conventions` (teste ao lado do código).

## Resumo do que foi feito

Escrito em 07/12/2026, ao fim da entrega. A entrega 01 está pronta na branch `feat/GH-4-board-and-cards` (issue #4): 30 passos concluídos (o 01.5 a 01.7 saíram do plano com a P03 = A), 94 commits sobre a `main`, sem push e sem PR. As 288 entradas acima trazem cada escolha com as opções; este resumo junta o que pesa mais.

### O que a entrega deixou pronto

- **Serviço `board`** (Java com Quarkus): o modelo explícito do ADR 0037, com agregados sem setters, comandos por intenção e fatos com autor e instante, depois de refazer o 01.10 a 01.12 quando o serviço tinha virado CRUD. O contrato tem 49 caminhos e 72 operações: quadros, colunas, cartões com página de 20, movimento por posição fracionária, tipos e campos, etiquetas, prazo, checklist, comentários, anexos, hierarquia, bloqueios, arquivo, cópia, relações, responsável, histórico e campos de transição. Toda escrita leva `Idempotency-Key`, e as edições levam `If-Match`.
- **`board-consumer`**: aplicação separada que lê o stream da tabela e move o pai para a coluna de conclusão quando o último filho chega lá (`parentFollowsChildren`), como `system`, de forma idempotente.
- **Infra**: a tabela do `board` com stream e TTL e o bucket dos anexos, os dois pelo Terraform no L2, com os parâmetros SSM canônicos; os módulos `dynamodb-table` e `s3-bucket`; os esquemas `card.created.v1` e `card.moved.v1` em `packages/contracts`.
- **`access`**: rota nova `GET /workspaces/{id}/members/{personId}`, que o `board` consulta para o responsável.
- **BFF**: repasse das 72 operações por lista explícita, conferida contra o OpenAPI do `board` por teste, e `user.personId` na sessão.
- **Painel**: o quadro só existe no serviço `board`. Ficaram uma porta por comandos, uma fila de intenções com chave de idempotência, releitura no `412`, o menu e a barreira por `boards:read` e o editor de campos do tipo. O modo do navegador saiu inteiro: 46 arquivos no 01.28 e mais 25 no 01.29 foram para a lixeira.
- **Mock e e2e**: `/boards` saiu do mock. O e2e simula o `board` no navegador, e cada pedido e cada resposta são conferidos contra o OpenAPI do serviço.
- **Floci**: `access`, `board`, `board-consumer` e `backoffice-bff` implantados e conferidos pelos smokes e pela tela.

### Validação de fechamento (07/12/2026)

- `pnpm nx affected -t lint`, `-t test`, `-t typecheck` e `-t build`: passaram. O painel rodou 401 arquivos e 3.749 testes; um teste estourou 5 s com o Gradle rodando junto e passou sozinho em 1,07 s, com a carga medida.
- Cobertura: `board-core` com 638 testes (99,82% das linhas e 97,98% dos ramos), `board` com 256 (99,31% e 95,62%), `access-core` com 84 (100% e 100%), `access` com 84 (100% e 91,07%) e o BFF entre 92,6% e 100% por pacote.
- `pnpm nx flociTest board`: 18 testes; `spotlessCheck`, `format:check`, `sync:check` e `check-instructions`: passaram.
- Smokes no Floci: `board` com 47 conferências e `backoffice-bff` com 50.
- E2E no Chromium: 134 testes em 4,1 min.
- Na tela (01.30): os casos do passo e os que o 01.28 e o 01.29 deixaram para ver ali foram conferidos com duas pessoas descartáveis, e os dados foram apagados depois.

### As escolhas que mais pesam, e por quê

- **Comando por intenção, e não `PATCH` de campos** (decidido pelo mantenedor no 01.12b): cada mudança de política gera um fato com nome, e o `PATCH` ficou só para texto.
- **Uma transação, um agregado, com exceção em lista fechada** (decidido pelo mantenedor; ADR 0037): criar, mover, arquivar, restaurar, copiar, trocar tipo, relacionar e excluir quadro gravam mais de um item numa transação, porque a regra só é exata assim no DynamoDB. Todo o resto respeita a regra.
- **Concorrência pela revisão do agregado** (01.13 e 01.14): `If-Match` e `412` na edição, até 3 tentativas só quando a revisão estava velha, e colunas gravadas inteiras com condição. Medido no Floci: dois pedidos juntos se resolvem; com quatro, um recebe `409`. A pausa com jitter ficou de fora, porque não melhorou a medida.
- **Nenhuma recusa lê índice** (01.3 e 01.18): o índice do DynamoDB atrasa, então limite de coluna, barreiras e contagem de filhos leem itens pela chave, com leitura forte. A contagem dos filhos por coluna fica no item do pai.
- **Posição fracionária portada** (01.8): nenhuma biblioteca madura da JVM serve, e a referência é CC0.
- **Campos por tipo como recorte de JSON Schema 2020-12** (P13; ADR 0035): o mesmo esquema serve ao backend e a um formulário futuro, com o validador `networknt` atrás de uma porta.
- **Anexo em JSON com base64, teto de 512.000 bytes, objeto antes do item** (P22, 01.17): o hash do corpo confere a repetição, e o item nunca aponta para um objeto que não existe. O preço é o objeto órfão se a gravação cair entre as duas escritas.
- **Barreira síncrona, reação assíncrona** (decidido pelo mantenedor; 01.18 e 01.18b): a barreira (`409 card_blocked`) é exata pela revisão; a reação vira um comando do consumidor, com o `eventId` como chave de idempotência.
- **Histórico como projeção síncrona e fatos internos na outbox** (decidido pelo mantenedor; ADR 0032): só os dois eventos com consumidor conhecido viraram contrato de integração, o que evita congelar cerca de 46 esquemas internos.
- **O `board` consulta o `access` a cada comando** (P03 = A; ADR 0033): sem infraestrutura nova nesta entrega. O prazo passou de 2 s para 5 s depois de medir a partida a frio do `access` no Floci.
- **BFF com lista explícita e uma rota `{proxy+}` no API Gateway** (01.25): o BFF não vira proxy aberto, e a lista não é duplicada na borda.
- **Retirada do modo do navegador só no 01.28** (01.26): antecipar obrigaria migrar 59 specs de tela no meio do trabalho da API.
- **E2E com o `board` simulado e conferido contra o OpenAPI** (P05; ADR 0028): o CI continua sem Floci, e o teste falha se a simulação sair do contrato.

### Correções que o orquestrador fez no trabalho dos agentes

- **Permissão da barreira** (`5e3b993`, 01.18b): a role da API do `board` não tinha `dynamodb:ConditionCheckItem`, que a barreira dos bloqueadores usa. O Floci não confere IAM, e na AWS o movimento com bloqueador falharia. A entrada "Achado de passagem" do 01.18b descreve o estado de antes da correção.
- **Commits do 01.18b refeitos**: o agente tinha deixado arquivos movidos no índice do git, e eles entraram num commit a que não pertenciam. Os dois commits locais foram desfeitos sem perda e refeitos por projeto. Desde então, os briefings proíbem os agentes de mexer no índice.
- **Erro de tipo num spec** (`f73041c`, 01.26 parte 2): a parte 1 criou um erro de tipo no spec da lista de execuções, que nenhum alvo do Nx acusa, porque o painel não tem checagem de tipos dos specs. A função passou a pedir só as leituras que usa.
- **Tamanho subestimado** (01.26 parte 3): o agente relatou "nenhum arquivo acima de 300 linhas", mas `service-board-commands.ts` tinha 365. A parte 4 o dividiu.
- **`personId` fora do escopo** (`7ed0c32`, 01.26): o escopo dado ao agente era só o painel, mas sem o `personId` na sessão não havia como mostrar "Excluir" só no comentário da própria pessoa. O orquestrador manteve a mudança, com o campo opcional e a decisão registrada.
- **Retornos conferidos antes de cada commit**: árvore e índice, buscas pelos arquivos retirados, checagem de tipos dos specs, formatação, tamanho dos arquivos, portas e dados descartáveis no Floci.

### Fase do PR #20 (07 e 08/12/2026)

**Decisões do mantenedor nesta fase**, todas registradas nas rules do projeto:

- Todo achado das verificações do PR é corrigido na causa raiz antes do merge, sem marcar, suprimir nem contornar (`github-tracking`; a parte do SonarCloud já estava na `ci-quality`). O alcance é o que a branch introduziu.
- Specs de teste têm limite de tamanho; documentos de spec e plano não; o bloco `describe` não conta no limite de função (`file-size-limits`).
- O repositório não tem bot de revisão: a revisão do PR é do mantenedor (`github-tracking`).
- Trabalho com vários agentes segue a rule nova `agent-orchestration`: até 3 agentes, arquivos exclusivos, validação só por quem orquestra, espelhando os alvos do CI e com o cache do Nx, espera sem `pgrep -f`, Gradle sem daemon, retorno em arquivo e o limite de memória do `heavy-run` intocado.
- O Nx subiu para 24.1.1 (só o Nx e os `@nx/*`; o ESLint 10 que o `nx migrate` oferecia ficou fora).

**O que mudou no código**, todo validado e commitado:

- SonarCloud: 162 issues da primeira análise e 21 trazidos pelas refatorações, todos corrigidos; quality gate verde.
- Verificação mecânica: os avisos desta branch corrigidos em Java (Card, raiz de composição, `DynamoCards`, recursos, fakes em `testFixtures`), no painel (funções e arquivos grandes, parâmetros nomeados, estado imutável, esperas pela condição real), no e2e, no mock e no `contracts`.
- CI: o `contracts` passou a emitir JavaScript para o `validate`; o Ultracache ficou desligado nas tarefas do Gradle, cujo hash não acompanhava as fontes e restaurava resultados antigos (GH-24).

**Falhas do orquestrador nesta fase**, corrigidas ou registradas:

- Ofereci marcar 15 achados do Sonar como aceitos, o que a rule `ci-quality` já proibia; o mantenedor recusou.
- Ofereci acompanhar a revisão do CodeRabbit sem conferir que o repositório não o usa; desfeito, e registrado na `github-tracking`.
- Escolhi a divisão do verificador de contratos sem conferir que o build só emitia declarações, e a minha validação consolidada não rodava o `validate` nem o `fmt` do CI; o CI pegou, e a validação passou a espelhar os alvos dele.
- Aceitei a saída 130 do Nx como sucesso por ter vindo depois de "Successfully"; era o sinal do lote do Gradle sem resultado.
- Deixei agentes validarem cada um o próprio pedaço, sem cache e com daemons ociosos, até a fila parar por memória; o mantenedor apontou, e a rule `agent-orchestration` nasceu disso.

**Pendências anteriores resolvidas nesta fase:** os arquivos acima de 300 linhas e as funções longas, a duplicação dos fakes e os parâmetros posicionais. Continuam: o erro de tipo antigo em `use-bff-session.spec.tsx:55` (já na `main`), o painel sem alvo de checagem de tipos dos specs, a menção a `prevent_destroy` na rule `security` e no guia de ordem de implantação, e os demais itens de "Pendências e limites".

### Melhorias vistas e não feitas (fora do escopo, à espera de decisão)

- O `settle()` está repetido em três kits de teste do painel: `service-screen-test-kit.tsx`, `use-board.spec.ts` e `use-board-test-kit.ts`.
- `quadro/use-board-screen.spec.tsx:32` tem um `NOTE` antigo dentro do corpo do teste.
- O `copiedText` de `quadro/model/fact-text.ts` não tem teste unitário.
- No diagrama da execução, o clique no índice antes de o React Flow medir os blocos gerava "Maximum update depth" no MiniMap. O spec espera o bloco, mas pode haver uma corrida real, de janela curta.
- Nenhum spec de tela confere as regras `parentFollowsChildren`, `parentWaitsChildren` e `doneWaitsBlockers`; só a janela de configuração. Os testes do serviço e o `flociTest` as cobrem.
- As marcas visuais de arraste, destaque e cor são conferidas pela classe CSS, sem papel nem rótulo.
- A lista de execuções e a caixa de tarefas usam `EmptyState` sem a API, em vez de `ErrorState`, que exige `onRetry`, e mexer em `shared/ui` saía do escopo.
- `stored-items.ts`, `board-settings.ts`, `history.ts` e `board-change.ts` ficaram em `quadro/model`, e só as fixtures de specs vizinhos os usam.
- O `use-run-diagram.ts` ainda espera o quadro ser gravado antes de abrir o diagrama.
- Da conferência na tela, sem correção:
  - `/quadro?quadro=` fica vazio no endereço antes do primeiro quadro;
  - o grupo "Administração" aparece no menu de quem não administra o espaço;
  - "Duplicar card" faz o mesmo que "Duplicar com filhos".

### Pendências e limites que pedem atenção

- **Antes do PR**:
  - o erro de tipo em `use-bff-session.spec.tsx:55` já existe na `main`;
  - o painel não tem alvo de checagem de tipos dos specs, e foi assim que o erro do `f73041c` passou;
  - a rule `security` e o guia de ordem de implantação ainda falam em `prevent_destroy`, mas o bucket usa `force_destroy` desligado (01.17).
- **Arquivos acima de 300 linhas**:
  - specs do painel: `card-intent-requests.spec.ts` (570), `use-process-catalog.spec.tsx` (543), `board-workspace-api.spec.tsx` (482) e `fact-text.spec.ts` (320);
  - código do painel: `board-contract.ts` (340);
  - `check-contracts.ts` de `packages/contracts` (374);
  - e2e: `process-runs.spec.ts` (369), `board-cards.spec.ts` (304) e `card-handlers.ts` (302);
  - mock: `contract.spec.mjs` (317).
- **Cobertura**: 10 arquivos alterados no painel ficaram abaixo de 90%, em linhas que já estavam sem teste antes.
- **Nada saiu do Floci**:
  - o build nativo com o `networknt` e com o S3 não foi feito;
  - a IAM só foi conferida à mão;
  - a política só-HTTPS do bucket não vale no Floci.
- **Riscos aceitos e registrados nos ADRs**:
  - objeto órfão no S3, só com log e sem varredura (ADR 0036);
  - quatro movimentos juntos na mesma coluna deixam um `409` (ADR 0037);
  - o stream em `LATEST` perde os fatos gravados antes do primeiro gatilho;
  - o `board` não sabe quando alguém sai do workspace, porque não há projeção.
- **Ambiente e ferramentas**:
  - o smoke do BFF deixa um perfil `bff-smoke` no `access` a cada execução;
  - o `golangci-lint` instalado não lê o Go 1.26;
  - o `openapi.yaml` do `access` ainda não passa no validador;
  - a proposta citada pelo plano (`docs/proposals/proposta-backend-kanban-processos-v0.md`) não existe no repositório.
- **Para fechar a issue #4**: push e PR (dependem de autorização) e o `Status` no Project.
