import { useMemo, useState } from "react";
import { Button, CountPill, ErrorBanner, SearchInput } from "../components/ui";
import { initials, matchesQuery } from "../components/format";
import { EditPill, Pagination } from "../components/widgets";
import { InfoIcon, PlusIcon } from "../components/Icons";

const PAGE_SIZE = 7;

const formatTime = (date) => date?.toLocaleTimeString("pt-PT", { hour: "2-digit", minute: "2-digit" });

/** "Docentes" page: searchable, paginated list of teachers and the UCs they teach, with buttons to create and edit them. */
export default function TeachersPage({ teachers, units, isLoading, loadError, lastUpdated, onNewTeacher, onEditTeacher }) {
    const [query, setQuery] = useState("");
    const [page, setPage] = useState(1);

    const unitsById = useMemo(() => new Map(units.map((unit) => [unit.id, unit])), [units]);
    /** The units taught by a teacher, as { id, name, code } objects. */
    const unitsOf = (teacher) => teacher.unitIds.map((id) => unitsById.get(id)).filter(Boolean);

    const visibleTeachers = teachers
        .filter((teacher) => matchesQuery(query, teacher.name, teacher.email, ...unitsOf(teacher).map((unit) => unit.code)))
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
                    <p className="mt-1 text-sm text-muted">Registe e edite os docentes da plataforma.</p>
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
                        </h2>
                        <SearchInput
                            className="mt-4"
                            placeholder="Pesquisar por nome, email ou UC..."
                            aria-label="Pesquisar por nome, email ou UC"
                            value={query}
                            onChange={(event) => {
                                setQuery(event.target.value);
                                setPage(1);
                            }}
                        />
                    </div>

                    <div className="overflow-x-auto">
                        <table className="w-full min-w-[520px] text-left">
                            <thead>
                                <tr className="border-y border-line text-[10px] font-medium tracking-wide text-muted uppercase">
                                    <th className="py-3 pl-4 font-medium">Docente</th>
                                    <th className="w-[28%] font-medium">Email</th>
                                    <th className="w-[22%] font-medium">UCs</th>
                                    <th className="w-[12%] pr-4 font-medium">Ações</th>
                                </tr>
                            </thead>
                            <tbody>
                                {pageTeachers.map((teacher) => (
                                    <tr key={teacher.id} className="border-b border-line text-[13px] transition-colors last:border-b-0 hover:bg-page/60">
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
                                        <td className="pr-4">
                                            <EditPill onClick={() => onEditTeacher(teacher.id)} />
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
                    Use “Editar” para alterar os dados de um docente e as UCs que leciona.
                </p>
                {lastUpdated && <p className="text-subtle">Atualizado hoje, às {formatTime(lastUpdated)}</p>}
            </div>
        </div>
    );
}