import React, { useEffect, useState } from "react";
import { ShieldCheck, Users, Cpu, DollarSign, PauseCircle, PlayCircle, UserPlus, Trash2, Check } from "lucide-react";
import { apiRequest } from "../api/client";
import { StatusBadge } from "../components/StatusBadge";
import { JsonInputPanel } from "../components/JsonInputPanel";

export const OwnerAdminPage: React.FC = () => {
  const [overview, setOverview] = useState<any>(null);
  const [members, setMembers] = useState<any[]>([]);
  const [invitations, setInvitations] = useState<any[]>([]);
  const [auditLogs, setAuditLogs] = useState<any[]>([]);
  const [cfg, setCfg] = useState<any>(null);
  const [inviteEmail, setInviteEmail] = useState("");
  const [message, setMessage] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const load = async () => {
    const [ov, mem, inv, aud] = await Promise.all([
      apiRequest<any>("/api/admin/overview"),
      apiRequest<any[]>("/api/admin/members"),
      apiRequest<any[]>("/api/admin/invitations"),
      apiRequest<any[]>("/api/admin/audit-logs"),
    ]);
    setOverview(ov);
    setCfg(ov.config);
    setMembers(mem);
    setInvitations(inv);
    setAuditLogs(aud);
  };

  useEffect(() => {
    load().catch((e) => setError(e.message));
  }, []);

  const saveGovernance = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setMessage(null);
    try {
      await apiRequest("/api/admin/governance", { method: "PUT", body: JSON.stringify(cfg) });
      setMessage("Owner governance, budget, and scheduling rules updated.");
      await load();
    } catch (err: any) {
      setError(err.message);
    }
  };

  const handleInvite = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    try {
      const inv = await apiRequest<any>("/api/admin/invitations", {
        method: "POST",
        body: JSON.stringify({ email: inviteEmail }),
      });
      setInviteEmail("");
      setMessage(`Invitation created for ${inv.email} — Invite Code: ${inv.inviteCode}`);
      await load();
    } catch (err: any) {
      setError(err.message);
    }
  };

  const toggleMemberAiPause = async (member: any) => {
    await apiRequest(`/api/admin/members/${member.id}/quota`, {
      method: "PUT",
      body: JSON.stringify({ aiAccessPaused: !member.quota.aiAccessPaused }),
    });
    await load();
  };

  const updateMemberDailyLimit = async (member: any, dailyRequestLimit: number) => {
    await apiRequest(`/api/admin/members/${member.id}/quota`, {
      method: "PUT",
      body: JSON.stringify({ dailyRequestLimit }),
    });
    setMessage(`Updated daily request quota for ${member.email} to ${dailyRequestLimit}.`);
    await load();
  };

  if (!overview || !cfg) return <div className="p-8 text-slate-400">Loading Owner Governance Dashboard...</div>;

  return (
    <div className="space-y-6">
      <div>
        <h2 className="text-2xl font-bold text-white flex items-center gap-2">
          <ShieldCheck className="w-6 h-6 text-cyan-400" /> Owner Governance &amp; AI Cost Control
        </h2>
        <p className="text-xs text-slate-400 mt-1">{overview.privacyGuarantee}</p>
      </div>

      {message && <div className="p-3 rounded-xl bg-emerald-950/60 border border-emerald-700/60 text-emerald-200 text-sm">{message}</div>}
      {error && <div className="p-3 rounded-xl bg-rose-950/60 border border-rose-700/60 text-rose-200 text-sm">{error}</div>}

      {/* Health & Live Metrics */}
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
        <div className="p-4 rounded-2xl bg-slate-900 border border-slate-800">
          <div className="flex items-center justify-between text-xs text-slate-400">
            <span>Owner Priority State</span>
            <Cpu className="w-4 h-4 text-cyan-400" />
          </div>
          <p className="text-xl font-bold text-cyan-300 mt-2">{overview.ownerActive ? "OWNER ACTIVE (Priority 100)" : "OWNER INACTIVE"}</p>
          <p className="text-xs text-slate-400 mt-1">Live Queue: {overview.liveQueueDepth} · Workers: {overview.activeAiWorkers}</p>
        </div>
        <div className="p-4 rounded-2xl bg-slate-900 border border-slate-800">
          <div className="flex items-center justify-between text-xs text-slate-400">
            <span>Shared Daily Spend</span>
            <DollarSign className="w-4 h-4 text-emerald-400" />
          </div>
          <p className="text-xl font-bold text-white mt-2">
            ${Number(overview.dailyCostUsedUsd || 0).toFixed(4)} <span className="text-xs font-normal text-slate-400">/ ${Number(cfg.dailySharedBudgetUsd).toFixed(2)}</span>
          </p>
          <p className="text-xs text-slate-400 mt-1">Owner Reserve: {cfg.ownerReservedBudgetPercent}% protected</p>
        </div>
        <div className="p-4 rounded-2xl bg-slate-900 border border-slate-800">
          <div className="flex items-center justify-between text-xs text-slate-400">
            <span>AI Requests (Today / Month)</span>
            <Users className="w-4 h-4 text-violet-400" />
          </div>
          <p className="text-xl font-bold text-white mt-2">{overview.dailyRequests} / {overview.monthlyRequests}</p>
          <p className="text-xs text-slate-400 mt-1">Cache hits today: {overview.dailyCachedRequests}</p>
        </div>
        <div className="p-4 rounded-2xl bg-slate-900 border border-slate-800 text-xs space-y-1">
          <p className="font-semibold text-slate-300">Service Health (FR-089)</p>
          <p>Gemini: <strong className="text-cyan-300">{overview.serviceStatus.geminiApiMode}</strong></p>
          <p>Playwright Worker: <strong className={overview.serviceStatus.playwrightWorker === "UP" ? "text-emerald-400" : "text-amber-400"}>{overview.serviceStatus.playwrightWorker}</strong></p>
          <p>Database: <strong className="text-emerald-400">{overview.serviceStatus.database}</strong></p>
        </div>
      </div>

      {/* Budgets & Scheduler Config (FR-081, FR-082, FR-091) */}
      <form onSubmit={saveGovernance} className="p-5 rounded-2xl bg-slate-900 border border-slate-800 space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <h3 className="font-semibold text-white text-sm">Shared Budgets, Owner Reserve &amp; Scheduler Configuration</h3>
          <div className="flex flex-wrap items-center gap-2">
            <JsonInputPanel
              title="Update Governance Config via JSON"
              buttonLabel="Config JSON"
              applyLabel="Apply Governance JSON"
              sampleJson={{
                defaultGeminiModel: cfg.defaultGeminiModel,
                dailySharedBudgetUsd: cfg.dailySharedBudgetUsd,
                monthlySharedBudgetUsd: cfg.monthlySharedBudgetUsd,
                ownerReservedBudgetPercent: cfg.ownerReservedBudgetPercent,
                ownerInactivityTimeoutMinutes: cfg.ownerInactivityTimeoutMinutes,
                providerRpmLimit: cfg.providerRpmLimit,
                memberAiGloballyPaused: cfg.memberAiGloballyPaused,
              }}
              onApply={async (parsed) => {
                await apiRequest("/api/admin/governance", { method: "PUT", body: JSON.stringify(parsed) });
                setMessage("Owner governance updated via JSON.");
                await load();
              }}
            />
            <button
              type="button"
              onClick={() => setCfg({ ...cfg, memberAiGloballyPaused: !cfg.memberAiGloballyPaused })}
              className={`inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl text-xs font-semibold ${
                cfg.memberAiGloballyPaused ? "bg-rose-600 text-white" : "bg-slate-800 text-amber-300"
              }`}
            >
              {cfg.memberAiGloballyPaused ? <PlayCircle className="w-4 h-4" /> : <PauseCircle className="w-4 h-4" />}
              {cfg.memberAiGloballyPaused ? "Member AI Paused (Click to Resume)" : "Pause All Member AI Access"}
            </button>
          </div>
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3 text-xs">
          <div>
            <label className="block text-slate-400 mb-1">Default Gemini Model</label>
            <input value={cfg.defaultGeminiModel} onChange={(e) => setCfg({ ...cfg, defaultGeminiModel: e.target.value })} className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-700" />
          </div>
          <div>
            <label className="block text-slate-400 mb-1">Daily Shared Budget (USD)</label>
            <input type="number" step="0.5" value={cfg.dailySharedBudgetUsd} onChange={(e) => setCfg({ ...cfg, dailySharedBudgetUsd: Number(e.target.value) })} className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-700" />
          </div>
          <div>
            <label className="block text-slate-400 mb-1">Monthly Shared Budget (USD)</label>
            <input type="number" step="1" value={cfg.monthlySharedBudgetUsd} onChange={(e) => setCfg({ ...cfg, monthlySharedBudgetUsd: Number(e.target.value) })} className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-700" />
          </div>
          <div>
            <label className="block text-slate-400 mb-1">Owner-Reserved Budget (%)</label>
            <input type="number" min={0} max={95} value={cfg.ownerReservedBudgetPercent} onChange={(e) => setCfg({ ...cfg, ownerReservedBudgetPercent: Number(e.target.value) })} className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-700" />
          </div>
          <div>
            <label className="block text-slate-400 mb-1">Owner Inactivity Timeout (min)</label>
            <input type="number" min={1} value={cfg.ownerInactivityTimeoutMinutes} onChange={(e) => setCfg({ ...cfg, ownerInactivityTimeoutMinutes: Number(e.target.value) })} className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-700" />
          </div>
          <div>
            <label className="block text-slate-400 mb-1">Provider RPM Limit (All Users)</label>
            <input type="number" min={1} value={cfg.providerRpmLimit} onChange={(e) => setCfg({ ...cfg, providerRpmLimit: Number(e.target.value) })} className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-700" />
          </div>
          <div>
            <label className="block text-slate-400 mb-1">Default Member Daily Requests</label>
            <input type="number" min={1} value={cfg.defaultMemberDailyRequests} onChange={(e) => setCfg({ ...cfg, defaultMemberDailyRequests: Number(e.target.value) })} className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-700" />
          </div>
          <div>
            <label className="block text-slate-400 mb-1">Retention: Originals (days)</label>
            <input type="number" min={7} value={cfg.retentionDaysOriginals} onChange={(e) => setCfg({ ...cfg, retentionDaysOriginals: Number(e.target.value) })} className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-700" />
          </div>
        </div>

        <div className="flex justify-end">
          <button type="submit" className="inline-flex items-center gap-1.5 px-5 py-2 rounded-xl bg-cyan-600 hover:bg-cyan-500 text-white text-xs font-semibold">
            <Check className="w-4 h-4" /> Save Governance Config
          </button>
        </div>
      </form>

      {/* Members & Invitations (FR-088, FR-090) */}
      <div className="p-5 rounded-2xl bg-slate-900 border border-slate-800 space-y-4">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <h3 className="font-semibold text-white text-sm">Members &amp; Per-Member Quotas (Aggregate Only — FR-090)</h3>
          <form onSubmit={handleInvite} className="flex gap-2">
            <input required type="email" value={inviteEmail} onChange={(e) => setInviteEmail(e.target.value)} placeholder="friend@example.com" className="px-3 py-1.5 rounded-xl bg-slate-950 border border-slate-700 text-xs" />
            <button type="submit" className="inline-flex items-center gap-1.5 px-3.5 py-1.5 rounded-xl bg-cyan-600 hover:bg-cyan-500 text-white text-xs font-semibold">
              <UserPlus className="w-3.5 h-3.5" /> Invite Member
            </button>
          </form>
        </div>

        <div className="overflow-x-auto">
          <table className="w-full text-left text-xs">
            <thead className="text-slate-400 border-b border-slate-800">
              <tr>
                <th className="py-2 px-3">Account</th>
                <th className="py-2 px-3">Role / Status</th>
                <th className="py-2 px-3">Daily AI Usage</th>
                <th className="py-2 px-3">Monthly Cost</th>
                <th className="py-2 px-3">Quota &amp; Controls</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-800">
              {members.map((m) => (
                <tr key={m.id}>
                  <td className="py-3 px-3">
                    <p className="font-semibold text-white">{m.fullName}</p>
                    <p className="text-slate-400">{m.email}</p>
                  </td>
                  <td className="py-3 px-3 space-x-1">
                    <StatusBadge value={m.role} />
                    <StatusBadge value={m.status} />
                  </td>
                  <td className="py-3 px-3">
                    {m.dailyRequestsUsed} / {m.quota.dailyRequestLimit} reqs
                  </td>
                  <td className="py-3 px-3">${Number(m.monthlyCostUsedUsd || 0).toFixed(4)}</td>
                  <td className="py-3 px-3">
                    {m.role === "MEMBER" ? (
                      <div className="flex flex-wrap items-center gap-1.5">
                        <button onClick={() => updateMemberDailyLimit(m, m.quota.dailyRequestLimit + 25)} className="px-2 py-1 rounded bg-slate-800 hover:bg-slate-700 text-cyan-300">
                          +25 Quota
                        </button>
                        <button onClick={() => toggleMemberAiPause(m)} className={`px-2 py-1 rounded ${m.quota.aiAccessPaused ? "bg-emerald-950 text-emerald-300" : "bg-amber-950 text-amber-300"}`}>
                          {m.quota.aiAccessPaused ? "Resume AI" : "Pause AI"}
                        </button>
                        <button
                          onClick={async () => {
                            const next = m.status === "ACTIVE" ? "DISABLED" : "ACTIVE";
                            await apiRequest(`/api/admin/members/${m.id}/status?status=${next}`, { method: "PATCH" });
                            await load();
                          }}
                          className="px-2 py-1 rounded bg-slate-800 hover:bg-slate-700 text-slate-300"
                        >
                          {m.status === "ACTIVE" ? "Disable" : "Enable"}
                        </button>
                        <button
                          onClick={async () => {
                            await apiRequest(`/api/admin/members/${m.id}`, { method: "DELETE" });
                            await load();
                          }}
                          className="p-1 rounded bg-rose-950/60 text-rose-300 hover:bg-rose-900"
                          title="Remove member"
                        >
                          <Trash2 className="w-3.5 h-3.5" />
                        </button>
                      </div>
                    ) : (
                      <span className="text-cyan-400 font-medium">Primary Owner (Highest Priority)</span>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>

        {invitations.length > 0 && (
          <div className="pt-3 border-t border-slate-800">
            <p className="text-xs font-semibold text-slate-300 mb-2">Active Invitations</p>
            <div className="flex flex-wrap gap-2">
              {invitations.map((inv) => (
                <div key={inv.id} className="px-3 py-1.5 rounded-lg bg-slate-950 border border-slate-800 text-xs">
                  {inv.email} · <strong className="text-cyan-300">{inv.inviteCode}</strong> ({inv.status})
                </div>
              ))}
            </div>
          </div>
        )}
      </div>

      {/* Audit Logs */}
      <div className="p-5 rounded-2xl bg-slate-900 border border-slate-800 space-y-3">
        <h3 className="font-semibold text-white text-sm">Security &amp; Governance Audit Logs (NFR-006)</h3>
        <div className="max-h-60 overflow-y-auto divide-y divide-slate-800 text-xs">
          {auditLogs.map((a) => (
            <div key={a.id} className="py-2 flex flex-wrap items-center justify-between gap-2">
              <div>
                <span className="font-semibold text-cyan-300">{a.action}</span>{" "}
                <span className="text-slate-300">({a.actorEmail || "system"})</span>{" "}
                <span className="text-slate-400">— {a.details}</span>
              </div>
              <span className="text-slate-500">{new Date(a.createdAt).toLocaleString()}</span>
            </div>
          ))}
        </div>
      </div>
    </div>
  );
};
