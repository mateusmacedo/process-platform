# Pedido ao backend: gravação que respeita o encerramento do espaço (#322)

Valem as `regras-comuns.md`. Leia a entrada 36 do relatório de decisões e as seções 1.4 a 1.6 do `../desenho-pacote-1.md`.

- No `integration`: criar, alterar e religar integração de entrada e webhook gravam na mesma transação uma condição sobre a marca (`pk = WS#<ws>`, `sk = CLOSED`): ela não pode existir. Se a gravação de hoje não é transação, passa a ser.
- No `board`: a mesma condição ao criar, alterar e religar automação.
- O encerramento grava a marca **antes** e lista com leitura consistente **depois**. As gravações do próprio encerramento não levam a condição.
- Marca presente: erro próprio do domínio (`workspaceDeleted`), com a resposta que o serviço já dá para espaço excluído, e não "conflito de versão". Diga como a transação cancelada é traduzida, pelo motivo de cada item.
- A criação recusada apaga o client de máquina, pelo caminho de falha que já existe. Se apagar falhar, o client fica registrado em log com o id, em nível de erro, sem o segredo.
- Permissão do DynamoDB (`ConditionCheckItem`): confira os `serverless.yml` e diga no retorno o que o devops precisa mudar.
- Não edite `src/test` nem `src/testFixtures` (é do `qa-322`). Liste no retorno os testes que faltam: gravação depois da marca, gravação antes da marca com o encerramento em seguida, e falha ao apagar o client.

Retorno: `retornos/backend-1-3b.md`.
