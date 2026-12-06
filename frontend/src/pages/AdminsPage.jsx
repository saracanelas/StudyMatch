import { Button, CountPill, ErrorBanner } from "../components/ui";
import { initials } from "../components/format";
import { InfoIcon, PlusIcon } from "../components/Icons";

/**
 * "Administradores" page: the list of administrators (name and e-mail) and the button to create a new one.
 * There are usually only a few, so the list has no search nor pages. Editing and deleting come in another issue.
 */
export default function AdminsPage({ admins, currentEmail, isLoading, loadError, onNewAdmin }) {
    const sortedAdmins = [...admins].sort((a, b) => a.name.localeCompare(b.name, "pt"));
    const ownEmail = currentEmail?.trim().toLowerCase();

    return (
        <div className="mx-auto max-w-[1180px]">
            <div className="flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between">
                <div>
                    <h1 className="text-[28px] font-bold tracking-tight">Administradores</h1>
                    <p className="mt-1 text-sm text-muted">Consulte quem administra a plataforma e crie novos administradores.</p>
                </div>
                <Button variant="primary" onClick={onNewAdmin}>
                    <PlusIcon size={16} /> Novo administrador
                </Button>
            </div>

            <div className="mt-6">
                <ErrorBanner message={loadError} />
            </div>

            {isLoading ? (
                <p className="py-16 text-center text-sm text-muted">A carregar administradores…</p>
            ) : (
                <section className="mt-2 overflow-hidden rounded-xl border border-line bg-surface">
                    <div className="p-4">
                        <h2 className="flex items-center gap-2.5 text-base font-semibold">
                            Administradores <CountPill tone="sky">{admins.length}</CountPill>
                        </h2>
                    </div>
                    <div className="overflow-x-auto">
                        <table className="w-full min-w-[480px] text-left">
                            <thead>
                                <tr className="border-y border-line text-[10px] font-medium tracking-wide text-muted uppercase">
                                    <th className="py-3 pl-4 font-medium">Administrador</th>
                                    <th className="w-[45%] pr-4 font-medium">Email</th>
                                </tr>
                            </thead>
                            <tbody>
                                {sortedAdmins.map((admin) => (
                                    <tr key={admin.id} className="border-b border-line text-[13px] last:border-b-0">
                                        <td className="py-3.5 pl-4">
                                            <div className="flex items-center gap-3">
                                                <span className="grid size-8 shrink-0 place-items-center rounded-full bg-rose text-[11px] font-semibold text-rose-ink">
                                                    {initials(admin.name)}
                                                </span>
                                                <p className="min-w-0 truncate font-semibold">
                                                    {admin.name}
                                                    {admin.email.toLowerCase() === ownEmail && (
                                                        <span className="ml-2 text-xs font-normal text-brand">(você)</span>
                                                    )}
                                                </p>
                                            </div>
                                        </td>
                                        <td className="pr-4 text-xs text-muted">{admin.email}</td>
                                    </tr>
                                ))}
                            </tbody>
                        </table>
                    </div>
                </section>
            )}

            <p className="mt-5 flex items-center gap-2 text-xs text-muted">
                <InfoIcon size={14} />
                Um novo administrador entra com o email e a palavra-passe que definir e tem acesso a todo o painel.
            </p>
        </div>
    );
}
