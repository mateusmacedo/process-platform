# Retorno: escrita da limpeza do Floci (31/12/2026)

Pedido: [implementar-374.md](../pedidos/implementar-374.md).

Parte "floci" implementada. O alvo `up` do `infra-local` agora roda `node scripts/prune-task-interfaces.mjs` antes de ligar o Floci. O script tira as interfaces de tarefa do ECS que sobraram no volume só no armazenamento `persistent` e sem container em execução montando o volume. Antes da troca, guarda a cópia e o registro em `backups/`. Ele sempre deixa a subida seguir.

Resultado final: `up-target.spec.mjs` 1/1 e `prune-task-interfaces.spec.mjs` 29/29, com cobertura de 98,94% em linhas e 97,61% em ramos. Biome (nos 8 arquivos), `check-floci-only` e `check-instructions` passaram. Nada rodou contra o Docker real.

Fora da minha lista, só relato:

- `check-legacy-name` acusa 2 problemas, em `plans/backend/GH-275-levantamento/retornos/achados-previa.md:139` e em `retornos/implementar-explicar.md:5`, de outros agentes.
- No Sonar, os `*.spec.mjs` de `infra/**` não contam como fonte nem como teste: a exclusão `**/*.spec.mjs` os tira das fontes e `infra` não está em `sonar.tests`. A cobertura de `infra/**` também é excluída (`sonar-project.properties`, linhas 12 a 24).

Como rodei:

- O Vitest rodou pelo `heavy-run`, um arquivo por vez, sem `nx`.
- As primeiras rodadas do Biome e dos `check-*` foram direto, fora do `heavy-run`; a última passou por ele.
- Li, sem alterar, a cópia em `/tmp/claude-backups/20261231_103801-floci/` para conferir os nomes dos campos (`subnetId`, `privateIpAddress`, `description`, `attachment`).

## Arquivos

- infra/local/scripts/prune-task-interfaces.mjs
- infra/local/scripts/prune-task-interfaces.spec.mjs
- infra/local/scripts/up-target.spec.mjs
- infra/local/vitest.config.mts
- infra/local/project.json
- infra/local/README.md
- infra/local/AGENTS.md
- docs/onboarding/local-aws-floci.md

## Testes

- `infra/local/scripts/up-target.spec.mjs`: limpa as interfaces órfãs antes de subir o Floci. Antes: Falhou por asserção: o primeiro comando do `up` era o `docker compose up`, e não `node scripts/prune-task-interfaces.mjs`. Depois: Passou (1/1).
- `infra/local/scripts/prune-task-interfaces.spec.mjs`: pruneTaskInterfaces: tira só as interfaces de tarefa; mantém a que tem attachment; volume em uso com aviso por sub-rede; soma das duas sub-redes não avisa; cinco formatos desconhecidos; sem arquivo e sem o que tirar; `hybrid`, `wal` e `memory`; falha do Docker na leitura e na troca. Antes: A suíte falhou no import: `Cannot find module './prune-task-interfaces.mjs'`. Depois: Passaram.
- `infra/local/scripts/prune-task-interfaces.spec.mjs`: dockerStore, dockerRunner e main: argumentos exatos de `docker ps` (sem `-a`), `--rm --no-deps`, volume inexistente sem `run`, `sh` real em pasta temporária (cópia, registro e modo do arquivo), falha na cópia e conteúdo truncado deixam o original intacto, pasta e tempo limite da chamada. Antes: A mesma falha no import do módulo inexistente. Depois: Passaram.
- `infra/local/scripts/prune-task-interfaces.spec.mjs`: roda como no alvo up e sai com 0 quando o Docker responde / quando o Docker falha (com `docker` falso no PATH). Antes: Escrito depois do código. Provei que protege a entrada quebrando de propósito a guarda `process.argv[1]`: os 2 casos falharam (saída vazia) e os outros 27 passaram. O script foi restaurado e conferido com `cmp`. Depois: Passaram (arquivo inteiro 29/29).

## Decisões

- Como gravar o registro e o arquivo novo com um stdin só Opções: 1) duas execuções do container (cópia e registro, depois a troca): cada stdin tem um sentido só, com um container a mais; 2) um script único separando o stdin com `head -c`: atômico em um comando, mas depende de o `head` não consumir bytes a mais Escolhida: 1 Por quê: É mais simples de ler e de testar; se a primeira falha, a troca não roda, e há teste para isso.
- Como executar o `sh` real nos testes sem Docker Opções: 1) `dataDir` como parâmetro do `dockerStore`, com padrão `/floci-data`; 2) exportar os scripts e testá-los soltos; 3) só comparar o texto do comando Escolhida: 1 Por quê: O teste exercita o `replace` e o `read` de ponta a ponta em pasta temporária; comparar texto passaria com `;` no lugar de `&&`.
- Como conferir que o temporário chegou inteiro Opções: 1) `wc -c` comparado ao tamanho calculado no Node; 2) `test -s` Escolhida: 1 Por quê: O `test -s` aceita um arquivo truncado; era o ponto do conferente.
- Onde decidir pelo modo de armazenamento Opções: 1) `storageMode()` na porta, com os resultados `memory` (só informa) e `unsupported-mode` (avisa) no núcleo; 2) decidir dentro do adaptador Docker Escolhida: 1 Por quê: A regra fica testada no núcleo, um caso por modo. `memory` não grava nada em disco, por isso não é aviso.
- O que a guarda de uso confere Opções: 1) container em execução montando o volume (`docker ps -q --filter volume=`); 2) também os containers com o rótulo `floci_namespace`; 3) `docker ps -a` Escolhida: 1 Por quê: É o desenho. Com `-a`, um Floci parado por `docker stop` bloquearia a limpeza para sempre; com o rótulo, um registry ou uma Lambda no ar também bloquearia.
- O que contar no aviso de sub-rede cheia Opções: 1) todas as interfaces gravadas, por `subnetId`; 2) só as de tarefa, por sub-rede; 3) a soma das sub-redes Escolhida: 1 Por quê: Toda interface ocupa um endereço, e o limite é de cada sub-rede. A mensagem não chama nenhuma de órfã, porque com o Floci no ar há vivas.
- A interface com `attachment` continua sendo poupada Opções: 1) manter a condição, sem afirmar que ela protege tarefa viva; 2) tirar a condição Escolhida: 1 Por quê: É mais conservador. Nos dados lidos ela é nula nas interfaces de tarefa, então a proteção real é o volume sem uso mais a premissa de que as tarefas não são gravadas.
- Exports do módulo em relação ao desenho Opções: 1) exportar o que os testes e o ponto de entrada usam (`STORE_FILE`, `pruneTaskInterfaces`, `dockerRunner`, `dockerStore`, `main`); 2) exportar também `splitTaskInterfaces` e `WARNING_THRESHOLD` Escolhida: 1 Por quê: A separação e o limite são testados pelo comportamento de `pruneTaskInterfaces`. O `dockerRunner` entrou para testar a chamada real do Docker com um executor falso.
- Idioma dos títulos dos testes Opções: 1) português, como a maioria dos `.spec.mjs` do repositório; 2) inglês, como `go-fmt-check.spec.mjs` e alguns `check-*` Escolhida: 1 Por quê: É o padrão predominante conferido nos `.spec.mjs` de `tools/` e de `scripts/` do painel. A convenção é mista, e o `AGENTS.md` não trata de título de teste.

## Não testado

- Tudo o que depende do Docker real: `docker compose config --format json`, `compose run --volume <nome>` com stdin e `-T`, `cp`, `mv` e `wc` na imagem `aws-cli`, usuário e dono dos arquivos no volume, e `docker ps --filter volume=`.
- O comando do README para restaurar uma cópia.
- O alvo `test` inferido pelo Nx para o `infra-local` (rodei o Vitest direto com o `vitest.config.mts`), além de `nx`, `pnpm lint` e `pnpm nx validate infra-local`.
- Se o Floci 2.7.0 tolera a pasta `backups/` (e um `.tmp` que sobre de uma troca recusada) dentro de `/app/data`.
- A premissa de que o Floci grava as interfaces e não as tarefas: antes da primeira limpeza real, quem orquestra deve parar, subir e comparar tarefas e interfaces.
- Se o Floci libera as interfaces ao trocar tarefa com ele no ar: se não liberar, entre duas subidas fica só o aviso.
- Duas sessões rodando o `up` ao mesmo tempo: há uma janela entre a conferência de uso e a troca.

## Revisão

Aprovado com ressalvas. Li o código, os testes e os documentos; não rodei testes, Docker nem nada que grave.

Perda de dado: a troca do arquivo está protegida contra falha no meio. A cópia e o registro são feitos antes, o temporário é conferido por tamanho e só então há `mv`. O nome do volume vem do `compose config`, o mesmo que o `up` usa. O ponto fraco é a corrida entre sessões (primeiro achado).

Subida com falha na limpeza: continua. O `try/catch` cobre toda chamada ao Docker, há tempo limite de 120 s por chamada, e o teste com `docker` falso confere a saída 0.

Testes: pela leitura, falhariam sem a correção (o módulo não existiria, o primeiro comando do `up` seria outro, e os casos de `&&`, `wc -c`, `cp -p` e argumentos exatos pegam as regressões). A lacuna é a ordem entre leitura e conferência de uso. Não achei violação das rules do escopo (`floci-only`, comentários, porta e adaptador).

Condição antes do uso real, porque o script já está no `up` e o primeiro `up` é a primeira limpeza de verdade: quem orquestra precisa conferir no Floci a premissa de que as tarefas não são gravadas, e o caminho com Docker real. Não foram provados `compose run --volume` com stdin, `cp`, `wc` e `mv` na imagem `aws-cli`, o dono dos arquivos, nem se o Floci tolera a pasta `backups/` dentro de `/app/data`.

Observação menor, sem achado próprio: se a troca falhar, o `.removed.json` já gravado lista como retirado o que continua no arquivo, e o `.tmp` fica no volume.

- médio: `infra/local/scripts/prune-task-interfaces.mjs:114`. A leitura do arquivo (`store.read()`, linha 114) vem antes da conferência de uso (`store.isInUse()`, linha 126), e a troca (linhas 226 a 230) não confere de novo se o volume continua sem uso nem se o arquivo ainda é o que foi lido. São containers de uso único em sequência, e nesse intervalo o Floci pode gravar ou ser ligado. Cenário: Duas sessões usam o mesmo volume, porque o nome do projeto é fixo no compose. (a) A sessão A roda `down` enquanto a B roda `up`: a B lê com o Floci ainda vivo, o Floci grava interfaces e para, o `docker ps` da B volta vazio e o `kept` calculado sobre o conteúdo velho sobrescreve o arquivo, perdendo o que foi gravado depois da leitura. (b) Entre o `isInUse` da sessão A e o `mv`, o `up` da sessão B liga o Floci, e a A troca o arquivo com o emulador no ar. O autor declarou a janela (b); a (a) vem só da ordem das chamadas. Correção: Chamar `store.isInUse()` antes de `store.read()`, para o conteúdo lido ser o de depois da parada. No script de troca, fazer o `mv` só se o arquivo ainda for igual à cópia recém-feita (por exemplo, `cmp`, se a imagem tiver, ou a soma `sha256sum`), e conferir `isInUse()` de novo logo antes da troca. Acrescentar um teste que afirme a ordem das chamadas, que hoje nenhum teste cobre.
- baixo: `infra/local/README.md:41`. A restauração documentada não desfaz a limpeza pelo caminho suportado: o `up` seguinte retira de novo exatamente o que foi restaurado, e não há opção para subir sem a limpeza. Cenário: Depois de atualizar a imagem do Floci (ou com a premissa de que as tarefas não são gravadas errada), a limpeza tira uma interface necessária. A pessoa roda o `down`, copia o backup de volta e roda `pnpm nx up infra-local`: a interface sai outra vez. Restam `docker start` ou `docker compose up` à mão, que perdem a liberação de `FLOCI_ECS_HOST_VOLUME_ROOTS`. Correção: Aceitar uma variável que pule a limpeza (por exemplo, `FLOCI_PRUNE_INTERFACES=false`), com teste, e citá-la na seção de restauração. Como alternativa, documentar no README o comando completo para subir sem a limpeza depois de restaurar.
