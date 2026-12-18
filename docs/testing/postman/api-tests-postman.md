# Testes da API com o Postman

| Ficheiro | O que é |
|---|---|
| `StudyMatch.postman_collection.json` | Coleção com todos os endpoints, descrições, exemplos de resposta e testes |
| `StudyMatch-local.postman_environment.json` | Ambiente: `baseUrl` (http://localhost:8080) e credenciais do administrador dos dados de demonstração |
| `generate-collection.js` | Gera a coleção a partir da lista de endpoints |

## Correr os testes no Postman
1. Arrancar o backend.
2. No Postman: **Import** → escolher os dois ficheiros `.json`.
3. Selecionar o ambiente **StudyMatch - local** (canto superior direito).
4. Na coleção **StudyMatch API** → **Run** → **Run StudyMatch API**, sem alterar a ordem.

Os pedidos dependem uns dos outros (os ids criados ficam em variáveis da coleção), por isso a coleção deve ser
corrida inteira e por ordem. Cada execução usa códigos/emails novos, por isso pode ser repetida.

A API usa sessões (cookie `JSESSIONID`) com três perfis: administrador, docente e aluno. A coleção inicia
sessão como administrador com as credenciais do ambiente (`adminEmail`, `adminPassword`) e cria ela própria as
contas de docente e de aluno que usa, com uma palavra-passe de teste gerada em cada execução.

O backend já não cria um administrador por omissão: o primeiro só é criado se a base de dados não tiver nenhum e
as variáveis `ADMIN_EMAIL` e `ADMIN_PASSWORD` estiverem definidas (ver o `README.md` na raiz do projeto). Os valores de
`adminEmail` e `adminPassword` no ambiente têm de ser os de um administrador que exista na base de dados.

**Atenção:** correr a coleção contra o backend ligado à MySQL (por exemplo, com os dados de demonstração) cria
dados de teste nessa base de dados (UC, curso, docentes, alunos e trabalhos com "Postman" ou "Teste" no nome).

## Gerar a documentação
Na coleção → **View documentation**. Para partilhar: **Publish** (link público) ou partilhar o workspace.

## Acrescentar ou alterar endpoints
Editar a lista `FOLDERS` em `generate-collection.js`, correr `node docs/testing/postman/generate-collection.js`
e voltar a importar a coleção no Postman (substitui a anterior).
