
import { useEffect, useState } from "react";
import { getQuizResult, submitQuiz } from "../api";
import { QUIZ_QUESTIONS, QUIZ_ROLES } from "../data/quizQuestions";
import { Button, Card, ErrorBanner, Notice, PageHeader } from "../components/ui";
import { cx } from "../components/cx";
import { ArrowRightIcon, CheckIcon, ChevronLeftIcon } from "../components/Icons";

const STUDENT_NUMBER_PATTERN = /^[A-Za-z0-9]{1,20}$/;
const QUESTION_COUNT = QUIZ_QUESTIONS.length;

/** A new, empty set of answers: one entry per question, null until an option is chosen. */
const emptyAnswers = () => Array(QUESTION_COUNT).fill(null);

/**
 * Cold-start quiz (onboarding) for students without academic history:
 * introduction -> one screen per question -> result with the initial profile.
 */
export default function QuizPage({ studentNumber: loggedInNumber, onNotify }) {
    const [studentNumber, setStudentNumber] = useState("");
    const [activeStudent, setActiveStudent] = useState(null);
    const [step, setStep] = useState("intro");
    const [questionIndex, setQuestionIndex] = useState(0);
    const [answers, setAnswers] = useState(emptyAnswers);
    const [result, setResult] = useState(null);
    const [isSubmitting, setIsSubmitting] = useState(false);
    const [error, setError] = useState("");
    const [isLoadingResult, setIsLoadingResult] = useState(Boolean(loggedInNumber));

    // O estudante da página: o que fez login, ou o que foi escrito (página de teste do admin).
    const currentStudent = loggedInNumber ?? activeStudent;

    // Com login, carrega o resultado guardado ao abrir a página.
    useEffect(() => {
        if (!loggedInNumber) return undefined;

        let cancelled = false;

        getQuizResult(loggedInNumber)
            .then((savedResult) => {
                if (cancelled) return;
                setResult(savedResult);
                setStep(savedResult ? "result" : "intro");
            })
            .catch((err) => {
                if (!cancelled) setError(err.message);
            })
            .finally(() => {
                if (!cancelled) setIsLoadingResult(false);
            });

        return () => {
            cancelled = true;
        };
    }, [loggedInNumber]);

    /** Loads the saved result of the typed student: shows it if there is one, otherwise opens the introduction. */
    async function handleEnter(event) {
        event.preventDefault();
        setError("");
        const number = studentNumber.trim();

        if (!STUDENT_NUMBER_PATTERN.test(number)) {
            setError("O número de aluno só pode ter letras e números (máximo 20)");
            return;
        }

        try {
            const savedResult = await getQuizResult(number);
            setActiveStudent(number);
            setResult(savedResult);
            setAnswers(emptyAnswers());
            setQuestionIndex(0);
            setStep(savedResult ? "result" : "intro");
        } catch (err) {
            setActiveStudent(null);
            setError(err.message);
        }
    }

    function handleStart() {
        setAnswers(emptyAnswers());
        setQuestionIndex(0);
        setError("");
        setStep("question");
    }

    function handleSelect(optionIndex) {
        setAnswers((current) =>
            current.map((answer, index) =>
                index === questionIndex ? optionIndex : answer
            )
        );
    }

    /** Goes to the previous question, or back to the introduction from the first one. */
    function handleBack() {
        setError("");

        if (questionIndex === 0) {
            setStep("intro");
        } else {
            setQuestionIndex(questionIndex - 1);
        }
    }

    /** Goes to the next question, or sends the answers after the last one. */
    async function handleNext() {
        if (answers[questionIndex] === null) return;

        if (questionIndex < QUESTION_COUNT - 1) {
            setQuestionIndex(questionIndex + 1);
            return;
        }

        setIsSubmitting(true);
        setError("");

        try {
            const roles = answers.map(
                (optionIndex, index) => QUIZ_QUESTIONS[index].options[optionIndex].role
            );

            const saved = await submitQuiz(currentStudent, roles);
            setResult(saved);
            setStep("result");
            onNotify("success", "Quiz submetido. O teu perfil inicial foi guardado.");
        } catch (err) {
            setError(err.message);
        } finally {
            setIsSubmitting(false);
        }
    }

    return (
        <div className="mx-auto max-w-[860px]">
            <PageHeader
                title="Quiz inicial"
                description={
                    loggedInNumber
                        ? "Descubra o seu perfil de trabalho em grupo."
                        : "Página de teste do administrador: simula o onboarding de um aluno, identificado pelo número."
                }
            />

            {!loggedInNumber && (
                <Card className="mt-6">
                    <form onSubmit={handleEnter} className="flex flex-col gap-3 sm:flex-row sm:items-end">
                        <label className="block flex-1">
                            <span className="mb-2 block text-sm font-medium">Número de aluno</span>
                            <input
                                value={studentNumber}
                                maxLength={20}
                                placeholder="Ex.: 2024001"
                                onChange={(event) => {
                                    setStudentNumber(event.target.value);
                                    setActiveStudent(null);
                                }}
                                className="h-12 w-full rounded-lg border border-line bg-field px-3.5 text-[15px] outline-none transition focus:border-brand focus:ring-3 focus:ring-brand/15"
                            />
                        </label>
                        <Button type="submit" variant="primary" size="lg">
                            Entrar
                        </Button>
                    </form>
                </Card>
            )}

            <div className="mt-4">
                <ErrorBanner message={error} />
            </div>

            {isLoadingResult && (
                <p className="py-12 text-center text-sm text-muted">
                    A carregar o seu perfil…
                </p>
            )}

            {currentStudent && !isLoadingResult && (
                <div className="mt-2">
                    {step === "intro" && (
                        <QuizIntro
                            hasResult={Boolean(result)}
                            onStart={handleStart}
                            onShowResult={() => setStep("result")}
                        />
                    )}

                    {step === "question" && (
                        <QuizQuestion
                            index={questionIndex}
                            question={QUIZ_QUESTIONS[questionIndex]}
                            selected={answers[questionIndex]}
                            onSelect={handleSelect}
                            onBack={handleBack}
                            onNext={handleNext}
                            isSubmitting={isSubmitting}
                        />
                    )}

                    {step === "result" && result && (
                        <QuizResult
                            result={result}
                            onRetake={() => setStep("intro")}
                        />
                    )}
                </div>
            )}
        </div>
    );
}

/** Introduction screen: what the quiz is for and how it works. */
function QuizIntro({ hasResult, onStart, onShowResult }) {
    return (
        <Card className="space-y-5 p-7">
            <div>
                <p className="text-[13px] font-medium text-brand">Antes de começar</p>
                <h2 className="mt-1 text-2xl font-bold tracking-tight">
                    Descobre o teu perfil de trabalho em grupo
                </h2>
            </div>

            <p className="text-[15px] leading-relaxed text-muted">
                Vamos conhecer a tua forma de trabalhar em grupo com {QUESTION_COUNT} perguntas com cenários do dia a dia.
            </p>

            <ul className="grid gap-2 text-sm sm:grid-cols-3">
                <li className="rounded-lg bg-page px-4 py-3">
                    <span className="font-semibold">{QUESTION_COUNT}</span> perguntas
                </li>
                <li className="rounded-lg bg-page px-4 py-3">
                    Cerca de <span className="font-semibold">5 minutos</span>
                </li>
                <li className="rounded-lg bg-page px-4 py-3">Podes voltar atrás</li>
            </ul>

            <Notice>
                O resultado é o teu <strong>perfil inicial</strong>: ajuda a formar grupos equilibrados enquanto não houver notas.
                Quando tiveres notas, o perfil passa a ter em conta o teu desempenho.
            </Notice>

            <div className="flex flex-wrap gap-2.5">
                <Button variant="primary" size="lg" onClick={onStart}>
                    {hasResult ? "Refazer o quiz" : "Começar o quiz"} <ArrowRightIcon size={18} />
                </Button>

                {hasResult && (
                    <Button size="lg" onClick={onShowResult}>
                        Ver o perfil atual
                    </Button>
                )}
            </div>
        </Card>
    );
}

/** One question with its options, the progress and the buttons to move between questions. */
function QuizQuestion({ index, question, selected, onSelect, onBack, onNext, isSubmitting }) {
    const isLast = index === QUESTION_COUNT - 1;
    const progress = Math.round(((index + 1) / QUESTION_COUNT) * 100);

    return (
        <Card className="space-y-6 p-7">
            <div>
                <div className="flex items-center justify-between text-[13px] text-muted">
                    <span>
                        Pergunta <span className="font-semibold text-ink">{index + 1}</span> de {QUESTION_COUNT}
                    </span>
                    <span>{progress}%</span>
                </div>

                <div
                    className="mt-2 h-2 overflow-hidden rounded-full bg-page"
                    role="progressbar"
                    aria-valuemin={1}
                    aria-valuemax={QUESTION_COUNT}
                    aria-valuenow={index + 1}
                >
                    <div className="h-full rounded-full bg-brand transition-all" style={{ width: `${progress}%` }} />
                </div>
            </div>

            <fieldset>
                <legend className="text-xl leading-snug font-semibold">{question.text}</legend>

                <div className="mt-5 space-y-2.5">
                    {question.options.map((option, optionIndex) => {
                        const isSelected = selected === optionIndex;

                        return (
                            <label
                                key={option.text}
                                className={cx(
                                    "flex cursor-pointer items-center gap-3 rounded-lg border px-4 py-3.5 text-[15px] transition-colors",
                                    isSelected ? "border-brand bg-brand-soft" : "border-line bg-field hover:border-brand/50"
                                )}
                            >
                                <input
                                    type="radio"
                                    name={`question-${index}`}
                                    checked={isSelected}
                                    onChange={() => onSelect(optionIndex)}
                                    className="sr-only"
                                />

                                <span
                                    className={cx(
                                        "grid size-7 shrink-0 place-items-center rounded-md text-xs font-semibold",
                                        isSelected ? "bg-brand text-white" : "bg-page text-muted"
                                    )}
                                    aria-hidden="true"
                                >
                                    {String.fromCharCode(97 + optionIndex)}
                                </span>

                                <span className="flex-1">{option.text}</span>
                            </label>
                        );
                    })}
                </div>
            </fieldset>

            <div className="flex items-center justify-between gap-3">
                <Button size="lg" onClick={onBack} disabled={isSubmitting}>
                    <ChevronLeftIcon size={18} /> {index === 0 ? "Introdução" : "Anterior"}
                </Button>

                <Button
                    variant="primary"
                    size="lg"
                    onClick={onNext}
                    disabled={selected === null || isSubmitting}
                >
                    {isLast ? (isSubmitting ? "A enviar…" : "Ver resultado") : "Seguinte"}
                    {isLast ? <CheckIcon size={18} /> : <ArrowRightIcon size={18} />}
                </Button>
            </div>
        </Card>
    );
}

/** Result screen: the dominant profile(s) and how many answers went to each profile. */
function QuizResult({ result, onRetake }) {
    const total = result.answeredQuestions || 1;
    const ranked = Object.entries(result.scores).sort(([, a], [, b]) => b - a);
    const dominant = result.dominantRoles.map((role) => QUIZ_ROLES[role]?.label ?? role);

    return (
        <Card className="space-y-6 p-7">
            <div>
                <p className="text-[13px] font-medium text-brand">O teu perfil inicial</p>
                <h2 className="mt-1 text-2xl font-bold tracking-tight">{dominant.join(" / ")}</h2>

                <div className="mt-2 space-y-1">
                    {result.dominantRoles.map((role) => (
                        <p key={role} className="text-[15px] text-muted">
                            {dominant.length > 1 && (
                                <span className="font-medium text-ink">
                                    {QUIZ_ROLES[role]?.label}:{" "}
                                </span>
                            )}
                            {QUIZ_ROLES[role]?.description}
                        </p>
                    ))}
                </div>
            </div>

            <ul className="space-y-3">
                {ranked.map(([role, score]) => {
                    const percent = Math.round((score / total) * 100);
                    const isDominant = result.dominantRoles.includes(role);

                    return (
                        <li key={role}>
                            <div className="flex items-baseline justify-between text-sm">
                                <span className={cx(isDominant && "font-semibold")}>
                                    {QUIZ_ROLES[role]?.label ?? role}
                                </span>
                                <span className="text-muted">
                                    {score} de {result.answeredQuestions} · {percent}%
                                </span>
                            </div>

                            <div className="mt-1.5 h-2.5 overflow-hidden rounded-full bg-page">
                                <div
                                    className={cx("h-full rounded-full", isDominant ? "bg-brand" : "bg-brand/40")}
                                    style={{ width: `${percent}%` }}
                                />
                            </div>
                        </li>
                    );
                })}
            </ul>

            <Notice>
                Este perfil é usado na formação de grupos enquanto não tiveres notas.
                {result.completedAt && ` Respondido a ${new Date(result.completedAt).toLocaleDateString("pt-PT")}.`}
            </Notice>

            <Button size="lg" onClick={onRetake}>
                Refazer o quiz
            </Button>
        </Card>
    );
}
