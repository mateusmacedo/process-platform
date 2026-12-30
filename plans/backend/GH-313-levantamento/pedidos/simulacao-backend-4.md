# Pedido ao backend: os achados da revisão do pacote 2

Leia antes: `regras-comuns.md`, `../retornos/simulacao-revisor.md` inteiro e a entrada 82 do relatório, que diz o que se decidiu em cada um.

1. **M1, M2, B1, B2, B4 e B5**, como a entrada 82 decide. M2 e o teste dele em `infra/terraform/modules/observability-stack`; confira a sintaxe do LogQL na documentação (Context7), porque o Loki daqui é o da versão fixada no módulo. B1 vale no serviço, no contrato e na mensagem de erro; confira se a chave que o painel manda (`crypto.randomUUID()`) passa.
2. **B3**: uma frase no ADR 0032 com o limite e o motivo.
3. **Testes que faltam** (sabotagens 7, 18 e 31): outra pessoa com a mesma chave na conferência; a regravação do próprio nome no conjunto; valor acima do teto das medidas.
4. **Exclusão do espaço**: confira se os conjuntos de exemplo, os nomes reservados e o contador saem com o espaço, como o resto dos dados do processo. Se não saem, corrija, com teste.
5. Onde o mesmo defeito de um achado existir em outro lugar deste pacote, corrija também, e diga onde.

Fluxo vermelho, verde, refatoração; cada `@Test` afirma no próprio corpo; diga a sabotagem de cada teste novo. `gofmt`, `go vet` e `go test` do BFF podem rodar pelo `~/.claude/bin/heavy-run`; `terraform fmt` e `terraform test` com `TF_DATA_DIR` fora do repositório; o Gradle é de quem orquestra. Retorno: `../retornos/simulacao-backend-4.md`.
