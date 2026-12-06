import { Brand, CountPill } from "./ui";
import { cx } from "./cx";
import { initials } from "./format";
import { ArrowRightIcon, LogoutIcon } from "./Icons";

function NavButton({ item, active, onClick }) {
    const ItemIcon = item.icon;
    return (
        <button
            type="button"
            onClick={onClick}
            aria-current={active ? "page" : undefined}
            className={cx(
                "flex h-10 shrink-0 items-center gap-2 rounded-lg px-3 text-sm transition-colors",
                active ? "bg-rose font-medium text-ink" : "text-muted hover:bg-page hover:text-ink"
            )}
        >
            <ItemIcon size={17} className={active ? "text-brand" : "text-muted"} />
            {item.label}
        </button>
    );
}

export default function UserLayout({ areaLabel, roleLabel, user, items, section, onNavigate, onLogout, children }) {
    return (
        <div className="min-h-screen bg-page">
            <header className="border-b border-line bg-surface">
                <div className="mx-auto flex h-16 max-w-[1240px] items-center justify-between gap-4 px-6 lg:px-8">
                    <div className="flex items-center gap-8">
                        <Brand />
                        <nav aria-label={areaLabel} className="hidden items-center gap-1 md:flex">
                            {items.map((item) => (
                                <NavButton key={item.section} item={item} active={item.section === section} onClick={() => onNavigate(item.section)} />
                            ))}
                        </nav>
                    </div>

                    <div className="flex items-center gap-3">
                        <span className="grid size-8 shrink-0 place-items-center rounded-full bg-rose text-[11px] font-semibold text-rose-ink">
                            {initials(user.name || user.email)}
                        </span>
                        <span className="hidden min-w-0 sm:block">
                            <span className="block max-w-[200px] truncate text-[13px] leading-tight font-semibold">{user.name || user.email}</span>
                            <span className="block text-[11px] text-muted">{roleLabel}</span>
                        </span>
                        <button
                            type="button"
                            onClick={onLogout}
                            aria-label="Terminar sessão"
                            title="Terminar sessão"
                            className="grid size-9 place-items-center rounded-md text-muted hover:bg-page hover:text-ink"
                        >
                            <LogoutIcon size={18} />
                        </button>
                    </div>
                </div>

                <nav aria-label={areaLabel} className="flex gap-1 overflow-x-auto border-t border-line px-4 py-2 md:hidden">
                    {items.map((item) => (
                        <NavButton key={item.section} item={item} active={item.section === section} onClick={() => onNavigate(item.section)} />
                    ))}
                </nav>
            </header>

            <main className="px-6 py-7 lg:px-8">{children}</main>
        </div>
    );
}

/**
 * Card of a "Início" / "Visão geral" page that opens one section. `stat` is optional: a short number shown
 * at the top right, e.g. "12 estudantes".
 */
export function ShortcutCard({ icon: CardIcon, title, description, stat, onClick }) {
    return (
        <button
            type="button"
            onClick={onClick}
            className="group flex flex-col items-start gap-3 rounded-xl border border-line bg-surface p-5 text-left transition-colors hover:border-brand/50"
        >
            <span className="flex w-full items-start justify-between gap-3">
                <span className="grid size-10 place-items-center rounded-lg bg-brand-soft text-brand">
                    <CardIcon size={20} />
                </span>
                {stat && <CountPill tone="brand">{stat}</CountPill>}
            </span>
            <span>
                <span className="block text-base font-semibold">{title}</span>
                <span className="mt-1 block text-sm leading-relaxed text-muted">{description}</span>
            </span>
            <span className="mt-auto flex items-center gap-1.5 text-sm font-medium text-brand">
                Abrir <ArrowRightIcon size={15} className="transition-transform group-hover:translate-x-0.5" />
            </span>
        </button>
    );
}