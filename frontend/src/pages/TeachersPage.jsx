import { useMemo, useState } from "react";
import { Button, CountPill, ErrorBanner, SearchInput } from "../components/ui";
import { initials, matchesQuery } from "../components/format";
import { EditPill, Pagination } from "../components/widgets";
import { InfoIcon, PlusIcon } from "../components/Icons";

const PAGE_SIZE = 7;

const formatTime = (date) => date?.toLocaleTimeString("pt-PT", { hour: "2-digit", minute: "2-digit" });

/** Pill with the state of a teacher: "Ativo" (green) or "Inativo" (grey). */
function StatusPill({ active }) {
    return active ? (
        <span className="rounded-md bg-mint px-2 py-0.5 text-[11px] font-medium text-mint-ink">Ativo</span>
    ) : (
        <span className="rounded-md bg-page px-2 py-0.5 text-[11px] font-medium text-muted">Inativo</span>
    );
}

/**
 * "Docentes" page: searchable, paginated list of teachers, the UCs they teach and whether they are active, with
 * buttons to create, edit, deactivate and activate them (the confirmations are asked by AdminMenu).
 */
export default function TeachersPage({
    teachers,
    units,
    isLoading,
    loadError,
    lastUpdated,
    onNewTeacher,
    onEditTeacher,
    onDeactivateTeacher,
    onActivateTeacher,
}) {
    const [query, setQuery] = useState("");
    const [page, setPage] = useState(1);

    const unitsById = useMemo(() => new Map(units.map((unit) => [unit.id, unit])), [units]);
    /** The units taught by a teacher, as { id, name, code } objects. */
    const unitsOf = (teacher) => teacher.unitIds.map((id) => unitsById.get(id)).filter(Boolean);

    const activeCount = teachers.filter((teacher) => teacher.active).length;
    const visibleTeachers = teachers
        .filter((teacher) =>
            matchesQuery(query, teacher.name, teacher.email, teacher.active ? "ativo" : "inativo", ...unitsOf(teacher).map((unit) => unit.code))
        )
        .sort((a, b) => a.name.localeCompare(b.name, "pt"));
    const pageCount = Math.max(1, Math.ceil(visibleTeachers.length / PAGE_SIZE));
    const currentPage = Math.min(page, pageCount);
    const pageTeachers = visibleTeachers.slice((currentPage - 1) * PAGE_SIZE, currentPage * PAGE_SIZE);
    const firstShown = visibleTeachers.length === 0 ? 0 : (currentPage - 1) * PAGE_SIZE + 1;
    const lastShown = (currentPage - 1) * PAGE_SIZE + pageTeachers.length;

    return (
        <div className="mx-auto max-w-[1180px]">
            <div className="flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between">
                <div>
                    <h1 className="text-[28px] font-bold tracking-tight">Docentes</h1>
                    <p className="mt-1 text-sm text-muted">Registe, edite, ative e desative os docentes da plataforma.</p>
                </div>
                <Button variant="primary" onClick={onNewTeacher}>
                    <PlusIcon size={16} /> Novo docente
                </Button>
            </div>

            <div className="mt-6">
                <ErrorBanner message={loadError} />
            </div>

            {isLoading ? (
                <p className="py-16 text-center text-sm text-muted">A carregar docentes…</p>
            ) : (
                <section className="mt-2 flex flex-col overflow-hidden rounded-xl border border-line bg-surface">
                    <div className="p-4">
                        <h2 className="flex items-center gap-2.5 text-base font-semibold">
                            Docentes <CountPill tone="sky">{teachers.length}</CountPill>
                            {activeCount < teachers.length && (
                                <span className="text-xs font-normal text-muted">
                                    {activeCount} ativos · {teachers.length - activeCount} inativos
                                </span>
                            )}
                        </h2>
                        <SearchInput
                            className="mt-4"
                            placeholder="Pesquisar por nome, email, UC ou estado..."
                            aria-label="Pesquisar por nome, email, UC ou estado"
                            value={query}
                            onChange={(event) => {
                                setQuery(event.target.value);
                                setPage(1);
                            }}
                        />
                    </div>

                    <div className="overflow-x-auto">
                        <table className="w-full min-w-[640px] text-left">
                            <thead>
                                <tr className="border-y border-line text-[10px] font-medium tracking-wide text-muted uppercase">
                                    <th className="py-3 pl-4 font-medium">Docente</th>
                                    <th className="w-[26%] font-medium">Email</th>
                                    <th className="w-[18%] font-medium">UCs</th>
                                    <th className="w-[10%] font-medium">Estado</th>
                                    <th className="w-[18%] pr-4 font-medium">Ações</th>
                                </tr>
                            </thead>
                            <tbody>
                                {pageTeachers.map((teacher) => (
                                    <tr
                                        key={teacher.id}
                                        className={`border-b border-line text-[13px] transition-colors last:border-b-0 hover:bg-page/60 ${teacher.active ? "" : "text-muted"}`}
                                    >
                                        <td className="py-3.5 pl-4">
                                            <div className="flex items-center gap-3">
                                                <span className="grid size-8 shrink-0 place-items-center rounded-full bg-rose text-[11px] font-semibold text-rose-ink">
                                                    {initials(teacher.name)}
                                                </span>
                                                <p className="min-w-0 truncate font-semibold">{teacher.name}</p>
                                            </div>
                                        </td>
                                        <td className="text-xs text-muted">{teacher.email}</td>
                                        <td className="max-w-0 pr-3 text-xs text-muted" title={unitsOf(teacher).map((unit) => unit.name).join(", ") || undefined}>
                                            <p className="truncate">{unitsOf(teacher).map((unit) => unit.code).join(", ") || "—"}</p>
                                        </td>
                                        <td>
                                            <StatusPill active={teacher.active} />
                                        </td>
                                        <td className="pr-4">
                                            <div className="flex items-center gap-1.5">
                                                {/* An inactive teacher cannot be edited: only "Ativar" is shown */}
                                                {teacher.active ? (
                                                    <>
                                                        <EditPill onClick={() => onEditTeacher(teacher.id)} />
                                                        <button
                                                            type="button"
                                                            onClick={() => onDeactivateTeacher(teacher)}
                                                            className="rounded-md bg-red-50 px-2 py-1 text-xs font-medium text-red-600 hover:brightness-95"
                                                        >
                                                            Desativar
                                                        </button>
                                                    </>
                                                ) : (
                                                    <button
                                                        type="button"
                                                        onClick={() => onActivateTeacher(teacher)}
                                                        className="rounded-md bg-sky px-2 py-1 text-xs font-medium text-sky-ink hover:brightness-95"
                                                    >
                                                        Ativar
                                                    </button>
                                                )}
                                            </div>
                                        </td>
                                    </tr>
                                ))}
                            </tbody>
                        </table>
                        {pageTeachers.length === 0 && (
                            <p className="px-4 py-10 text-center text-sm text-muted">
                                {query ? "Nenhum resultado para a pesquisa." : "Ainda não há docentes. Crie o primeiro com “Novo docente”."}
                            </p>
                        )}
                    </div>

                    <div className="mt-auto flex items-center justify-between border-t border-line px-4 py-3.5 text-xs text-muted">
                        <span>
                            A mostrar {firstShown}–{lastShown} de {visibleTeachers.length} docentes
                        </span>
                        <Pagination page={currentPage} pageCount={pageCount} onChange={setPage} />
                    </div>
                </section>
            )}

            <div className="mt-5 flex flex-col gap-2 text-xs text-muted sm:flex-row sm:items-center sm:justify-between">
                <p className="flex items-center gap-2">
                    <InfoIcon size={14} />
                    Use “Editar” para alterar os dados de um docente e as UCs que leciona. Um docente inativo não consegue aceder ao sistema, fica sem UCs e só pode ser editado depois de ativado.
                </p>
                {lastUpdated && <p className="text-subtle">Atualizado hoje, às {formatTime(lastUpdated)}</p>}
            </div>
        </div>
    );
}