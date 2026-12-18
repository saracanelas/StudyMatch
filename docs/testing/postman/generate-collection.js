/*
 * Gera a coleção Postman da API do StudyMatch (StudyMatch.postman_collection.json).
 *
 * Para acrescentar ou alterar um endpoint, edite a lista FOLDERS abaixo e corra:
 *     node docs/testing/postman/generate-collection.js
 * Depois volte a importar o ficheiro .json no Postman (substitui a coleção antiga).
 *
 * Os pedidos estão por ordem: correr a coleção inteira no Collection Runner cria os dados de teste de que os
 * pedidos seguintes precisam (UC, curso, docente, alunos, trabalhos, ...), inicia sessão com cada perfil
 * (administrador, docente, aluno) antes das pastas desse perfil e no fim apaga parte dos dados.
 */
const fs = require('fs');
const path = require('path');

const OUTPUT = path.join(__dirname, 'StudyMatch.postman_collection.json');

// ---------- helpers ----------

/** Teste do código de estado. */
const status = (code) =>
    `pm.test("Status ${code}", () => pm.response.to.have.status(${code}));`;

/** Teste de que a resposta de erro tem { "error": "..." }. */
const errorBody = () =>
    `pm.test("Resposta tem mensagem de erro", () => pm.expect(pm.response.json().error).to.be.a("string").and.not.empty);`;

/** Teste de que a resposta é uma lista. */
const isArray = () =>
    `pm.test("Resposta é uma lista", () => pm.expect(pm.response.json()).to.be.an("array"));`;

/** Teste de que a resposta tem estes campos. */
const hasFields = (...fields) =>
    `pm.test("Resposta tem ${fields.join(', ')}", () => { const b = pm.response.json(); ${fields
        .map((f) => `pm.expect(b).to.have.property("${f}");`)
        .join(' ')} });`;

/** Teste livre: nome e expressão booleana sobre o corpo `b`. */
const check = (name, expr) =>
    `pm.test(${JSON.stringify(name)}, () => { const b = pm.response.json(); pm.expect(${expr}).to.be.true; });`;

/** Guarda um campo da resposta numa variável da coleção. */
const save = (variable, field) =>
    `if (pm.response.code < 300) { pm.collectionVariables.set("${variable}", pm.response.json().${field}); }`;

/** Tempo de resposta razoável. */
const fast = () =>
    `pm.test("Responde em menos de 2 s", () => pm.expect(pm.response.responseTime).to.be.below(2000));`;

/** Valor de uma variável da coleção, para usar dentro de check(). */
const v = (name) => `pm.collectionVariables.get("${name}")`;

/**
 * Cria um pedido.
 *   method, url: método HTTP e caminho depois de {{baseUrl}}
 *   o.desc: descrição (Markdown) que aparece na documentação
 *   o.body: corpo JSON (objeto ou lista)
 *   o.tests: linhas de teste (além do tempo de resposta)
 *   o.pre: linhas do script pre-request
 *   o.example: { code, body } resposta de exemplo para a documentação
 */
function req(name, method, url, o = {}) {
    const item = {
        name,
        request: {
            method,
            header: o.body !== undefined ? [{ key: 'Content-Type', value: 'application/json' }] : [],
            url: urlObject(url),
            description: o.desc || '',
        },
        event: [],
    };
    if (o.body !== undefined) {
        // Ids guardados em variáveis vão sem aspas, para chegarem ao servidor como números
        const raw = JSON.stringify(o.body, null, 2).replace(/"\{\{(\w*Id\d?)\}\}"/g, '{{$1}}');
        item.request.body = { mode: 'raw', raw, options: { raw: { language: 'json' } } };
    }
    if (o.pre) {
        item.event.push({ listen: 'prerequest', script: { type: 'text/javascript', exec: o.pre } });
    }
    item.event.push({ listen: 'test', script: { type: 'text/javascript', exec: [...(o.tests || []), fast()] } });
    if (o.example) {
        const reason = { 200: 'OK', 201: 'Created', 204: 'No Content', 400: 'Bad Request', 401: 'Unauthorized',
            403: 'Forbidden', 404: 'Not Found', 409: 'Conflict', 422: 'Unprocessable Entity' }[o.example.code];
        item.response = [{
            name: `${o.example.code} ${reason}`,
            originalRequest: JSON.parse(JSON.stringify(item.request)),
            status: reason,
            code: o.example.code,
            _postman_previewlanguage: 'json',
            header: [{ key: 'Content-Type', value: 'application/json' }],
            body: o.example.body === undefined ? '' : JSON.stringify(o.example.body, null, 2),
        }];
    }
    return item;
}

function urlObject(p) {
    const [pathPart, queryPart] = p.split('?');
    const url = { raw: '{{baseUrl}}' + p, host: ['{{baseUrl}}'], path: pathPart.replace(/^\//, '').split('/') };
    if (queryPart) {
        url.query = queryPart.split('&').map((pair) => {
            const [key, value] = pair.split('=');
            return { key, value };
        });
    }
    return url;
}

const folder = (name, description, item) => ({ name, description, item });

/** Pedido de login de um perfil; guarda o id devolvido. */
function login(name, who, email, password, role, idVariable, extra = {}) {
    return req(name, 'POST', '/api/auth/login', {
        desc: `Inicia sessão como **${who}**. A sessão fica num cookie (\`JSESSIONID\`) que o Postman volta a enviar `
            + 'automaticamente nos pedidos seguintes.\n\n'
            + '**Corpo:** `email` e `password`.\n\n'
            + '**Respostas:** 200 sessão iniciada · 400 campos em falta · 401 credenciais erradas · 403 conta de docente ou aluno desativada.',
        pre: extra.pre,
        body: { email, password },
        tests: [status(200), hasFields('message', 'role', 'id', 'name', 'email'),
            check(`Perfil ${role}`, `b.role === "${role}"`), save(idVariable, 'id'), ...(extra.tests || [])],
        example: { code: 200, body: { message: 'Sessão iniciada com sucesso', role, id: 1, name: who, email: 'conta@studymatch.pt',
            ...(role === 'STUDENT' ? { studentNumber: 'T123456' } : {}) } },
    });
}

/** Pedido que um perfil não pode fazer: espera 403. */
const forbidden = (name, method, url, desc, body) =>
    req(name, method, url, {
        desc: `Controlo de acesso: ${desc} Espera-se 403.`,
        body,
        tests: [status(403), errorBody()],
        example: { code: 403, body: { error: 'Não tem permissão para fazer essa operação' } },
    });

// ---------- exemplos para a documentação ----------

const unitExample = { idUnit: 1, codeUnit: 'UC123456', nameUnit: 'UC de Teste Postman', ects: 6 };
const assignmentExample = {
    idAssignment: 1, idUnit: 1, codeUnit: 'UC123456', nameUnit: 'UC de Teste Postman', academicYear: '2026/27',
    name: 'Trabalho Prático 1', status: 'OPEN', createdAt: '2026-12-06T10:00:00', createdBy: 'Docente Postman',
    mode: 'ROLES', groupSize: 2, numberOfGroups: 0,
};
const member = { studentNumber: 'T123456', nameStudent: 'Aluno Postman', gradeAverage: 15.5, role: 'Líder', preferenceRank: 1 };
const QUIZ_ANSWERS = ['LEADER', 'ANALYTICAL', 'CREATIVE', 'ORGANIZER', 'EXECUTOR', 'LEADER',
    'LEADER', 'ANALYTICAL', 'CREATIVE', 'ORGANIZER', 'EXECUTOR', 'LEADER',
    'LEADER', 'ANALYTICAL', 'CREATIVE', 'ORGANIZER', 'EXECUTOR', 'LEADER'];

// ---------- endpoints ----------

const FOLDERS = [
    folder('1. Autenticação', 'Login e logout. A API usa sessões: depois do login o servidor devolve um cookie '
        + '`JSESSIONID` e cada endpoint só aceita os perfis indicados (ADMIN, TEACHER, STUDENT).', [
        req('Terminar sessão anterior', 'POST', '/api/auth/logout', {
            desc: 'Termina a sessão atual, se houver. Responde sempre 204, mesmo sem sessão.\n\n'
                + 'Aqui serve também para a coleção começar sem sessão.',
            pre: [
                '// Sufixo único por execução, para os códigos, emails e números criados não colidirem',
                'const suffix = String(Date.now()).slice(-6);',
                'pm.collectionVariables.set("suffix", suffix);',
                '// Palavra-passe das contas de teste criadas pela coleção (mínimo 8 caracteres)',
                'pm.collectionVariables.set("testPassword", "Pm" + suffix + "!teste");',
            ],
            tests: [status(204)],
            example: { code: 204 },
        }),
        req('Pedido sem sessão', 'GET', '/api/units', {
            desc: 'Controlo de acesso: sem sessão iniciada, os endpoints protegidos respondem 401.',
            tests: [status(401), errorBody()],
            example: { code: 401, body: { error: 'Sessão inválida ou expirada. Por favor faça login novamente.' } },
        }),
        req('Login com palavra-passe errada', 'POST', '/api/auth/login', {
            desc: 'Caso de erro: a palavra-passe não corresponde. Espera-se 401.',
            body: { email: '{{adminEmail}}', password: 'errada-123' },
            tests: [status(401), errorBody()],
            example: { code: 401, body: { error: 'Email ou palavra-passe incorretos' } },
        }),
        req('Login sem campos', 'POST', '/api/auth/login', {
            desc: 'Caso de erro: email e palavra-passe vazios. Espera-se 400.',
            body: { email: '', password: '' },
            tests: [status(400), errorBody()],
            example: { code: 400, body: { error: 'Indique o email e a palavra-passe' } },
        }),
        login('Login como administrador', 'administrador', '{{adminEmail}}', '{{adminPassword}}', 'ADMIN', 'adminSelfId'),
    ]),

    folder('2. Administradores', 'Gestão das contas de administrador. **Perfil:** ADMIN.', [
        req('Criar administrador', 'POST', '/api/admin', {
            desc: 'Cria um administrador. A palavra-passe é guardada cifrada e nunca é devolvida.\n\n'
                + '**Corpo:** `nameAdmin` (máx. 100), `emailAdmin` (email válido, máx. 100, não pode ser usado por outra conta), '
                + '`passwordAdmin` (mínimo 8 caracteres).\n\n'
                + '**Respostas:** 201 criado · 400 dados inválidos ou palavra-passe curta · 409 email já usado.',
            body: { nameAdmin: 'Admin Postman', emailAdmin: 'admin{{suffix}}@studymatch.pt', passwordAdmin: '{{testPassword}}' },
            tests: [status(201), hasFields('idAdmin', 'nameAdmin', 'emailAdmin'), save('adminId', 'idAdmin'),
                check('Não devolve a palavra-passe', '!("passwordAdmin" in b)')],
            example: { code: 201, body: { idAdmin: 2, nameAdmin: 'Admin Postman', emailAdmin: 'admin123456@studymatch.pt' } },
        }),
        req('Criar administrador com palavra-passe curta', 'POST', '/api/admin', {
            desc: 'Caso de erro: palavra-passe com menos de 8 caracteres. Espera-se 400.',
            body: { nameAdmin: 'Admin', emailAdmin: 'curta{{suffix}}@studymatch.pt', passwordAdmin: 'abc' },
            tests: [status(400), errorBody()],
            example: { code: 400, body: { error: 'A palavra-passe tem de ter pelo menos 8 caracteres' } },
        }),
        req('Criar administrador com email repetido', 'POST', '/api/admin', {
            desc: 'Caso de erro: o email já pertence a uma conta. Espera-se 409.',
            body: { nameAdmin: 'Admin', emailAdmin: 'admin{{suffix}}@studymatch.pt', passwordAdmin: '{{testPassword}}' },
            tests: [status(409), errorBody()],
        }),
        req('Criar administrador com email inválido', 'POST', '/api/admin', {
            desc: 'Caso de erro: email com formato errado. Espera-se 400.',
            body: { nameAdmin: 'Admin', emailAdmin: 'nao-e-email', passwordAdmin: '{{testPassword}}' },
            tests: [status(400), errorBody()],
            example: { code: 400, body: { error: 'Dados inválidos nos campos: emailAdmin' } },
        }),
        req('Listar administradores', 'GET', '/api/admin', {
            desc: 'Lista todos os administradores (sem palavras-passe).\n\n**Respostas:** 200.',
            tests: [status(200), isArray()],
            example: { code: 200, body: [{ idAdmin: 1, nameAdmin: 'Administrador', emailAdmin: 'admin@studymatch.pt' }] },
        }),
        req('Atualizar administrador', 'PUT', '/api/admin/{{adminId}}', {
            desc: 'Altera o nome, o email e, se `passwordAdmin` vier preenchida, a palavra-passe. Sem `passwordAdmin` mantém a atual.\n\n'
                + '**Respostas:** 200 · 400 · 404 não existe · 409 email já usado.',
            body: { nameAdmin: 'Admin Postman (editado)', emailAdmin: 'admin{{suffix}}@studymatch.pt' },
            tests: [status(200), check('Nome atualizado', 'b.nameAdmin.includes("editado")')],
        }),
        req('Eliminar a própria conta', 'DELETE', '/api/admin/{{adminSelfId}}', {
            desc: 'Caso de erro: um administrador não pode eliminar a própria conta. Espera-se 409.',
            tests: [status(409), errorBody()],
        }),
        req('Eliminar administrador', 'DELETE', '/api/admin/{{adminId}}', {
            desc: 'Elimina um administrador, que deixa de poder iniciar sessão.\n\n'
                + '**Respostas:** 204 · 404 não existe · 409 a própria conta ou o último administrador.',
            tests: [status(204)],
            example: { code: 204 },
        }),
        req('Eliminar administrador que não existe', 'DELETE', '/api/admin/{{adminId}}', {
            desc: 'Caso de erro: já foi eliminado. Espera-se 404.',
            tests: [status(404), errorBody()],
        }),
    ]),

    folder('3. Unidades curriculares', 'Criação, consulta e edição de unidades curriculares (UC). **Perfil:** ADMIN.', [
        req('Criar UC', 'POST', '/api/units', {
            desc: 'Cria uma unidade curricular.\n\n'
                + '**Corpo:** `codeUnit` (obrigatório, máx. 12, único), `nameUnit` (obrigatório, máx. 50), '
                + '`ects` (opcional, 1 a 60; sem valor fica o predefinido).\n\n'
                + '**Respostas:** 201 criada · 400 dados inválidos · 409 código já existe.',
            body: { codeUnit: 'UC{{suffix}}', nameUnit: 'UC de Teste Postman', ects: 6 },
            tests: [status(201), hasFields('idUnit', 'codeUnit', 'nameUnit', 'ects'), save('unitId', 'idUnit')],
            example: { code: 201, body: unitExample },
        }),
        req('Criar segunda UC', 'POST', '/api/units', {
            desc: 'Cria outra UC, usada nos trabalhos em modo cold start.',
            body: { codeUnit: 'UB{{suffix}}', nameUnit: 'Segunda UC de Teste', ects: 5 },
            tests: [status(201), save('unitId2', 'idUnit')],
        }),
        req('Criar UC com código repetido', 'POST', '/api/units', {
            desc: 'Caso de erro: o código já pertence a outra UC. Espera-se 409.',
            body: { codeUnit: 'UC{{suffix}}', nameUnit: 'Repetida' },
            tests: [status(409), errorBody()],
        }),
        req('Criar UC com dados inválidos', 'POST', '/api/units', {
            desc: 'Caso de erro: código vazio e ECTS fora do intervalo. Espera-se 400.',
            body: { codeUnit: '', nameUnit: 'Sem código', ects: 99 },
            tests: [status(400), errorBody()],
            example: { code: 400, body: { error: 'Dados inválidos nos campos: codeUnit, ects' } },
        }),
        req('Listar UC', 'GET', '/api/units', {
            desc: 'Lista todas as unidades curriculares.\n\n**Respostas:** 200.',
            tests: [status(200), isArray()],
            example: { code: 200, body: [unitExample] },
        }),
        req('Atualizar UC', 'PUT', '/api/units/{{unitId}}', {
            desc: 'Altera o código, o nome e (opcionalmente) os ECTS de uma UC. Sem `ects` mantém o valor atual.\n\n'
                + '**Respostas:** 200 · 400 · 404 UC não existe · 409 código já existe.',
            body: { codeUnit: 'UC{{suffix}}', nameUnit: 'UC de Teste Postman (editada)', ects: 7 },
            tests: [status(200), check('Nome atualizado', 'b.nameUnit.includes("editada")')],
        }),
        req('Atualizar UC que não existe', 'PUT', '/api/units/999999', {
            desc: 'Caso de erro: id inexistente. Espera-se 404.',
            body: { codeUnit: 'NAOEXISTE', nameUnit: 'X' },
            tests: [status(404), errorBody()],
        }),
    ]),

    folder('4. Cursos', 'Cursos e as unidades curriculares que os compõem. **Perfil:** ADMIN.', [
        req('Criar curso', 'POST', '/api/courses', {
            desc: 'Cria um curso e, se for enviado `unitIds`, associa-lhe essas UC na mesma transação.\n\n'
                + '**Corpo:** `codeCourse` (obrigatório, máx. 12, único), `nameCourse` (obrigatório, máx. 50), '
                + '`unitIds` (opcional, lista de ids de UC).\n\n'
                + '**Respostas:** 201 · 400 id de UC inválido · 404 UC não existe · 409 código já existe.',
            body: { codeCourse: 'C{{suffix}}', nameCourse: 'Curso de Teste Postman', unitIds: ['{{unitId}}'] },
            tests: [status(201), hasFields('idCourse', 'codeCourse', 'nameCourse', 'curricularUnits'),
                check('Tem a UC associada', 'b.curricularUnits.length === 1'), save('courseId', 'idCourse')],
            example: { code: 201, body: { idCourse: 1, codeCourse: 'C123456', nameCourse: 'Curso de Teste Postman', curricularUnits: [unitExample] } },
        }),
        req('Criar curso com código repetido', 'POST', '/api/courses', {
            desc: 'Caso de erro: código de curso já usado. Espera-se 409.',
            body: { codeCourse: 'C{{suffix}}', nameCourse: 'Repetido' },
            tests: [status(409), errorBody()],
        }),
        req('Criar curso com UC inexistente', 'POST', '/api/courses', {
            desc: 'Caso de erro: `unitIds` refere uma UC que não existe. Espera-se 404 e o curso não é criado.',
            body: { codeCourse: 'D{{suffix}}', nameCourse: 'Curso inválido', unitIds: [999999] },
            tests: [status(404), errorBody()],
        }),
        req('Listar cursos', 'GET', '/api/courses', {
            desc: 'Lista todos os cursos com as respetivas UC.\n\n**Respostas:** 200.',
            tests: [status(200), isArray()],
        }),
        req('Obter curso', 'GET', '/api/courses/{{courseId}}', {
            desc: 'Devolve um curso pelo id.\n\n**Respostas:** 200 · 404 não existe · 400 id não numérico.',
            tests: [status(200), hasFields('idCourse', 'curricularUnits')],
        }),
        req('Obter curso que não existe', 'GET', '/api/courses/999999', {
            desc: 'Caso de erro: id inexistente. Espera-se 404.',
            tests: [status(404), errorBody()],
        }),
        req('Obter curso com id inválido', 'GET', '/api/courses/abc', {
            desc: 'Caso de erro: o id no URL não é um número. Espera-se 400.',
            tests: [status(400), errorBody()],
            example: { code: 400, body: { error: 'O endereço pedido tem um valor inválido' } },
        }),
        req('Atualizar curso', 'PUT', '/api/courses/{{courseId}}', {
            desc: 'Altera código e nome e, se for enviado `unitIds`, substitui as UC do curso. Sem `unitIds` as UC mantêm-se.\n\n'
                + '**Respostas:** 200 · 400 · 404 · 409.',
            body: { codeCourse: 'C{{suffix}}', nameCourse: 'Curso de Teste Postman (editado)' },
            tests: [status(200), check('Mantém a UC', 'b.curricularUnits.length === 1')],
        }),
        req('Definir UC do curso', 'PUT', '/api/courses/{{courseId}}/units', {
            desc: 'Substitui as UC do curso pela lista de ids enviada (o corpo é só a lista, ex.: `[1, 2]`).\n\n'
                + '**Respostas:** 200 · 404 curso ou UC não existe.',
            body: ['{{unitId}}', '{{unitId2}}'],
            tests: [status(200), check('Tem as duas UC', 'b.curricularUnits.length === 2')],
        }),
    ]),

    folder('5. Docentes', 'Gestão dos docentes e das UC que lecionam. **Perfil:** ADMIN '
        + '(um docente só pode consultar os próprios dados, ver a pasta 9).', [
        req('Criar docente', 'POST', '/api/teachers', {
            desc: 'Cria um docente com conta de acesso e, se for enviado `unitIds`, as UC que leciona.\n\n'
                + '**Corpo:** `nameTeacher` (obrigatório, máx. 100), `emailTeacher` (email, único), '
                + '`password` (obrigatória, mínimo 8 caracteres), `unitIds` (opcional).\n\n'
                + '**Respostas:** 201 · 400 dados inválidos ou palavra-passe curta · 404 UC não existe · 409 email já existe.',
            body: { nameTeacher: 'Docente Postman', emailTeacher: 'prof{{suffix}}@studymatch.pt', password: '{{testPassword}}', unitIds: ['{{unitId}}'] },
            tests: [status(201), hasFields('idTeacher', 'nameTeacher', 'emailTeacher', 'curricularUnits', 'active'),
                check('Fica ativo', 'b.active === true'), save('teacherId', 'idTeacher')],
            example: { code: 201, body: { idTeacher: 1, nameTeacher: 'Docente Postman', emailTeacher: 'prof123456@studymatch.pt', curricularUnits: [unitExample], active: true } },
        }),
        req('Criar segundo docente', 'POST', '/api/teachers', {
            desc: 'Cria outro docente, usado para testar a ativação/desativação e o acesso aos dados de outro docente.',
            body: { nameTeacher: 'Outro Docente', emailTeacher: 'prof{{suffix}}b@studymatch.pt', password: '{{testPassword}}' },
            tests: [status(201), save('teacherId2', 'idTeacher')],
        }),
        req('Criar docente sem palavra-passe', 'POST', '/api/teachers', {
            desc: 'Caso de erro: a palavra-passe é obrigatória ao criar. Espera-se 400.',
            body: { nameTeacher: 'Sem password', emailTeacher: 'semp{{suffix}}@studymatch.pt' },
            tests: [status(400), errorBody()],
            example: { code: 400, body: { error: 'A palavra-passe é obrigatória' } },
        }),
        req('Criar docente com email repetido', 'POST', '/api/teachers', {
            desc: 'Caso de erro: email já usado. Espera-se 409.',
            body: { nameTeacher: 'Outro', emailTeacher: 'prof{{suffix}}@studymatch.pt', password: '{{testPassword}}' },
            tests: [status(409), errorBody()],
        }),
        req('Listar docentes', 'GET', '/api/teachers', {
            desc: 'Lista todos os docentes com as UC que lecionam e se estão ativos.\n\n**Respostas:** 200.',
            tests: [status(200), isArray()],
        }),
        req('Obter docente', 'GET', '/api/teachers/{{teacherId}}', {
            desc: 'Devolve um docente pelo id. O administrador vê qualquer um; um docente só o próprio.\n\n**Respostas:** 200 · 403 · 404.',
            tests: [status(200), hasFields('idTeacher', 'curricularUnits', 'active')],
        }),
        req('Obter docente que não existe', 'GET', '/api/teachers/999999', {
            desc: 'Caso de erro: id inexistente. Espera-se 404.',
            tests: [status(404), errorBody()],
        }),
        req('Atualizar docente', 'PUT', '/api/teachers/{{teacherId}}', {
            desc: 'Altera nome e email e, se forem enviados, a palavra-passe e as UC lecionadas (`unitIds`).\n\n'
                + '**Respostas:** 200 · 400 · 404 · 409 email já usado ou docente inativo.',
            body: { nameTeacher: 'Docente Postman (editado)', emailTeacher: 'prof{{suffix}}@studymatch.pt' },
            tests: [status(200), check('Nome atualizado', 'b.nameTeacher.includes("editado")')],
        }),
        req('Definir UC do docente', 'PUT', '/api/teachers/{{teacherId}}/units', {
            desc: 'Substitui as UC do docente pela lista de ids enviada (ex.: `[1, 2]`). UC fora da lista são retiradas.\n\n'
                + '**Respostas:** 200 · 404 docente ou UC não existe · 409 docente inativo.',
            body: ['{{unitId}}', '{{unitId2}}'],
            tests: [status(200), check('Leciona 2 UC', 'b.curricularUnits.length === 2')],
        }),
        req('Listar UC do docente', 'GET', '/api/teachers/{{teacherId}}/units', {
            desc: 'Lista as UC lecionadas pelo docente.\n\n**Respostas:** 200 · 403 · 404.',
            tests: [status(200), isArray()],
            example: { code: 200, body: [unitExample] },
        }),
        req('Desativar docente', 'PATCH', '/api/teachers/{{teacherId2}}/deactivate', {
            desc: 'Desativa um docente: deixa de poder iniciar sessão e perde as UC (têm de ser atribuídas a outro docente).\n\n'
                + '**Respostas:** 200 · 404.',
            tests: [status(200), check('Fica inativo', 'b.active === false')],
        }),
        req('Atualizar docente inativo', 'PUT', '/api/teachers/{{teacherId2}}', {
            desc: 'Caso de erro: um docente inativo não pode ser editado. Espera-se 409.',
            body: { nameTeacher: 'Outro Docente', emailTeacher: 'prof{{suffix}}b@studymatch.pt' },
            tests: [status(409), errorBody()],
        }),
        req('Login de docente desativado', 'POST', '/api/auth/login', {
            desc: 'Caso de erro: credenciais certas mas docente desativado. Espera-se 403 e não é criada sessão.\n\n'
                + 'A seguir volta-se a iniciar sessão como administrador.',
            body: { email: 'prof{{suffix}}b@studymatch.pt', password: '{{testPassword}}' },
            tests: [status(403), errorBody()],
        }),
        login('Login como administrador (outra vez)', 'administrador', '{{adminEmail}}', '{{adminPassword}}', 'ADMIN', 'adminSelfId'),
        req('Ativar docente', 'PATCH', '/api/teachers/{{teacherId2}}/activate', {
            desc: 'Volta a ativar um docente, que pode iniciar sessão outra vez (sem as UC que tinha).\n\n**Respostas:** 200 · 404.',
            tests: [status(200), check('Fica ativo', 'b.active === true')],
        }),
    ]),

    folder('6. Alunos', 'Gestão dos alunos. **Perfil:** ADMIN.', [
        req('Criar aluno', 'POST', '/api/students', {
            desc: 'Cria um aluno com conta de acesso.\n\n'
                + '**Corpo:** `numberStudent` (obrigatório, máx. 20, único), `nameStudent`, `emailStudent` (email, único), '
                + '`birthday` (opcional, data no passado `AAAA-MM-DD`), `enrollmentYear` (1950 a 2100), '
                + '`course` (obrigatório, `{ "idCourse": 1 }`), `password` (obrigatória, mínimo 8 caracteres).\n\n'
                + 'A média (`gradeAverage`) é calculada pelo servidor e não pode ser enviada.\n\n'
                + '**Respostas:** 201 · 400 dados inválidos, sem curso ou palavra-passe curta · 404 curso não existe · 409 número ou email já existe.',
            body: {
                numberStudent: 'T{{suffix}}', nameStudent: 'Aluno Postman', emailStudent: 'aluno{{suffix}}@studymatch.pt',
                birthday: '2004-05-10', enrollmentYear: 2023, course: { idCourse: '{{courseId}}' }, password: '{{testPassword}}',
            },
            tests: [status(201), hasFields('idStudent', 'numberStudent', 'nameStudent', 'emailStudent'),
                check('Não devolve a palavra-passe', '!("passwordStudent" in b) && !("password" in b)'),
                save('studentId', 'idStudent'), save('studentNumber', 'numberStudent')],
            example: { code: 201, body: {
                idStudent: 1, numberStudent: 'T123456', nameStudent: 'Aluno Postman', emailStudent: 'aluno123456@studymatch.pt',
                birthday: '2004-05-10', enrollmentYear: 2023, course: { idCourse: 1, codeCourse: 'C123456', nameCourse: 'Curso de Teste Postman' },
                gradeAverage: null } },
        }),
        req('Criar segundo aluno', 'POST', '/api/students', {
            desc: 'Cria outro aluno: os grupos precisam de pelo menos 2 alunos na UC.',
            body: {
                numberStudent: 'T{{suffix}}B', nameStudent: 'Segundo Aluno', emailStudent: 'aluno{{suffix}}b@studymatch.pt',
                enrollmentYear: 2023, course: { idCourse: '{{courseId}}' }, password: '{{testPassword}}',
            },
            tests: [status(201), save('studentId2', 'idStudent'), save('studentNumber2', 'numberStudent')],
        }),
        req('Criar aluno sem curso', 'POST', '/api/students', {
            desc: 'Caso de erro: o curso é obrigatório. Espera-se 400.',
            body: { numberStudent: 'S{{suffix}}', nameStudent: 'Sem curso', emailStudent: 'semcurso{{suffix}}@studymatch.pt', enrollmentYear: 2023, password: '{{testPassword}}' },
            tests: [status(400), errorBody()],
            example: { code: 400, body: { error: 'Indique o curso do estudante' } },
        }),
        req('Criar aluno com número repetido', 'POST', '/api/students', {
            desc: 'Caso de erro: número de aluno já usado. Espera-se 409.',
            body: { numberStudent: 'T{{suffix}}', nameStudent: 'Outro', emailStudent: 'outro{{suffix}}@studymatch.pt', enrollmentYear: 2023, course: { idCourse: '{{courseId}}' }, password: '{{testPassword}}' },
            tests: [status(409), errorBody()],
        }),
        req('Criar aluno com dados inválidos', 'POST', '/api/students', {
            desc: 'Caso de erro: email inválido, data de nascimento no futuro e ano fora do intervalo. Espera-se 400.',
            body: { numberStudent: 'X{{suffix}}', nameStudent: 'Inválido', emailStudent: 'mau-email', birthday: '2999-01-01', enrollmentYear: 1800, course: { idCourse: '{{courseId}}' }, password: '{{testPassword}}' },
            tests: [status(400), errorBody()],
            example: { code: 400, body: { error: 'Dados inválidos nos campos: birthday, emailStudent, enrollmentYear' } },
        }),
        req('Criar aluno com curso inexistente', 'POST', '/api/students', {
            desc: 'Caso de erro: `course.idCourse` não existe. Espera-se 404.',
            body: { numberStudent: 'Y{{suffix}}', nameStudent: 'Curso errado', emailStudent: 'cursoerrado{{suffix}}@studymatch.pt', enrollmentYear: 2023, course: { idCourse: 999999 }, password: '{{testPassword}}' },
            tests: [status(404), errorBody()],
        }),
        req('Listar alunos', 'GET', '/api/students', {
            desc: 'Lista todos os alunos.\n\n**Respostas:** 200.',
            tests: [status(200), isArray()],
        }),
        req('Obter aluno', 'GET', '/api/students/{{studentId}}', {
            desc: 'Devolve um aluno pelo id.\n\n**Respostas:** 200 · 404.',
            tests: [status(200), hasFields('idStudent', 'numberStudent')],
        }),
        req('Obter aluno que não existe', 'GET', '/api/students/999999', {
            desc: 'Caso de erro: id inexistente. Espera-se 404.',
            tests: [status(404), errorBody()],
        }),
        req('Atualizar aluno', 'PUT', '/api/students/{{studentId}}', {
            desc: 'Altera os dados de um aluno (mesmos campos que na criação). Sem `password` mantém a atual.\n\n'
                + '**Respostas:** 200 · 400 · 404 · 409.',
            body: { numberStudent: '{{studentNumber}}', nameStudent: 'Aluno Postman', emailStudent: 'aluno{{suffix}}@studymatch.pt', enrollmentYear: 2024, course: { idCourse: '{{courseId}}' } },
            tests: [status(200), check('Ano atualizado', 'b.enrollmentYear === 2024')],
        }),
        req('Importar alunos (CSV)', 'POST', '/api/students/import', {
            desc: 'Cria de uma vez os alunos lidos de um ficheiro CSV no frontend. É tudo ou nada: se uma linha tiver erros, '
                + 'não é criado nenhum aluno.\n\n'
                + '**Corpo:** `password` (palavra-passe inicial comum a todos, mínimo 8 caracteres) e `students`, uma lista '
                + 'de `{ "line": n, "student": { ... } }` em que `line` é a linha no ficheiro (o cabeçalho é a linha 1) e '
                + '`student` tem os mesmos campos que na criação de um aluno (sem `password`). Máximo 500 alunos.\n\n'
                + '**Respostas:** 201 `{ "created": n }` · 400 lista vazia, palavra-passe fraca ou linhas inválidas, com '
                + '`{ "error", "errors": [{ "line", "message" }] }` · 404 curso não existe.',
            body: {
                password: '{{testPassword}}',
                students: [
                    { line: 2, student: { numberStudent: 'I{{suffix}}1', nameStudent: 'Aluno Importado Um', emailStudent: 'importado{{suffix}}a@studymatch.pt', enrollmentYear: 2024, course: { idCourse: '{{courseId}}' } } },
                    { line: 3, student: { numberStudent: 'I{{suffix}}2', nameStudent: 'Aluno Importado Dois', emailStudent: 'importado{{suffix}}b@studymatch.pt', enrollmentYear: 2024, course: { idCourse: '{{courseId}}' } } },
                ],
            },
            tests: [status(201), check('Criou 2 alunos', 'b.created === 2')],
            example: { code: 201, body: { created: 2 } },
        }),
        req('Importar alunos com linhas inválidas', 'POST', '/api/students/import', {
            desc: 'Caso de erro: a linha 2 tem um número que já existe e a linha 3 tem um email inválido. Espera-se 400 com '
                + 'a lista de erros por linha, e nenhum aluno é criado.',
            body: {
                password: '{{testPassword}}',
                students: [
                    { line: 2, student: { numberStudent: '{{studentNumber}}', nameStudent: 'Número repetido', emailStudent: 'repetido{{suffix}}@studymatch.pt', enrollmentYear: 2024, course: { idCourse: '{{courseId}}' } } },
                    { line: 3, student: { numberStudent: 'J{{suffix}}', nameStudent: 'Email inválido', emailStudent: 'mau-email', enrollmentYear: 2024, course: { idCourse: '{{courseId}}' } } },
                ],
            },
            tests: [status(400), errorBody(),
                check('Erros nas linhas 2 e 3', 'Array.isArray(b.errors) && b.errors.map(e => e.line).join() === "2,3"')],
            example: { code: 400, body: { error: 'Nenhum estudante foi criado: corrija as linhas indicadas e volte a carregar o ficheiro.',
                errors: [{ line: 2, message: 'Já existe um estudante com o número T123456' },
                    { line: 3, message: 'Dados inválidos nos campos: email' }] } },
        }),
        req('Importar lista vazia', 'POST', '/api/students/import', {
            desc: 'Caso de erro: o ficheiro não tem alunos. Espera-se 400.',
            body: { password: '{{testPassword}}', students: [] },
            tests: [status(400), errorBody()],
            example: { code: 400, body: { error: 'O ficheiro não tem estudantes' } },
        }),
        req('Criar aluno a desativar', 'POST', '/api/students', {
            desc: 'Cria um aluno só para testar a desativação (desativar retira o aluno de todas as UC).',
            body: {
                numberStudent: 'D{{suffix}}', nameStudent: 'Aluno a Desativar', emailStudent: 'desativar{{suffix}}@studymatch.pt',
                enrollmentYear: 2023, course: { idCourse: '{{courseId}}' }, password: '{{testPassword}}',
            },
            tests: [status(201), save('studentId3', 'idStudent')],
        }),
        req('Desativar aluno', 'PATCH', '/api/students/{{studentId3}}/deactivate', {
            desc: 'Desativa um aluno: deixa de poder iniciar sessão (e perde a sessão aberta no pedido seguinte), sai de '
                + 'todas as UC e não pode ser editado enquanto estiver inativo. Os dados, inscrições e notas são mantidos, '
                + 'mas a média não é mostrada.\n\n**Respostas:** 200 aluno atualizado · 404.',
            tests: [status(200), check('Fica inativo', 'b.active === false'), check('Média escondida', 'b.gradeAverage === null')],
            example: { code: 200, body: { idStudent: 3, numberStudent: 'D123456', nameStudent: 'Aluno a Desativar',
                emailStudent: 'desativar123456@studymatch.pt', enrollmentYear: 2023, active: false, gradeAverage: null } },
        }),
        req('Atualizar aluno desativado', 'PUT', '/api/students/{{studentId3}}', {
            desc: 'Caso de erro: um aluno inativo tem de ser ativado antes de ser editado. Espera-se 409.',
            body: { numberStudent: 'D{{suffix}}', nameStudent: 'Outro Nome', emailStudent: 'desativar{{suffix}}@studymatch.pt', enrollmentYear: 2023, course: { idCourse: '{{courseId}}' } },
            tests: [status(409), errorBody()],
        }),
        req('Perfil de aluno desativado', 'GET', '/api/students/{{studentId3}}/profile', {
            desc: 'Caso de erro: o perfil de um aluno inativo não é mostrado. Espera-se 409.',
            tests: [status(409), errorBody()],
        }),
        req('Inscrever aluno desativado', 'POST', '/api/enrollments', {
            desc: 'Caso de erro: um aluno inativo não pode ser inscrito. Espera-se 409.',
            body: { studentId: '{{studentId3}}', unitId: '{{unitId}}' },
            tests: [status(409), errorBody()],
        }),
        req('Login de aluno desativado', 'POST', '/api/auth/login', {
            desc: 'Caso de erro: credenciais certas de um aluno desativado. Espera-se 403. Este pedido não altera a sessão '
                + 'do administrador.',
            body: { email: 'desativar{{suffix}}@studymatch.pt', password: '{{testPassword}}' },
            tests: [status(403), errorBody()],
        }),
        req('Ativar aluno', 'PATCH', '/api/students/{{studentId3}}/activate', {
            desc: 'Volta a ativar um aluno, que pode iniciar sessão outra vez (as UC não são repostas).\n\n**Respostas:** 200 · 404.',
            tests: [status(200), check('Fica ativo', 'b.active === true')],
        }),
        req('Ativar aluno que não existe', 'PATCH', '/api/students/999999/activate', {
            desc: 'Caso de erro: id inexistente. Espera-se 404.',
            tests: [status(404), errorBody()],
        }),
    ]),

    folder('7. Inscrições e notas', 'Inscrição de alunos (por id) em UC e respetivas notas, usadas para calcular o perfil e a média. '
        + '**Perfil:** ADMIN (as notas só podem ser lançadas pelo docente da UC, ver a pasta 9).', [
        req('Inscrever aluno numa UC', 'POST', '/api/enrollments', {
            desc: 'Inscreve um aluno numa UC no ano letivo atual (`academicYear`). O aluno pode voltar a inscrever-se na '
                + 'mesma UC noutro ano; conta a melhor nota.\n\n**Corpo:** `studentId`, `unitId`.\n\n'
                + '**Respostas:** 201 · 400 faltam campos · 404 aluno ou UC não existe · 409 já inscrito neste ano letivo ou aluno desativado.',
            body: { studentId: '{{studentId}}', unitId: '{{unitId}}' },
            tests: [status(201), hasFields('idEnrollment', 'academicYear'), save('enrollmentId', 'idEnrollment')],
        }),
        req('Inscrever aluno já inscrito', 'POST', '/api/enrollments', {
            desc: 'Caso de erro: o aluno já está inscrito na UC neste ano letivo. Espera-se 409.',
            body: { studentId: '{{studentId}}', unitId: '{{unitId}}' },
            tests: [status(409), errorBody()],
        }),
        req('Inscrever aluno inexistente', 'POST', '/api/enrollments', {
            desc: 'Caso de erro: aluno não existe. Espera-se 404.',
            body: { studentId: 999999, unitId: '{{unitId}}' },
            tests: [status(404), errorBody()],
        }),
        req('Listar todas as inscrições', 'GET', '/api/enrollments', {
            desc: 'Lista as inscrições dos alunos ativos, com aluno, UC, ano letivo e nota.\n\n**Respostas:** 200.',
            tests: [status(200), isArray()],
        }),
        req('Listar inscrições da UC', 'GET', '/api/units/{{unitId}}/enrollments', {
            desc: 'Lista os alunos ativos inscritos numa UC, com o ano letivo e as notas (sem email, data de nascimento ou curso), '
                + 'do ano mais recente para o mais antigo. '
                + 'Administrador, ou docente da UC.\n\n**Respostas:** 200 · 403 · 404.',
            tests: [status(200), isArray()],
            example: { code: 200, body: [{ idEnrollment: 1, idStudent: 1, idUnit: 1, numberStudent: 'T123456', nameStudent: 'Aluno Postman', academicYear: '2026/27', cuGrade: 15.5 }] },
        }),
        req('Listar inscrições do aluno', 'GET', '/api/students/{{studentId}}/enrollments', {
            desc: 'Lista as UC em que um aluno está inscrito, com as notas (lista vazia se o aluno estiver desativado).\n\n**Respostas:** 200 · 404.',
            tests: [status(200), isArray()],
        }),
        forbidden('Lançar nota como administrador', 'PUT', '/api/enrollments/{{enrollmentId}}/grade',
            'o administrador pode ver as notas mas não lançá-las (só o docente da UC).', { grade: 15.5 }),
        forbidden('Importar notas como administrador', 'POST', '/api/units/{{unitId}}/grades/import',
            'só o docente da UC importa notas.', { grades: [{ line: 2, numberStudent: '{{studentNumber}}', grade: 15 }] }),
        req('Perfil do aluno', 'GET', '/api/students/{{studentId}}/profile', {
            desc: 'Devolve o perfil do aluno calculado a partir das notas (média ponderada pelos ECTS e notas por UC).\n\n'
                + '**Respostas:** 200 · 404 aluno não existe · 409 aluno desativado · 422 uma das notas é inválida.',
            tests: [status(200), hasFields('idStudent', 'numberStudent', 'gradeAverage', 'grades')],
            example: { code: 200, body: { idStudent: 1, numberStudent: 'T123456', gradeAverage: 15.5,
                grades: [{ idUnit: 1, codeUnit: 'UC123456', nameUnit: 'UC de Teste Postman', ects: 7, grade: 15.5 }] } },
        }),
        req('Perfil de aluno que não existe', 'GET', '/api/students/999999/profile', {
            desc: 'Caso de erro: aluno inexistente. Espera-se 404.',
            tests: [status(404), errorBody()],
        }),
    ]),

    folder('8. Alunos da UC', 'Alunos associados a uma UC (pelo número de aluno) no ano letivo atual, para os trabalhos de grupo. '
        + '**Perfil:** ADMIN (o docente da UC pode listar).', [
        req('Associar aluno à UC', 'POST', '/api/units/{{unitId}}/students', {
            desc: 'Associa um aluno (pelo número) à UC no ano letivo atual. Se a UC já tiver trabalhos configurados, o aluno é notificado.\n\n'
                + '**Corpo:** `studentNumber` (só letras e números, máx. 20).\n\n'
                + '**Respostas:** 201 · 400 número inválido · 404 UC não existe · 409 já associado ou removido (tem de ser reativado).',
            body: { studentNumber: '{{studentNumber}}' },
            tests: [status(201), check('Devolve o número', `b.studentNumber === ${v('studentNumber')}`)],
            example: { code: 201, body: { studentNumber: 'T123456' } },
        }),
        req('Associar segundo aluno à UC', 'POST', '/api/units/{{unitId}}/students', {
            desc: 'Associa o segundo aluno: a configuração de grupos precisa de pelo menos 2 alunos na UC.',
            body: { studentNumber: '{{studentNumber2}}' },
            tests: [status(201)],
        }),
        req('Associar aluno à segunda UC', 'POST', '/api/units/{{unitId2}}/students', {
            desc: 'Associa os alunos à segunda UC, usada no trabalho em modo cold start.',
            body: { studentNumber: '{{studentNumber}}' },
            tests: [status(201)],
        }),
        req('Associar segundo aluno à segunda UC', 'POST', '/api/units/{{unitId2}}/students', {
            desc: 'Associa o segundo aluno à segunda UC.',
            body: { studentNumber: '{{studentNumber2}}' },
            tests: [status(201)],
        }),
        req('Associar aluno já associado', 'POST', '/api/units/{{unitId}}/students', {
            desc: 'Caso de erro: aluno já associado à UC. Espera-se 409.',
            body: { studentNumber: '{{studentNumber}}' },
            tests: [status(409), errorBody()],
        }),
        req('Associar aluno com número inválido', 'POST', '/api/units/{{unitId}}/students', {
            desc: 'Caso de erro: número com caracteres não permitidos. Espera-se 400.',
            body: { studentNumber: 'abc-123!' },
            tests: [status(400), errorBody()],
            example: { code: 400, body: { error: 'O número de aluno só pode ter letras e números (máximo 20)' } },
        }),
        req('Listar alunos da UC', 'GET', '/api/units/{{unitId}}/students', {
            desc: 'Lista os números dos alunos ativos da UC no ano letivo atual.\n\n**Respostas:** 200 · 403 · 404.',
            tests: [status(200), isArray(), check('Tem os 2 alunos', 'b.length === 2')],
            example: { code: 200, body: ['T123456', 'T123456B'] },
        }),
        req('Remover aluno da UC', 'DELETE', '/api/units/{{unitId}}/students/{{studentNumber2}}', {
            desc: 'Retira o aluno da UC: a associação fica inativa (pode ser reativada) e sai dos grupos guardados.\n\n**Respostas:** 204 · 404.',
            tests: [status(204)],
            example: { code: 204 },
        }),
        req('Listar alunos removidos da UC', 'GET', '/api/units/{{unitId}}/students/inactive', {
            desc: 'Lista os números dos alunos removidos da UC no ano letivo atual.\n\n**Respostas:** 200 · 404.',
            tests: [status(200), isArray(), check('Inclui o aluno removido', `b.includes(${v('studentNumber2')})`)],
            example: { code: 200, body: ['T123456B'] },
        }),
        req('Reativar aluno na UC', 'POST', '/api/units/{{unitId}}/students/{{studentNumber2}}/reactivate', {
            desc: 'Volta a associar à UC um aluno que tinha sido removido.\n\n**Respostas:** 200 · 400 · 404 · 409 já está ativo.',
            tests: [status(200), hasFields('studentNumber')],
            example: { code: 200, body: { studentNumber: 'T123456B' } },
        }),
        req('Reativar aluno já ativo', 'POST', '/api/units/{{unitId}}/students/{{studentNumber2}}/reactivate', {
            desc: 'Caso de erro: o aluno já está ativo. Espera-se 409.',
            tests: [status(409), errorBody()],
        }),
        forbidden('Configurar grupos como administrador', 'POST', '/api/assignments/999999/group-configuration',
            'só o docente da UC cria a configuração de grupos.', { numberOfStudents: 2, roles: ['Líder', 'Programador'] }),
    ]),

    folder('9. Área do docente', 'Pedidos feitos com sessão de **docente** (TEACHER): dados próprios, notas, '
        + 'trabalhos de grupo e configuração dos grupos. Só nas UC que leciona.', [
        login('Login como docente', 'docente', 'prof{{suffix}}@studymatch.pt', '{{testPassword}}', 'TEACHER', 'teacherSelfId'),
        forbidden('Listar alunos como docente', 'GET', '/api/students', 'a gestão de alunos é só do administrador.'),
        req('Obter os próprios dados', 'GET', '/api/teachers/{{teacherId}}', {
            desc: 'Um docente pode consultar os próprios dados.\n\n**Respostas:** 200.',
            tests: [status(200), check('É o próprio', `b.idTeacher === Number(${v('teacherId')})`)],
        }),
        forbidden('Obter dados de outro docente', 'GET', '/api/teachers/{{teacherId2}}', 'um docente não vê os dados de outro docente.'),
        req('Importar notas (CSV)', 'POST', '/api/units/{{unitId}}/grades/import', {
            desc: 'O docente da UC regista as notas lidas de um ficheiro CSV, nas inscrições do ano letivo atual. É tudo '
                + 'ou nada: se uma linha tiver erros, nenhuma nota é alterada.\n\n'
                + '**Corpo:** `grades`, uma lista de `{ "line", "numberStudent", "grade" }` (`line` é a linha no ficheiro; o '
                + 'cabeçalho é a linha 1). Máximo 500 notas.\n\n**Perfil:** TEACHER da UC.\n\n'
                + '**Respostas:** 200 `{ "imported": n }` · 400 lista vazia ou linhas inválidas, com `{ "error", "errors": '
                + '[{ "line", "message" }] }` · 403 não leciona a UC · 404 UC não existe.',
            body: { grades: [{ line: 2, numberStudent: '{{studentNumber}}', grade: 14 }] },
            tests: [status(200), check('Importou 1 nota', 'b.imported === 1')],
            example: { code: 200, body: { imported: 1 } },
        }),
        req('Importar notas com linhas inválidas', 'POST', '/api/units/{{unitId}}/grades/import', {
            desc: 'Caso de erro: a linha 2 tem nota acima de 20, a linha 3 um aluno não inscrito na UC e a linha 4 repete o '
                + 'aluno da linha 2. Espera-se 400 com os erros por linha, e nenhuma nota é alterada.',
            body: { grades: [
                { line: 2, numberStudent: '{{studentNumber}}', grade: 25 },
                { line: 3, numberStudent: 'NAOINSCRITO', grade: 12 },
                { line: 4, numberStudent: '{{studentNumber}}', grade: 13 },
            ] },
            tests: [status(400), errorBody(),
                check('Erros nas linhas 2, 3 e 4', 'Array.isArray(b.errors) && b.errors.map(e => e.line).join() === "2,3,4"')],
            example: { code: 400, body: { error: 'Nenhuma nota foi registada: corrija as linhas indicadas e volte a carregar o ficheiro.',
                errors: [{ line: 2, message: 'A nota tem de estar entre 0 e 20' },
                    { line: 3, message: 'O estudante NAOINSCRITO não está inscrito em UC123456 no ano letivo 2026/27' },
                    { line: 4, message: 'O estudante T123456 já aparece na linha 2' }] } },
        }),
        req('Importar notas sem linhas', 'POST', '/api/units/{{unitId}}/grades/import', {
            desc: 'Caso de erro: o ficheiro não tem notas. Espera-se 400.',
            body: { grades: [] },
            tests: [status(400), errorBody()],
            example: { code: 400, body: { error: 'O ficheiro não tem notas' } },
        }),
        req('Lançar nota', 'PUT', '/api/enrollments/{{enrollmentId}}/grade', {
            desc: 'O docente da UC regista ou altera a nota de uma inscrição (0 a 20). `{ "grade": null }` apaga a nota.\n\n'
                + '**Perfil:** TEACHER da UC da inscrição.\n\n'
                + '**Respostas:** 200 · 400 nota fora de 0–20 · 403 não leciona a UC · 404 inscrição não existe · 409 aluno desativado.',
            body: { grade: 15.5 },
            tests: [status(200), check('Nota guardada', 'b.cuGrade === 15.5')],
            example: { code: 200, body: { idEnrollment: 1, idStudent: 1, idUnit: 1, numberStudent: 'T123456', nameStudent: 'Aluno Postman', academicYear: '2026/27', cuGrade: 15.5 } },
        }),
        req('Lançar nota inválida', 'PUT', '/api/enrollments/{{enrollmentId}}/grade', {
            desc: 'Caso de erro: nota acima de 20. Espera-se 400.',
            body: { grade: 25 },
            tests: [status(400), errorBody()],
            example: { code: 400, body: { error: 'A nota tem de estar entre 0 e 20' } },
        }),
        req('Listar inscrições da UC (docente)', 'GET', '/api/units/{{unitId}}/enrollments', {
            desc: 'O docente vê os alunos inscritos nas UC que leciona, com as notas.\n\n**Respostas:** 200.',
            tests: [status(200), isArray()],
        }),
        req('Criar trabalho', 'POST', '/api/units/{{unitId}}/assignments', {
            desc: 'O docente da UC cria um trabalho de grupo no ano letivo atual.\n\n'
                + '**Corpo:** `name` (obrigatório, único na UC nesse ano).\n\n'
                + '**Respostas:** 201 · 400 sem nome · 403 não leciona a UC · 404 UC não existe · 409 nome já usado.',
            body: { name: 'Trabalho Prático 1' },
            tests: [status(201), hasFields('idAssignment', 'idUnit', 'academicYear', 'name', 'status'),
                check('Fica aberto', 'b.status === "OPEN"'), save('assignmentId', 'idAssignment')],
            example: { code: 201, body: { ...assignmentExample, mode: null, groupSize: null } },
        }),
        req('Criar trabalho com nome repetido', 'POST', '/api/units/{{unitId}}/assignments', {
            desc: 'Caso de erro: a UC já tem um trabalho com esse nome este ano. Espera-se 409.',
            body: { name: 'Trabalho Prático 1' },
            tests: [status(409), errorBody()],
        }),
        req('Criar trabalho sem nome', 'POST', '/api/units/{{unitId}}/assignments', {
            desc: 'Caso de erro: nome vazio. Espera-se 400.',
            body: { name: '' },
            tests: [status(400), errorBody()],
            example: { code: 400, body: { error: 'O nome do trabalho é obrigatório', details: ['O nome do trabalho é obrigatório'] } },
        }),
        forbidden('Criar trabalho numa UC que não leciona', 'POST', '/api/units/999999/assignments',
            'o docente só cria trabalhos nas UC que leciona.', { name: 'Trabalho' }),
        req('Criar trabalho cold start', 'POST', '/api/units/{{unitId2}}/assignments', {
            desc: 'Cria um segundo trabalho, na segunda UC, para os grupos em modo cold start (a partir do quiz).',
            body: { name: 'Trabalho Cold Start' },
            tests: [status(201), save('assignmentId2', 'idAssignment')],
        }),
        req('Listar trabalhos da UC', 'GET', '/api/units/{{unitId}}/assignments', {
            desc: 'Lista os trabalhos da UC, do ano letivo mais recente para o mais antigo. Os arquivados só com `?includeArchived=true`.\n\n'
                + '**Perfil:** ADMIN, ou TEACHER da UC.\n\n**Respostas:** 200 · 403 · 404.',
            tests: [status(200), isArray(), check('Tem o trabalho criado', `b.some(a => a.idAssignment === Number(${v('assignmentId')}))`)],
            example: { code: 200, body: [assignmentExample] },
        }),
        req('Obter trabalho', 'GET', '/api/assignments/{{assignmentId}}', {
            desc: 'Devolve um trabalho.\n\n**Perfil:** ADMIN, TEACHER da UC ou STUDENT inscrito na UC nesse ano.\n\n**Respostas:** 200 · 403 · 404.',
            tests: [status(200), hasFields('idAssignment', 'name', 'status', 'mode', 'groupSize', 'numberOfGroups')],
            example: { code: 200, body: assignmentExample },
        }),
        req('Renomear trabalho', 'PATCH', '/api/assignments/{{assignmentId}}', {
            desc: 'O docente da UC muda o nome (`name`) e/ou arquiva o trabalho (`status: "ARCHIVED"`). Arquivar é definitivo.\n\n'
                + '**Respostas:** 200 · 400 nada enviado ou estado inválido · 403 · 404 · 409 arquivado ou nome já usado.',
            body: { name: 'Trabalho Prático 1 (renomeado)' },
            tests: [status(200), check('Nome atualizado', 'b.name.includes("renomeado")')],
        }),
        req('Alterar trabalho sem dados', 'PATCH', '/api/assignments/{{assignmentId}}', {
            desc: 'Caso de erro: nem nome nem estado. Espera-se 400.',
            body: {},
            tests: [status(400), errorBody()],
            example: { code: 400, body: { error: 'Indique o novo nome ou arquive o trabalho' } },
        }),
        req('Obter configuração inexistente', 'GET', '/api/assignments/{{assignmentId}}/group-configuration', {
            desc: 'Caso de erro: o trabalho ainda não tem configuração. Espera-se 404.',
            tests: [status(404), errorBody()],
        }),
        req('Criar configuração com roles a mais', 'POST', '/api/assignments/{{assignmentId}}/group-configuration', {
            desc: 'Caso de erro: o número de roles tem de ser igual ao número de alunos por grupo. Espera-se 400.',
            body: { numberOfStudents: 2, roles: ['Líder', 'Programador', 'Tester'] },
            tests: [status(400), errorBody()],
            example: { code: 400, body: { error: 'O número de roles tem de ser igual ao número de alunos',
                details: ['O número de roles tem de ser igual ao número de alunos'] } },
        }),
        req('Criar configuração com grupos maiores que a UC', 'POST', '/api/assignments/{{assignmentId}}/group-configuration', {
            desc: 'Caso de erro: a UC tem menos alunos do que um grupo precisa. Espera-se 400.',
            body: { numberOfStudents: 3, roles: ['Líder', 'Programador', 'Tester'] },
            tests: [status(400), errorBody()],
        }),
        req('Criar configuração por roles', 'POST', '/api/assignments/{{assignmentId}}/group-configuration', {
            desc: 'Cria a configuração de grupos do trabalho e notifica os alunos da UC. É final: não há PUT (para mudar, elimina-se e cria-se outra).\n\n'
                + '**Corpo:** `numberOfStudents` (2 a 10), `mode` (`ROLES`, por omissão, ou `COLD_START`), '
                + '`roles` (com ROLES: uma por aluno do grupo, máx. 50 caracteres cada; com COLD_START: não se envia).\n\n'
                + '**Perfil:** TEACHER da UC.\n\n'
                + '**Respostas:** 201 · 400 dados inválidos ou alunos insuficientes · 403 · 404 · 409 já existe ou trabalho arquivado.',
            body: { numberOfStudents: 2, roles: ['Líder', 'Programador'] },
            tests: [status(201), hasFields('idConfiguration', 'numberOfStudents', 'roles')],
            example: { code: 201, body: { idConfiguration: 1, numberOfStudents: 2, roles: ['Líder', 'Programador'], mode: 'ROLES' } },
        }),
        req('Criar configuração repetida', 'POST', '/api/assignments/{{assignmentId}}/group-configuration', {
            desc: 'Caso de erro: o trabalho já tem configuração. Espera-se 409.',
            body: { numberOfStudents: 2, roles: ['Líder', 'Programador'] },
            tests: [status(409), errorBody()],
        }),
        req('Obter configuração', 'GET', '/api/assignments/{{assignmentId}}/group-configuration', {
            desc: 'Devolve a configuração de grupos do trabalho.\n\n**Perfil:** ADMIN, ou TEACHER da UC.\n\n**Respostas:** 200 · 403 · 404.',
            tests: [status(200), check('Grupos de 2', 'b.numberOfStudents === 2')],
        }),
        req('Contar preferências submetidas', 'GET', '/api/assignments/{{assignmentId}}/group-configuration/preference-count', {
            desc: 'Quantos alunos já ordenaram as roles (mostrado antes de eliminar a configuração).\n\n'
                + '**Perfil:** ADMIN, ou TEACHER da UC.\n\n**Respostas:** 200 `{ "count": n }` · 404.',
            tests: [status(200), check('Ainda ninguém respondeu', 'b.count === 0')],
            example: { code: 200, body: { count: 0 } },
        }),
        req('Criar configuração cold start com roles', 'POST', '/api/assignments/{{assignmentId2}}/group-configuration', {
            desc: 'Caso de erro: no modo cold start os grupos não têm roles. Espera-se 400.',
            body: { numberOfStudents: 2, mode: 'COLD_START', roles: ['Líder', 'Programador'] },
            tests: [status(400), errorBody()],
            example: { code: 400, body: { error: 'No modo cold start os grupos não têm roles', details: ['No modo cold start os grupos não têm roles'] } },
        }),
        req('Criar configuração cold start', 'POST', '/api/assignments/{{assignmentId2}}/group-configuration', {
            desc: 'Configuração em modo cold start: só o tamanho dos grupos. Os grupos são formados a partir do quiz inicial dos alunos.',
            body: { numberOfStudents: 2, mode: 'COLD_START' },
            tests: [status(201), hasFields('idConfiguration', 'numberOfStudents')],
        }),
        req('Grupos ainda não formados', 'GET', '/api/assignments/{{assignmentId}}/groups', {
            desc: 'Devolve os grupos guardados de um trabalho, com membros e roles. Antes de os formar a lista vem vazia.\n\n'
                + '**Perfil:** ADMIN, ou TEACHER da UC.\n\n**Respostas:** 200 · 403 · 404.',
            tests: [status(200), check('Ainda sem grupos', 'b.groups.length === 0')],
        }),
    ]),

    folder('10. Área do aluno', 'Pedidos feitos com sessão de **aluno** (STUDENT): só pode aceder aos próprios dados '
        + '(o número de aluno no URL tem de ser o seu).', [
        login('Login como aluno', 'aluno', 'aluno{{suffix}}@studymatch.pt', '{{testPassword}}', 'STUDENT', 'studentSelfId',
            { tests: [check('Devolve o número de aluno', `b.studentNumber === ${v('studentNumber')}`)] }),
        forbidden('Listar UC como aluno', 'GET', '/api/units', 'a gestão de UC é só do administrador.'),
        req('As minhas notas', 'GET', '/api/students/{{studentNumber}}/grades', {
            desc: '"Minhas UCs": as UC em que o aluno está inscrito, com as notas e a média ponderada.\n\n**Respostas:** 200 · 403 outro aluno · 404.',
            tests: [status(200), hasFields('gradeAverage', 'units'), check('Média 15.5', 'b.gradeAverage === 15.5')],
            example: { code: 200, body: { gradeAverage: 15.5, units: [{ idUnit: 1, codeUnit: 'UC123456', nameUnit: 'UC de Teste Postman', ects: 7, grade: 15.5, academicYear: '2026/27' }] } },
        }),
        forbidden('Notas de outro aluno', 'GET', '/api/students/{{studentNumber2}}/grades', 'um aluno não vê os dados de outro aluno.'),
        req('Os meus trabalhos', 'GET', '/api/students/{{studentNumber}}/assignments', {
            desc: 'Os trabalhos configurados e não arquivados do ano letivo atual, nas UC do aluno. '
                + 'Com `?mode=ROLES` só os trabalhos em que se ordenam roles.\n\n**Respostas:** 200 · 403.',
            tests: [status(200), isArray(), check('Tem os 2 trabalhos', 'b.length === 2')],
            example: { code: 200, body: [assignmentExample] },
        }),
        req('Os meus trabalhos por roles', 'GET', '/api/students/{{studentNumber}}/assignments?mode=ROLES', {
            desc: 'Só os trabalhos em modo ROLES (a página de preferências).',
            tests: [status(200), check('Só o trabalho por roles', `b.length === 1 && b[0].idAssignment === Number(${v('assignmentId')})`)],
        }),
        req('Ver trabalho (aluno)', 'GET', '/api/assignments/{{assignmentId}}', {
            desc: 'O aluno inscrito na UC pode ver o trabalho.',
            tests: [status(200), hasFields('idAssignment', 'name')],
        }),
        req('Listar roles do trabalho', 'GET', '/api/assignments/{{assignmentId}}/roles', {
            desc: 'Lista as roles do trabalho.\n\n**Perfil:** ADMIN, TEACHER da UC ou STUDENT inscrito.\n\n**Respostas:** 200 · 403 · 404 sem configuração.',
            tests: [status(200), isArray()],
            example: { code: 200, body: ['Líder', 'Programador'] },
        }),
        req('Submeter preferências', 'PUT', '/api/assignments/{{assignmentId}}/role-preferences/{{studentNumber}}', {
            desc: 'Submete (201) ou atualiza (200) a ordenação das roles do aluno. Todas as roles têm de aparecer uma vez.\n\n'
                + '**Corpo:** `rankedRoles` (lista ordenada, 1.ª = preferida).\n\n'
                + '**Respostas:** 201 criada · 200 atualizada · 400 roles em falta, repetidas ou desconhecidas · '
                + '403 outro aluno ou não inscrito · 404 sem configuração · 409 grupos já formados, trabalho arquivado ou cold start.',
            body: { rankedRoles: ['Programador', 'Líder'] },
            tests: [status(201), hasFields('idPreference', 'studentNumber', 'rankedRoles')],
            example: { code: 201, body: { idPreference: 1, studentNumber: 'T123456', rankedRoles: ['Programador', 'Líder'], updatedAt: '2026-12-06T10:00:00' } },
        }),
        req('Atualizar preferências', 'PUT', '/api/assignments/{{assignmentId}}/role-preferences/{{studentNumber}}', {
            desc: 'Segunda submissão do mesmo aluno: atualiza a ordenação. Espera-se 200.',
            body: { rankedRoles: ['Líder', 'Programador'] },
            tests: [status(200), check('Nova ordem', 'b.rankedRoles[0] === "Líder"')],
        }),
        req('Submeter preferências com role repetida', 'PUT', '/api/assignments/{{assignmentId}}/role-preferences/{{studentNumber}}', {
            desc: 'Caso de erro: role repetida. Espera-se 400.',
            body: { rankedRoles: ['Líder', 'Líder'] },
            tests: [status(400), errorBody()],
        }),
        forbidden('Submeter preferências por outro aluno', 'PUT', '/api/assignments/{{assignmentId}}/role-preferences/{{studentNumber2}}',
            'um aluno só pode submeter as próprias preferências.', { rankedRoles: ['Líder', 'Programador'] }),
        req('Submeter preferências num trabalho cold start', 'PUT', '/api/assignments/{{assignmentId2}}/role-preferences/{{studentNumber}}', {
            desc: 'Caso de erro: em modo cold start não há roles para ordenar. Espera-se 409.',
            body: { rankedRoles: ['Líder'] },
            tests: [status(409), errorBody()],
        }),
        req('Obter preferências', 'GET', '/api/assignments/{{assignmentId}}/role-preferences/{{studentNumber}}', {
            desc: 'Devolve a ordenação do aluno.\n\n**Respostas:** 200 · 403 · 404 ainda não respondeu.',
            tests: [status(200), hasFields('rankedRoles')],
        }),
        req('Quiz ainda por responder', 'GET', '/api/students/{{studentNumber}}/quiz', {
            desc: 'Devolve o perfil inicial do aluno calculado pelo quiz. Antes de responder devolve 204 (sem corpo).\n\n'
                + '**Respostas:** 200 · 204 ainda não respondeu · 403 outro aluno · 404 aluno não existe.',
            tests: [status(204)],
        }),
        req('Responder ao quiz incompleto', 'PUT', '/api/students/{{studentNumber}}/quiz', {
            desc: 'Caso de erro: o quiz tem 18 perguntas e todas têm de ser respondidas. Espera-se 400.',
            body: { answers: ['LEADER', 'CREATIVE'] },
            tests: [status(400), errorBody()],
            example: { code: 400, body: { error: 'Responda às 18 perguntas do quiz' } },
        }),
        req('Responder ao quiz', 'PUT', '/api/students/{{studentNumber}}/quiz', {
            desc: 'Guarda as respostas ao quiz inicial (substituindo as anteriores) e devolve o perfil.\n\n'
                + '**Corpo:** `answers`: lista com 18 perfis, um por pergunta, pela ordem das perguntas. '
                + 'Perfis: `ANALYTICAL`, `CREATIVE`, `ORGANIZER`, `EXECUTOR`, `LEADER`.\n\n'
                + '**Respostas:** 200 · 400 respostas em falta · 403 outro aluno · 404.',
            body: { answers: QUIZ_ANSWERS },
            tests: [status(200), hasFields('numberStudent', 'scores', 'dominantRoles', 'answeredQuestions', 'completedAt'),
                check('Perfil dominante LEADER', 'b.dominantRoles.includes("LEADER")')],
            example: { code: 200, body: { numberStudent: 'T123456', scores: { ANALYTICAL: 3, CREATIVE: 3, ORGANIZER: 3, EXECUTOR: 3, LEADER: 6 },
                dominantRoles: ['LEADER'], answeredQuestions: 18, completedAt: '2026-12-06T10:00:00' } },
        }),
        req('Obter resultado do quiz', 'GET', '/api/students/{{studentNumber}}/quiz', {
            desc: 'Depois de responder, devolve o perfil (200).',
            tests: [status(200), hasFields('dominantRoles')],
        }),
        req('Notificações do aluno', 'GET', '/api/students/{{studentNumber}}/notifications', {
            desc: 'Lista as notificações do aluno, mais recentes primeiro.\n\n**Respostas:** 200 · 403.',
            tests: [status(200), isArray(), check('Tem notificações', 'b.length > 0'),
                'if (pm.response.json().length) { pm.collectionVariables.set("notificationId", pm.response.json()[0].idNotification); }'],
            example: { code: 200, body: [{ idNotification: 1, studentNumber: 'T123456', message: 'Já pode ordenar as roles do trabalho "Trabalho Prático 1"', createdAt: '2026-12-06T10:00:00', read: false }] },
        }),
        req('Marcar notificação como lida', 'PATCH', '/api/students/{{studentNumber}}/notifications/{{notificationId}}/read', {
            desc: 'Marca uma notificação do aluno como lida.\n\n**Respostas:** 200 · 403 · 404 não existe ou não é deste aluno.',
            tests: [status(200), check('Está lida', 'b.read === true')],
        }),
        req('O meu grupo antes de formado', 'GET', '/api/assignments/{{assignmentId}}/groups/students/{{studentNumber}}', {
            desc: 'Caso de erro: os grupos ainda não foram formados. Espera-se 404.',
            tests: [status(404), errorBody()],
        }),
    ]),

    folder('11. Formação dos grupos', 'O **docente** forma e guarda os grupos; o **aluno** vê o seu grupo (sem roles); '
        + 'o **administrador** vê a distribuição por roles.', [
        login('Login como docente (formar grupos)', 'docente', 'prof{{suffix}}@studymatch.pt', '{{testPassword}}', 'TEACHER', 'teacherSelfId'),
        req('Pré-visualizar grupos cold start', 'GET', '/api/assignments/{{assignmentId2}}/cold-start-distribution', {
            desc: 'Forma os grupos de um trabalho cold start com os dados atuais, a partir dos perfis do quiz, sem guardar.\n\n'
                + '**Perfil:** ADMIN, ou TEACHER da UC.\n\n'
                + '**Respostas:** 200 · 400 UC sem alunos · 403 · 404 sem trabalho ou configuração · 409 trabalho por roles.',
            tests: [status(200), hasFields('idAssignment', 'numberOfStudents', 'groupSize', 'numberOfGroups', 'studentsWithoutQuiz', 'groups'),
                check('Segundo aluno sem quiz', `b.studentsWithoutQuiz.includes(${v('studentNumber2')})`)],
            example: { code: 200, body: { idAssignment: 2, numberOfStudents: 2, groupSize: 2, numberOfGroups: 1, studentsWithoutQuiz: ['T123456B'],
                groups: [{ groupNumber: 1, gradeAverage: 15.5, members: [{ ...member, role: 'LEADER', preferenceRank: null }] }] } },
        }),
        req('Pré-visualizar cold start num trabalho por roles', 'GET', '/api/assignments/{{assignmentId}}/cold-start-distribution', {
            desc: 'Caso de erro: o trabalho forma os grupos por roles. Espera-se 409.',
            tests: [status(409), errorBody()],
        }),
        forbidden('Distribuição por roles como docente', 'GET', '/api/assignments/{{assignmentId}}/role-distribution',
            'a distribuição por roles é só do administrador.'),
        req('Formar e guardar grupos', 'POST', '/api/assignments/{{assignmentId}}/groups', {
            desc: 'Forma os grupos com os dados atuais e guarda-os. O trabalho passa a `GROUPS_FORMED` e as preferências deixam de poder mudar.\n\n'
                + '**Perfil:** TEACHER da UC.\n\n'
                + '**Respostas:** 201 · 400 UC sem alunos · 403 · 404 sem trabalho ou configuração · 409 já guardados ou trabalho arquivado.',
            tests: [status(201), hasFields('idAssignment', 'savedAt', 'groups'), check('1 grupo de 2', 'b.groups.length === 1 && b.groups[0].members.length === 2')],
            example: { code: 201, body: { idAssignment: 1, savedAt: '2026-12-06T10:00:00', groups: [{ groupNumber: 1, gradeAverage: 15.5, members: [member,
                { studentNumber: 'T123456B', nameStudent: 'Segundo Aluno', gradeAverage: null, role: 'Programador', preferenceRank: null }] }] } },
        }),
        req('Formar grupos outra vez', 'POST', '/api/assignments/{{assignmentId}}/groups', {
            desc: 'Caso de erro: os grupos já foram guardados (é preciso eliminá-los primeiro). Espera-se 409.',
            tests: [status(409), errorBody()],
        }),
        req('Formar grupos cold start', 'POST', '/api/assignments/{{assignmentId2}}/groups', {
            desc: 'Forma e guarda os grupos do trabalho cold start.',
            tests: [status(201), check('1 grupo', 'b.groups.length === 1')],
        }),
        req('Obter grupos guardados', 'GET', '/api/assignments/{{assignmentId}}/groups', {
            desc: 'Os grupos guardados, com membros, roles e média de cada grupo.',
            tests: [status(200), check('1 grupo', 'b.groups.length === 1')],
        }),
        req('Arquivar trabalho', 'PATCH', '/api/assignments/{{assignmentId2}}', {
            desc: 'Arquiva o trabalho cold start: fica só de leitura e não pode voltar a ser aberto.',
            body: { status: 'ARCHIVED' },
            tests: [status(200), check('Arquivado', 'b.status === "ARCHIVED"')],
        }),
        req('Alterar trabalho arquivado', 'PATCH', '/api/assignments/{{assignmentId2}}', {
            desc: 'Caso de erro: um trabalho arquivado não pode ser alterado. Espera-se 409.',
            body: { name: 'Novo nome' },
            tests: [status(409), errorBody()],
        }),
        req('Eliminar grupos de trabalho arquivado', 'DELETE', '/api/assignments/{{assignmentId2}}/groups', {
            desc: 'Caso de erro: o trabalho está arquivado. Espera-se 409.',
            tests: [status(409), errorBody()],
        }),
        login('Login como aluno (ver grupo)', 'aluno', 'aluno{{suffix}}@studymatch.pt', '{{testPassword}}', 'STUDENT', 'studentSelfId'),
        req('O meu grupo', 'GET', '/api/assignments/{{assignmentId}}/groups/students/{{studentNumber}}', {
            desc: 'O grupo do aluno e os colegas, **sem roles nem médias**.\n\n'
                + '**Perfil:** STUDENT (o próprio).\n\n**Respostas:** 200 · 403 não está na UC · 404 grupos não formados ou sem grupo.',
            tests: [status(200), hasFields('idAssignment', 'groupNumber', 'members'),
                check('Sem roles nem médias', 'b.members.every(m => !("role" in m) && !("gradeAverage" in m))')],
            example: { code: 200, body: { idAssignment: 1, groupNumber: 1, members: [{ studentNumber: 'T123456', nameStudent: 'Aluno Postman' },
                { studentNumber: 'T123456B', nameStudent: 'Segundo Aluno' }] } },
        }),
        req('Alterar preferências depois dos grupos', 'PUT', '/api/assignments/{{assignmentId}}/role-preferences/{{studentNumber}}', {
            desc: 'Caso de erro: os grupos já foram formados. Espera-se 409.',
            body: { rankedRoles: ['Programador', 'Líder'] },
            tests: [status(409), errorBody()],
        }),
        login('Login como administrador (consultar)', 'administrador', '{{adminEmail}}', '{{adminPassword}}', 'ADMIN', 'adminSelfId'),
        req('Distribuição por roles', 'GET', '/api/assignments/{{assignmentId}}/role-distribution', {
            desc: 'Calcula a distribuição dos alunos por grupos e roles com os dados atuais. Nada é guardado.\n\n'
                + '**Perfil:** ADMIN.\n\n**Respostas:** 200 · 400 UC sem alunos · 404 trabalho ou configuração não existe.',
            tests: [status(200), hasFields('idAssignment', 'numberOfStudents', 'groupSize', 'numberOfGroups', 'studentsWithoutPreferences', 'roles', 'groups')],
            example: { code: 200, body: { idAssignment: 1, numberOfStudents: 2, groupSize: 2, numberOfGroups: 1, studentsWithoutPreferences: ['T123456B'],
                roles: [{ role: 'Líder', capacity: 1, students: [member] }], groups: [{ groupNumber: 1, gradeAverage: 15.5, members: [member] }] } },
        }),
        req('Listar trabalhos incluindo arquivados', 'GET', '/api/units/{{unitId2}}/assignments?includeArchived=true', {
            desc: 'Com `includeArchived=true` a lista inclui os trabalhos arquivados.',
            tests: [status(200), check('Inclui o arquivado', `b.some(a => a.idAssignment === Number(${v('assignmentId2')}) && a.status === "ARCHIVED")`)],
        }),
    ]),

    folder('12. Limpeza', 'Remove parte dos dados criados pelos testes (endpoints DELETE) e termina a sessão. **Perfil:** ADMIN.', [
        req('Eliminar grupos', 'DELETE', '/api/assignments/{{assignmentId}}/groups', {
            desc: 'Elimina os grupos guardados e notifica os alunos. A configuração e as preferências mantêm-se, para os formar de novo.\n\n'
                + '**Perfil:** ADMIN, ou TEACHER da UC.\n\n**Respostas:** 204 · 403 · 404 não há grupos · 409 trabalho arquivado.',
            tests: [status(204)],
            example: { code: 204 },
        }),
        req('Eliminar grupos inexistentes', 'DELETE', '/api/assignments/{{assignmentId}}/groups', {
            desc: 'Caso de erro: já não há grupos. Espera-se 404.',
            tests: [status(404), errorBody()],
        }),
        req('Eliminar configuração de grupos', 'DELETE', '/api/assignments/{{assignmentId}}/group-configuration', {
            desc: 'Elimina a configuração, as respostas dos alunos e os grupos guardados, para se criar outra. Notifica os alunos.\n\n'
                + '**Perfil:** ADMIN, ou TEACHER da UC.\n\n**Respostas:** 204 · 403 · 404 · 409 trabalho arquivado.',
            tests: [status(204)],
            example: { code: 204 },
        }),
        req('Eliminar configuração inexistente', 'DELETE', '/api/assignments/{{assignmentId}}/group-configuration', {
            desc: 'Caso de erro: já não há configuração. Espera-se 404.',
            tests: [status(404), errorBody()],
        }),
        req('Remover aluno da UC (limpeza)', 'DELETE', '/api/units/{{unitId}}/students/{{studentNumber}}', {
            desc: 'Retira o aluno da UC.',
            tests: [status(204)],
        }),
        req('Remover aluno que já não está na UC', 'DELETE', '/api/units/{{unitId}}/students/{{studentNumber}}', {
            desc: 'Caso de erro: o aluno já foi removido. Espera-se 404.',
            tests: [status(404), errorBody()],
        }),
        req('Anular inscrição', 'DELETE', '/api/enrollments/{{enrollmentId}}', {
            desc: 'Remove uma inscrição (e a nota).\n\n**Respostas:** 204 · 404.',
            tests: [status(204)],
            example: { code: 204 },
        }),
        req('Anular inscrição inexistente', 'DELETE', '/api/enrollments/{{enrollmentId}}', {
            desc: 'Caso de erro: a inscrição já foi removida. Espera-se 404.',
            tests: [status(404), errorBody()],
        }),
        req('Terminar sessão', 'POST', '/api/auth/logout', {
            desc: 'Termina a sessão: o cookie deixa de ser válido.\n\n**Respostas:** 204.',
            tests: [status(204)],
            example: { code: 204 },
        }),
        req('Pedido depois do logout', 'GET', '/api/admin', {
            desc: 'Controlo de acesso: depois do logout a sessão já não é aceite. Espera-se 401.',
            tests: [status(401), errorBody()],
        }),
    ]),
];

// ---------- coleção ----------

// Valores iniciais das variáveis: servem de exemplo na documentação. Ao correr a coleção são substituídos pelos
// ids e números reais criados nessa execução.
const VARIABLES = {
    suffix: '123456', testPassword: 'Pm123456!teste',
    adminSelfId: '1', adminId: '2', teacherSelfId: '1',
    unitId: '1', unitId2: '2', courseId: '1', teacherId: '1', teacherId2: '2',
    studentId: '1', studentId2: '2', studentId3: '3', studentSelfId: '1', studentNumber: 'T123456', studentNumber2: 'T123456B',
    enrollmentId: '1', assignmentId: '1', assignmentId2: '2', notificationId: '1',
};

const collection = {
    info: {
        name: 'StudyMatch API',
        description: [
            '# StudyMatch API',
            '',
            'API REST do StudyMatch (Spring Boot): gestão de cursos, unidades curriculares, docentes, alunos e notas, '
                + 'e formação de grupos de trabalho por roles ou em modo cold start (a partir de um quiz).',
            '',
            '## Como usar',
            '1. Arranque o backend (por omissão em `http://localhost:8080`).',
            '2. Importe esta coleção e o ambiente `StudyMatch-local.postman_environment.json` e selecione o ambiente.',
            '3. Corra a coleção inteira no **Collection Runner**, pela ordem: cada pasta cria os dados de que as seguintes '
                + 'precisam (os ids ficam guardados em variáveis da coleção) e a pasta **Limpeza** apaga parte deles.',
            '',
            '## Autenticação e perfis',
            'O login (`POST /api/auth/login`) cria uma sessão guardada num cookie `JSESSIONID`, que o Postman envia '
                + 'automaticamente nos pedidos seguintes. Há três perfis: **ADMIN**, **TEACHER** e **STUDENT**. '
                + 'Cada pedido indica na descrição que perfil pode usá-lo. A coleção inicia sessão com cada perfil antes '
                + 'das pastas desse perfil, e as contas de docente e de aluno são criadas pela própria coleção.',
            '',
            '## Formato dos erros',
            'Os erros devolvem JSON `{ "error": "mensagem" }` com o código HTTP adequado: '
                + '400 dados inválidos · 401 sem sessão ou credenciais erradas · 403 sem permissão · 404 não existe · '
                + '409 conflito · 422 dados inconsistentes.',
        ].join('\n'),
        schema: 'https://schema.getpostman.com/json/collection/v2.1.0/collection.json',
    },
    item: FOLDERS,
    variable: Object.entries(VARIABLES).map(([key, value]) => ({ key, value })),
};

fs.writeFileSync(OUTPUT, JSON.stringify(collection, null, '\t') + '\n');
const count = FOLDERS.reduce((n, f) => n + f.item.length, 0);
console.log(`Coleção gerada: ${OUTPUT} (${FOLDERS.length} pastas, ${count} pedidos)`);
