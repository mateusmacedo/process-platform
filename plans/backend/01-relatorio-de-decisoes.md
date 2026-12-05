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

## Resumo do que foi feito

Preenchido ao fim da entrega.
