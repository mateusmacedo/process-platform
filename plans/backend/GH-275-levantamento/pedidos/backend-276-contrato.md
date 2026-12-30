# Pedido ao backend: lacunas do contrato da operação assistida

Leia antes: `regras-comuns.md`; `desenho-base-api.md`, seções 3.2 a 3.5, 4.3 e 4.4; a entrada 99 do relatório; a parte "Para quem orquestra" do retorno `frontend-276.md`.

1. **Configuração** (`GET` e `PUT` das configurações): a resposta traz também o teto do mês, o gasto comprometido e o mês a que se referem, na unidade que o domínio já usa, com nome que diga a unidade. Leitura só: o `PUT` não os aceita. A falha ao ler o gasto não impede de ver nem de trocar a configuração: escolha entre campo ausente e erro, com as opções no retorno.
2. **Sugestão** (`GET` de uma): a etapa atual (as da seção 3.3, com nomes estáveis em enum), a revisão e o prazo. A etapa muda quando muda de verdade no consumidor, e cada mudança aparece no canal de mudanças, sem gravar a cada parte mais do que já se grava. Se a etapa não estiver gravada hoje, grave-a no item que já é escrito em cada momento, sem transação nova quando der.
3. **Forma da parte**: compare a resposta com o desenho 3.2. Se o contrato gerado for a forma melhor, diga por quê e deixe; quem corrige o desenho é quem orquestra.
4. O BFF, se algum campo pedir (contrato e testes), e os READMEs dos dois.
5. Observabilidade: o que muda, pelo guia de recurso novo.

Fluxo vermelho, verde, refatoração, com testes seus: cada `@Test` afirma no próprio corpo; diga a sabotagem que derruba cada um. `gofmt`, `go vet` e `go test` do BFF podem rodar pelo `~/.claude/bin/heavy-run`; o Gradle é de quem orquestra. Retorno: `../retornos/backend-276-contrato.md`.
