import React, { useState } from "react";
import { NavLink, Outlet, useNavigate } from "react-router-dom";
import {
  Bot,
  LayoutDashboard,
  UserCircle,
  Briefcase,
  FileText,
  ScanSearch,
  Send,
  ClipboardList,
  ShieldCheck,
  LogOut,
  Menu,
  X,
  Sun,
  Moon,
  Wand2,
} from "lucide-react";
import { useAuth } from "../context/AuthContext";
import { useTheme } from "../context/ThemeContext";
import { StatusBadge } from "./StatusBadge";
import { NotificationBell } from "./NotificationBell";

export const Layout: React.FC = () => {
  const { user, logout } = useAuth();
  const { theme, toggleTheme } = useTheme();
  const navigate = useNavigate();
  const [mobileOpen, setMobileOpen] = useState(false);

  const navItems = [
    { to: "/", label: "Dashboard", icon: LayoutDashboard, end: true },
    { to: "/profile-data", label: "Personal & Career", icon: UserCircle },
    { to: "/profiles", label: "Role Profiles", icon: Briefcase },
    { to: "/resume-builder", label: "Resume Builder", icon: Wand2 },
    { to: "/documents", label: "Document Vault", icon: FileText },
    { to: "/jobs", label: "Job Intake & AI", icon: ScanSearch },
    { to: "/apply", label: "Apply Studio", icon: Send },
    { to: "/applications", label: "Applications", icon: ClipboardList },
  ];

  if (user?.role === "OWNER") {
    navItems.push({ to: "/admin", label: "Owner Governance", icon: ShieldCheck });
  }

  const handleLogout = async () => {
    await logout();
    navigate("/auth");
  };

  return (
    <div className="min-h-screen bg-slate-950 text-slate-100 flex flex-col lg:flex-row">
      {/* Mobile Header */}
      <header className="lg:hidden flex items-center justify-between px-4 py-3 bg-slate-900 border-b border-slate-800 sticky top-0 z-30">
        <div className="flex items-center gap-2.5">
          <div className="w-8 h-8 rounded-lg bg-gradient-to-br from-cyan-500 to-blue-600 flex items-center justify-center shadow-lg shadow-cyan-500/20">
            <Bot className="w-5 h-5 text-white" />
          </div>
          <div>
            <span className="font-bold tracking-tight text-white">Jarvis</span>
            <span className="text-xs text-slate-400 block -mt-1">AI Job Apply Agent</span>
          </div>
        </div>
        <div className="flex items-center gap-1.5">
          <NotificationBell variant="compact" />
          <button
            onClick={toggleTheme}
            className="p-2 rounded-lg text-slate-300 hover:bg-slate-800"
            aria-label="Toggle Bright/Dark Mode"
            title={theme === "light" ? "Switch to Dark Mode" : "Switch to Bright Mode"}
          >
            {theme === "light" ? <Moon className="w-4 h-4" /> : <Sun className="w-4 h-4 text-amber-400" />}
          </button>
          <button
            onClick={() => setMobileOpen(!mobileOpen)}
            className="p-2 rounded-lg text-slate-300 hover:bg-slate-800"
            aria-label="Toggle navigation"
          >
            {mobileOpen ? <X className="w-5 h-5" /> : <Menu className="w-5 h-5" />}
          </button>
        </div>
      </header>

      {/* Sidebar */}
      <aside
        className={`${
          mobileOpen ? "fixed inset-0 z-40 flex" : "hidden"
        } lg:flex lg:static lg:w-64 flex-col bg-slate-900/95 border-r border-slate-800 shrink-0`}
      >
        <div className="p-5 border-b border-slate-800 flex items-center justify-between">
          <div className="flex items-center gap-3">
            <div className="w-10 h-10 rounded-xl bg-gradient-to-br from-cyan-400 to-blue-600 flex items-center justify-center shadow-lg shadow-cyan-500/20">
              <Bot className="w-6 h-6 text-white" />
            </div>
            <div>
              <h1 className="text-lg font-bold tracking-tight text-white">Jarvis</h1>
              <p className="text-[11px] text-cyan-400 font-medium">AI Job Apply Agent</p>
            </div>
          </div>
          <button
            onClick={() => setMobileOpen(false)}
            className="lg:hidden p-1.5 rounded-lg hover:bg-slate-800"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        <nav className="flex-1 p-3 space-y-1 overflow-y-auto">
          {navItems.map((item) => {
            const Icon = item.icon;
            return (
              <NavLink
                key={item.to}
                to={item.to}
                end={item.end}
                onClick={() => setMobileOpen(false)}
                className={({ isActive }) =>
                  `flex items-center gap-3 px-3.5 py-2.5 rounded-xl text-sm font-medium transition ${
                    isActive
                      ? "bg-cyan-500/15 text-cyan-300 border border-cyan-500/30"
                      : "text-slate-300 hover:bg-slate-800/80 hover:text-white border border-transparent"
                  }`
                }
              >
                <Icon className="w-4 h-4 shrink-0" />
                {item.label}
              </NavLink>
            );
          })}
        </nav>

        <div className="p-4 border-t border-slate-800 space-y-2.5">
          <NotificationBell variant="sidebar" />
          <button
            onClick={toggleTheme}
            className="w-full flex items-center justify-between px-3.5 py-2 rounded-xl text-xs font-semibold text-slate-300 bg-slate-950/70 hover:bg-slate-800 border border-slate-800 transition"
          >
            <span className="inline-flex items-center gap-2">
              {theme === "light" ? (
                <>
                  <Sun className="w-4 h-4 text-amber-400" /> Bright Mode
                </>
              ) : (
                <>
                  <Moon className="w-4 h-4 text-cyan-400" /> Dark Mode
                </>
              )}
            </span>
            <span className="text-[11px] text-slate-400">
              {theme === "light" ? "Switch Dark" : "Switch Bright"}
            </span>
          </button>
          <div className="px-3 py-2.5 rounded-xl bg-slate-950/70 border border-slate-800">
            <div className="flex items-center justify-between gap-2">
              <p className="text-sm font-semibold text-white truncate">{user?.fullName}</p>
              {user && <StatusBadge value={user.role} />}
            </div>
            <p className="text-xs text-slate-400 truncate mt-0.5">{user?.email}</p>
          </div>
          <button
            onClick={handleLogout}
            className="w-full flex items-center justify-center gap-2 px-3 py-2 rounded-xl text-sm font-medium text-slate-300 hover:text-rose-300 hover:bg-rose-950/40 border border-slate-800 transition"
          >
            <LogOut className="w-4 h-4" />
            Sign Out
          </button>
        </div>
      </aside>

      {/* Main Content */}
      <main className="flex-1 min-w-0 p-4 sm:p-6 lg:p-8 max-w-7xl w-full mx-auto">
        <Outlet />
      </main>
    </div>
  );
};
