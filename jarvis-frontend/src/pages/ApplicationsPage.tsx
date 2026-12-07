import React, { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { Filter, ExternalLink, Search, RefreshCw, MailCheck } from "lucide-react";
import { apiRequest } from "../api/client";
import { ApplicationRecord, ProfessionalProfile } from "../types";
import { StatusBadge } from "../components/StatusBadge";
import { JsonInputPanel } from "../components/JsonInputPanel";

export const ApplicationsPage: React.FC = () => {
  const PAGE_SIZE = 5;
  const [apps, setApps] = useState<ApplicationRecord[]>([]);
  const [visibleCount, setVisibleCount] = useState(PAGE_SIZE);
  const [profiles, setProfiles] = useState<ProfessionalProfile[]>([]);
  const [syncing, setSyncing] = useState(false);
  const [syncBanner, setSyncBanner] = useState<string | null>(null);
  const [syncError, setSyncError] = useState<string | null>(null);
  const [filters, setFilters] = useState({
    company: "",
    jobTitle: "",
    profileId: "",
    method: "",
    status: "",
    fromDate: "",
    toDate: "",
  });

  const load = async (f = filters) => {
    const qs = new URLSearchParams();
    Object.entries(f).forEach(([k, v]) => {
      if (v) qs.set(k, v);
    });
    const list = await apiRequest<ApplicationRecord[]>(`/api/applications?${qs.toString()}`);
    setApps(list);
  };

  useEffect(() => {
    apiRequest<ProfessionalProfile[]>("/api/profiles").then(setProfiles).catch(() => {});
    load();
  }, []);

  const handleFilterSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    setVisibleCount(PAGE_SIZE);
    load(filters);
  };

  const handleSyncReplies = async () => {
    setSyncing(true);
    setSyncBanner(null);
    setSyncError(null);
    try {
      const res = await apiRequest<{
        checkedAccounts: number;
        newRepliesCount: number;
        externalAlertsCount?: number;
        accounts: any[];
      }>(
        "/api/notifications/sync-replies",
        { method: "POST" }
      );
      const firstErr = res.accounts?.find((a) => a.status === "ERROR")?.error;
      const extCount = res.externalAlertsCount || 0;
      if (firstErr) {
        setSyncError(firstErr);
      } else if (res.checkedAccounts === 0) {
        setSyncBanner("No SMTP email accounts with Reply Watch enabled. Connect an account in Apply Studio or Role Profiles.");
      } else if (res.newRepliesCount > 0 || extCount > 0) {
        setSyncBanner(
          `Detected ${res.newRepliesCount} tracked application reply(ies) & ${extCount} external company email alert(s)! Check Inbox & Alerts in the sidebar.`
        );
      } else {
        setSyncBanner(`Checked ${res.checkedAccounts} connected inbox(es) — no new employer replies or external company mails yet.`);
      }
      await load();
    } catch (err: any) {
      setSyncError(err.message);
    } finally {
      setSyncing(false);
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
        <div>
          <h2 className="text-2xl font-bold text-white">Application History &amp; Tracker</h2>
          <p className="text-sm text-slate-400">
            Track every application and automatically detect employer email replies (interviews, HR questions, offers, rejections).
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={handleSyncReplies}
            disabled={syncing}
            className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-emerald-600 hover:bg-emerald-500 text-white text-xs font-semibold disabled:opacity-50"
          >
            <RefreshCw className={`w-3.5 h-3.5 ${syncing ? "animate-spin" : ""}`} />
            {syncing ? "Checking Replies..." : "Check Email Replies"}
          </button>
          <JsonInputPanel
            title="Log Application(s) via JSON"
            buttonLabel="Application JSON Input"
            applyLabel="Save Application(s)"
            sampleJson={{
              profileId: profiles[0]?.id || "PROFILE_ID",
              resumeDocumentId: profiles[0]?.documentIds?.[0] || "RESUME_DOC_ID",
              companyName: "Acme Corp",
              jobTitle: "Java Developer",
              method: "OTHER",
              status: "APPLIED",
              hrEmail: "hr@acme.example",
              careerUrl: "https://acme.example/careers",
              notes: "Applied directly on company portal.",
            }}
            onApply={async (parsed) => {
              const items = Array.isArray(parsed) ? parsed : [parsed];
              for (const item of items) {
                await apiRequest("/api/applications", { method: "POST", body: JSON.stringify(item) });
              }
              await load();
            }}
          />
        </div>
      </div>

      {syncBanner && (
        <div className="p-3.5 rounded-xl bg-emerald-950/60 border border-emerald-700/60 text-emerald-200 text-sm flex items-center gap-2">
          <MailCheck className="w-4 h-4 shrink-0" />
          <span>{syncBanner}</span>
        </div>
      )}
      {syncError && (
        <div className="p-3.5 rounded-xl bg-rose-950/60 border border-rose-700/60 text-rose-200 text-sm">
          {syncError}
        </div>
      )}

      {/* Filters (FR-077) */}
      <form onSubmit={handleFilterSubmit} className="p-4 rounded-2xl bg-slate-900 border border-slate-800 grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3 text-xs">
        <div className="relative">
          <Search className="w-3.5 h-3.5 text-slate-400 absolute left-3 top-2.5" />
          <input placeholder="Filter by company" value={filters.company} onChange={(e) => setFilters({ ...filters, company: e.target.value })} className="w-full pl-8 pr-3 py-2 rounded-xl bg-slate-950 border border-slate-700" />
        </div>
        <input placeholder="Filter by job title" value={filters.jobTitle} onChange={(e) => setFilters({ ...filters, jobTitle: e.target.value })} className="px-3 py-2 rounded-xl bg-slate-950 border border-slate-700" />
        <select value={filters.profileId} onChange={(e) => setFilters({ ...filters, profileId: e.target.value })} className="px-3 py-2 rounded-xl bg-slate-950 border border-slate-700">
          <option value="">All Profiles</option>
          {profiles.map((p) => (
            <option key={p.id} value={p.id}>{p.profileName}</option>
          ))}
        </select>
        <select value={filters.method} onChange={(e) => setFilters({ ...filters, method: e.target.value })} className="px-3 py-2 rounded-xl bg-slate-950 border border-slate-700">
          <option value="">All Methods</option>
          <option value="EMAIL">EMAIL</option>
          <option value="WHATSAPP">WHATSAPP</option>
          <option value="CAREER_WEBSITE">CAREER WEBSITE</option>
          <option value="GOOGLE_FORM">GOOGLE FORM</option>
          <option value="OTHER">OTHER</option>
        </select>
        <select value={filters.status} onChange={(e) => setFilters({ ...filters, status: e.target.value })} className="px-3 py-2 rounded-xl bg-slate-950 border border-slate-700">
          <option value="">All Statuses</option>
          {["DRAFT", "READY_FOR_REVIEW", "SUBMITTED", "APPLIED", "FAILED", "INTERVIEW", "REJECTED", "WITHDRAWN"].map((s) => (
            <option key={s} value={s}>{s}</option>
          ))}
        </select>
        <input type="date" value={filters.fromDate} onChange={(e) => setFilters({ ...filters, fromDate: e.target.value })} className="px-3 py-2 rounded-xl bg-slate-950 border border-slate-700" />
        <input type="date" value={filters.toDate} onChange={(e) => setFilters({ ...filters, toDate: e.target.value })} className="px-3 py-2 rounded-xl bg-slate-950 border border-slate-700" />
        <button type="submit" className="inline-flex items-center justify-center gap-1.5 px-4 py-2 rounded-xl bg-cyan-600 hover:bg-cyan-500 text-white font-semibold">
          <Filter className="w-3.5 h-3.5" /> Apply Filters
        </button>
      </form>

      {/* Table */}
      <div className="rounded-2xl bg-slate-900 border border-slate-800 overflow-x-auto">
        <table className="w-full text-left text-xs">
          <thead className="bg-slate-950/70 text-slate-400 border-b border-slate-800">
            <tr>
              <th className="py-3 px-4">Company &amp; Role</th>
              <th className="py-3 px-4">Method</th>
              <th className="py-3 px-4">Profile &amp; Submitted File</th>
              <th className="py-3 px-4">HR Contact / URL</th>
              <th className="py-3 px-4">Status &amp; Replies</th>
              <th className="py-3 px-4">Applied / Updated</th>
              <th className="py-3 px-4 text-right">Details</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-800">
            {apps.length === 0 ? (
              <tr>
                <td colSpan={7} className="py-10 text-center text-slate-400">
                  No matching application records found.
                </td>
              </tr>
            ) : (
              apps.slice(0, visibleCount).map((a) => (
                <tr
                  key={a.id}
                  className={`transition ${
                    a.hasUnreadReply ? "bg-cyan-950/30 hover:bg-cyan-950/40" : "hover:bg-slate-800/30"
                  }`}
                >
                  <td className="py-3.5 px-4">
                    <div className="flex flex-wrap items-center gap-1.5">
                      <p className="font-semibold text-white">{a.jobTitle}</p>
                      {a.hasUnreadReply && <StatusBadge value="NEW_REPLY" />}
                    </div>
                    <p className="text-slate-400">{a.companyName}</p>
                    {a.latestReplySummary && (
                      <p className="text-[11px] text-cyan-300 mt-1 line-clamp-2 max-w-xs">
                        {a.latestReplySummary}
                      </p>
                    )}
                  </td>
                  <td className="py-3.5 px-4 font-medium text-cyan-300">{a.applicationMethod}</td>
                  <td className="py-3.5 px-4">
                    <p className="text-slate-200">{a.profileNameSnapshot || "—"}</p>
                    <p className="text-slate-400">{a.submittedFilename || "—"}</p>
                  </td>
                  <td className="py-3.5 px-4 text-slate-300">
                    {a.hrEmail && <div>{a.hrEmail}</div>}
                    {a.hrMobile && <div>{a.hrMobile}</div>}
                    {a.careerUrl && (
                      <a href={a.careerUrl} target="_blank" rel="noreferrer" className="text-cyan-400 inline-flex items-center gap-1 hover:underline">
                        Portal <ExternalLink className="w-3 h-3" />
                      </a>
                    )}
                  </td>
                  <td className="py-3.5 px-4 space-y-1">
                    <div><StatusBadge value={a.status} /></div>
                    <div><StatusBadge value={a.channelState} /></div>
                    {a.status === "APPLIED" && a.channelState === "USER_CLICKED_SEND" && (
                      <p className="text-[10px] text-sky-300">Sending in background…</p>
                    )}
                    {a.status === "FAILED" && a.notes && (
                      <p className="text-[10px] text-rose-300 max-w-[200px] line-clamp-2" title={a.notes}>
                        {a.notes}
                      </p>
                    )}
                  </td>
                  <td className="py-3.5 px-4 text-slate-400">
                    <div>{a.appliedAt ? new Date(a.appliedAt).toLocaleString() : new Date(a.createdAt).toLocaleDateString()}</div>
                    {a.lastReplyAt && (
                      <div className="text-[11px] text-emerald-400 mt-0.5">
                        Reply: {new Date(a.lastReplyAt).toLocaleDateString()}
                      </div>
                    )}
                  </td>
                  <td className="py-3.5 px-4 text-right">
                    <Link to={`/applications/${a.id}`} className="px-3 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-cyan-300 font-semibold">
                      Inspect
                    </Link>
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
        {apps.length > PAGE_SIZE && (
          <div className="px-5 py-3.5 border-t border-slate-800 flex flex-wrap items-center justify-between gap-2 text-xs">
            <span className="text-slate-400">
              Showing {Math.min(visibleCount, apps.length)} of {apps.length} applications
            </span>
            <div className="flex items-center gap-2">
              {visibleCount > PAGE_SIZE && (
                <button
                  type="button"
                  onClick={() => setVisibleCount(PAGE_SIZE)}
                  className="px-3 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-slate-300 font-semibold"
                >
                  Show Less
                </button>
              )}
              {visibleCount < apps.length && (
                <button
                  type="button"
                  onClick={() => setVisibleCount((c) => c + PAGE_SIZE)}
                  className="px-4 py-1.5 rounded-lg bg-cyan-600 hover:bg-cyan-500 text-white font-semibold"
                >
                  Load More ({apps.length - visibleCount} remaining)
                </button>
              )}
            </div>
          </div>
        )}
      </div>
    </div>
  );
};
