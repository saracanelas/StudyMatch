// Questions of the cold-start quiz. Each option points to one of the five profiles;
// the keys of QUIZ_ROLES are the values of the QuizRole enum in the backend.
// The backend expects exactly QUIZ_QUESTIONS.length answers (QuizService.QUESTION_COUNT).

/** The five profiles, with the name and description shown in the result. */
export const QUIZ_ROLES = {
    ANALYTICAL: { label: "Analítico", description: "Estudas o problema e os dados antes de agir." },
    CREATIVE: { label: "Criativo", description: "Trazes ideias novas e soluções originais." },
    ORGANIZER: { label: "Organizador", description: "Planeias, defines prazos e manténs tudo em ordem." },
    EXECUTOR: { label: "Executor", description: "Pões as mãos na massa e fazes as coisas acontecer." },
    LEADER: { label: "Líder", description: "Juntas as pessoas, decides e conduzes o grupo." },
};

const A = "ANALYTICAL";
const C = "CREATIVE";
const O = "ORGANIZER";
const E = "EXECUTOR";
const L = "LEADER";

/** Question text and its options; `role` is the profile the option counts for. */
export const QUIZ_QUESTIONS = [
    {
        text: "És presidente da câmara e tens 1 milhão de euros para investir na cidade. Onde aplicas?",
        options: [
            { text: "Num estudo sobre os problemas mais urgentes, antes de gastar", role: A },
            { text: "Num festival de arte urbana que ponha a cidade no mapa", role: C },
            { text: "Num plano de transportes com rotas e horários bem coordenados", role: O },
            { text: "Em obras que se vejam já, como arranjar estradas e passeios", role: E },
            { text: "Reúno os representantes dos bairros e defino com eles as prioridades", role: L },
        ],
    },
    {
        text: "Ficas numa ilha deserta com mais 4 pessoas. Qual é o teu primeiro papel?",
        options: [
            { text: "Construir o abrigo", role: E },
            { text: "Distribuir funções e manter o grupo unido", role: L },
            { text: "Racionar a comida e a água e organizar turnos", role: O },
            { text: "Explorar a ilha: onde há água, que perigos existem, por onde passam barcos", role: A },
            { text: "Inventar um sinal de socorro com o que houver", role: C },
        ],
    },
    {
        text: "Abres um restaurante. Onde passas a maior parte do tempo?",
        options: [
            { text: "Na cozinha, a preparar os pratos", role: E },
            { text: "A criar pratos que mais ninguém tem", role: C },
            { text: "A gerir a equipa e a garantir que todos dão o melhor", role: L },
            { text: "A tratar do stock, dos turnos e das encomendas", role: O },
            { text: "A analisar os números: o que vende e o que dá lucro", role: A },
        ],
    },
    {
        text: "Vais numa missão a Marte com uma tripulação de 5. Que posto escolhes?",
        options: [
            { text: "Comandante", role: L },
            { text: "Cientista que analisa as amostras e os dados", role: A },
            { text: "Engenheiro que opera e repara os sistemas", role: E },
            { text: "Responsável pelos recursos e pela logística", role: O },
            { text: "Quem inventa soluções quando acontece algo inesperado", role: C },
        ],
    },
    {
        text: "Estás numa escape room com amigos e estão presos há 10 minutos.",
        options: [
            { text: "Examino as pistas uma a uma à procura de um padrão", role: A },
            { text: "Vou experimentando combinações sem medo de errar", role: E },
            { text: "Tento uma abordagem completamente diferente", role: C },
            { text: "Faço o ponto da situação: o que já se viu e o que falta testar", role: O },
            { text: "Acalmo o grupo e decido quem trata de cada parte da sala", role: L },
        ],
    },
    {
        text: "Vais fazer uma viagem de duas semanas com amigos. Tu és quem…",
        options: [
            { text: "Decide o destino quando ninguém se decide", role: L },
            { text: "Faz o roteiro, com horários e reservas", role: O },
            { text: "Compara preços e avaliações antes de escolher", role: A },
            { text: "Descobre sítios fora dos roteiros turísticos", role: C },
            { text: "Trata do carro, das malas e conduz", role: E },
        ],
    },
    {
        text: "Herdas uma quinta abandonada.",
        options: [
            { text: "Transformo-a em algo inesperado, como um espaço de arte ou turismo", role: C },
            { text: "Arregaço as mangas e começo a limpar e a reparar", role: E },
            { text: "Estudo o solo e o mercado para ver o que dá rendimento", role: A },
            { text: "Faço um plano por fases, com orçamento", role: O },
            { text: "Junto família e sócios e lidero o projeto", role: L },
        ],
    },
    {
        text: "Tens de conseguir material para um evento com metade do orçamento.",
        options: [
            { text: "Encontro alternativas originais ao material previsto", role: C },
            { text: "Comparo preços de vários fornecedores", role: A },
            { text: "Vou eu buscar e montar o material, para poupar", role: E },
            { text: "Negoceio com os fornecedores e convenço-os a fazer desconto", role: L },
            { text: "Corto no plano o que não é essencial", role: O },
        ],
    },
    {
        text: "Falta uma semana para a entrega e o trabalho está atrasado.",
        options: [
            { text: "Refaço o plano e redistribuo as tarefas", role: O },
            { text: "Fico até tarde a fazer o que falta", role: E },
            { text: "Reúno o grupo e motivo toda a gente", role: L },
            { text: "Identifico o que é essencial e o que pode ficar de fora", role: A },
            { text: "Procuro um atalho ou uma forma diferente de fazer", role: C },
        ],
    },
    {
        text: "Vais trabalhar num filme. Que função preferias?",
        options: [
            { text: "Realizador", role: L },
            { text: "Argumentista", role: C },
            { text: "Produtor, a gerir o orçamento e as filmagens", role: O },
            { text: "Operador de câmara ou montador", role: E },
            { text: "Consultor que verifica se a história é coerente e não tem falhas", role: A },
        ],
    },
    {
        text: "Tens verba para reduzir o tempo de espera nas urgências de um hospital.",
        options: [
            { text: "Analiso onde se perde mais tempo", role: A },
            { text: "Contrato mais pessoas e ponho-as a atender já", role: E },
            { text: "Reorganizo as marcações e os turnos", role: O },
            { text: "Crio uma solução nova, como triagem por videochamada", role: C },
            { text: "Reúno os responsáveis e assumo a condução do plano", role: L },
        ],
    },
    {
        text: "Estás num barco apanhado por uma tempestade e a tripulação entra em pânico.",
        options: [
            { text: "Seguro o leme e faço o que tem de ser feito", role: E },
            { text: "Falo com calma a toda a gente e digo a cada um o que fazer", role: L },
            { text: "Avalio os riscos e a rota mais segura", role: A },
            { text: "Distribuo turnos e confirmo o material de segurança", role: O },
            { text: "Improviso uma solução com o que há a bordo", role: C },
        ],
    },
    {
        text: "Um clube desportivo da tua zona está a perder sócios.",
        options: [
            { text: "Estudo porque é que os sócios estão a sair", role: A },
            { text: "Crio atividades novas que atraiam pessoas diferentes", role: C },
            { text: "Vou falar com os antigos sócios e convenço-os a voltar", role: L },
            { text: "Reorganizo os horários e os serviços do clube", role: O },
            { text: "Pego no que está estragado no clube e arranjo-o", role: E },
        ],
    },
    {
        text: "Vais fazer parte de um podcast.",
        options: [
            { text: "Faço a pesquisa e confirmo os factos", role: A },
            { text: "Invento os temas e o formato dos episódios", role: C },
            { text: "Sou o apresentador e conduzo as entrevistas", role: L },
            { text: "Trato da gravação e da edição", role: E },
            { text: "Faço o calendário de episódios e convidados", role: O },
        ],
    },
    {
        text: "Dois amigos zangaram-se uma semana antes de uma viagem de grupo.",
        options: [
            { text: "Penso numa forma original de os voltar a juntar", role: C },
            { text: "Reorganizo os quartos e as atividades para não ficarem juntos", role: O },
            { text: "Tento perceber quem tem razão e porquê", role: A },
            { text: "Falo com os dois, ponho-os a conversar e ajudo-os a fazer as pazes", role: L },
            { text: "Continuo a tratar da viagem, eles que se entendam", role: E },
        ],
    },
    {
        text: "Um museu tem cada vez menos visitantes.",
        options: [
            { text: "Reorganizo os horários e os percursos de visita", role: O },
            { text: "Estudo quem visita, quando e porquê", role: A },
            { text: "Faço visitas guiadas e falo com escolas e empresas para trazer grupos", role: L },
            { text: "Crio uma experiência nova, como visitas noturnas ou realidade aumentada", role: C },
            { text: "Renovo eu próprio as salas que precisam de obras", role: E },
        ],
    },
    {
        text: "Estás num concurso de culinária em equipa e têm 60 minutos.",
        options: [
            { text: "Faço a divisão do tempo: entradas até aos 20 minutos, prato principal até aos 45", role: O },
            { text: "Invento o prato que vai surpreender o júri", role: C },
            { text: "Fico no fogão a cozinhar", role: E },
            { text: "Coordeno a equipa durante a prova e apresento o prato ao júri", role: L },
            { text: "Provo e ajusto os sabores até ficarem certos", role: A },
        ],
    },
    {
        text: "Uma escavação arqueológica encontra algo inesperado.",
        options: [
            { text: "Continuo a escavar com cuidado", role: E },
            { text: "Analiso o achado e comparo com outros conhecidos", role: A },
            { text: "Registo tudo e reorganizo os trabalhos à volta do achado", role: O },
            { text: "Comunico a descoberta à comunidade científica e aos jornalistas", role: L },
            { text: "Imagino que história pode estar por trás do achado", role: C },
        ],
    },
];
