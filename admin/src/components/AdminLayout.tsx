import { NavLink, Outlet, useNavigate } from "react-router-dom";
import { authStore } from "../auth/authStore";
import { logout } from "../api/http";
import ApiErrorDialog from "./ApiErrorDialog";

const items = [
  { to: "/", label: "Dashboard" },
  { to: "/content", label: "Content Library", perm: "CONTENT_READ" },
  { to: "/catalog-management", label: "Catalog Management", perm: "CONTENT_EDIT" },
  { to: "/questions/new", label: "Question Editor", perm: "CONTENT_CREATE" },
  { to: "/media", label: "Media Library", perm: "MEDIA_MANAGE" },
  { to: "/review", label: "Review Queue", perm: "CONTENT_REVIEW" },
  { to: "/imports", label: "Imports", perm: "CONTENT_CREATE" },
  { to: "/data-transfer", label: "JSON Backup & Restore", perm: "CONTENT_READ" },
  { to: "/users", label: "Users & Devices", perm: "DEVICE_RESET" },
  { to: "/users/device-policy", label: "Device Policy", perm: "DEVICE_RESET" },
  { to: "/payments", label: "Plans & Payments", perm: "ENTITLEMENT_ADJUST" },
  { to: "/payments/manual", label: "Manual Payment Queue", perm: "ENTITLEMENT_ADJUST" },
  { to: "/payments/manual-settings", label: "MFS Payment Settings", perm: "ENTITLEMENT_ADJUST" },
  { to: "/analytics", label: "Analytics", perm: "ANALYTICS_READ" },
  { to: "/settings", label: "System Control", perm: "ROLE_MANAGE" },
  { to: "/staff", label: "Staff & Roles", perm: "ROLE_MANAGE" },
  { to: "/audit", label: "Audit Log", perm: "AUDIT_READ" },
];
export default function AdminLayout() {
  const u = authStore.getUser();
  const nav = useNavigate();
  return (
    <div className="admin-shell">
      <ApiErrorDialog />
      <aside className="sidebar">
        <div className="brand">
          <img className="brand-mark-image" src="/brand/hsc-academic-logo.svg" alt="HSC Academic logo" />
          <div>
            <strong>HSC Academic</strong>
            <small>Editorial Workspace</small>
          </div>
        </div>
        <nav>
          {items
            .filter((x) => (!x.perm || authStore.has(x.perm)) && (x.to !== "/staff" || u?.roles.includes("SUPER_ADMIN")))
            .map((x) => (
              <NavLink key={x.to} to={x.to} end={x.to === "/"}>
                {x.label}
              </NavLink>
            ))}
        </nav>
        <div className="sidebar-bottom">
          <span>{u?.roles.join(", ")}</span>
          <button
            onClick={async () => {
              await logout();
              nav("/login");
            }}
          >
            Sign out
          </button>
        </div>
      </aside>
      <section className="workspace">
        <header className="topbar">
          <div>
            <span className="eyebrow">ADMIN</span>
            <strong>{u?.displayName ?? u?.email}</strong>
          </div>
          <div className="status-dot">● Online</div>
        </header>
        <main className="content">
          <Outlet />
        </main>
      </section>
    </div>
  );
}
