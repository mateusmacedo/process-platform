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

- **Opções**: 1) a aplicação inteira no processo (rotas, `Commands`, casos de uso, `CommandRecords` e adaptadores DynamoDB) gravando na tabela `playground-local-board`, com só a porta `Grants` simulada (o `AccessClient` com `@InjectMock`): ganha o recibo lido antes do caso de uso e a disputa da mesma chave no `CommandRecords`, sem implantar; perde a validação do token e o `access` de verdade. 2) só os casos de uso com os adaptadores, sem HTTP: ganha menos peças; perde o `Commands`, que é onde a repetição em sequência devolve o recibo. 3) o serviço implantado no Floci: ganha o runtime Lambda; perde as dependências da opção 4 da questão anterior.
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

- **Opções**: 1) a tabela do ambiente local (`playground-local-board`, do `infra-local-data`), com um workspace novo por teste e os itens dele apagados no fim; endereço, tabela e credenciais fictícias fixos no perfil: ganha nenhum recurso novo e nenhum vazamento para fora do Floci; perde a disputa com outros usos da mesma tabela (nenhum hoje). 2) tabela própria do teste: perde porque seria recurso novo no Terraform (um dono por recurso, ADR 0004) só para teste. 3) deixar os dados: perde com o acúmulo de cartões e histórico sem expiração.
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

## Resumo do que foi feito

Preenchido ao fim da entrega.
