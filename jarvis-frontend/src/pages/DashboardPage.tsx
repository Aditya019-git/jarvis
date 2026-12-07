import React, { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import {
  Sparkles,
  ScanSearch,
  Send,
  FileText,
  Briefcase,
  Clock,
  CheckCircle2,
  Cpu,
  AlertTriangle,
  ArrowRight,
} from "lucide-react";
import { apiRequest } from "../api/client";
import { useAuth } from "../context/AuthContext";
import { ApplicationRecord } from "../types";
import { StatusBadge } from "../components/StatusBadge";

export const DashboardPage: React.FC = () => {
  const PAGE_SIZE = 5;
  const { user } = useAuth();
  const [summary, setSummary] = useState<any>(null);
  const [allApps, setAllApps] = useState<ApplicationRecord[]>([]);
  const [visibleCount, setVisibleCount] = useState(PAGE_SIZE);
  const [aiStatus, setAiStatus] = useState<any>(null);
  const [counts, setCounts] = useState({ profiles: 0, documents: 0, jobs: 0 });
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    Promise.all([
      apiRequest("/api/applications/summary").catch(() => null),
      apiRequest<ApplicationRecord[]>("/api/applications").catch(() => []),
      apiRequest("/api/ai/status").catch(() => null),
      apiRequest<any[]>("/api/profiles").catch(() => []),
      apiRequest<any[]>("/api/documents").catch(() => []),
      apiRequest<any[]>("/api/jobs").catch(() => []),
    ]).then(([sum, apps, ai, profs, docs, jobs]) => {
      setSummary(sum);
      setAllApps(apps);
      setAiStatus(ai);
      setCounts({ profiles: profs.length, documents: docs.length, jobs: jobs.length });
      setLoading(false);
    });
  }, []);

  if (loading) {
    return <div className="p-8 text-slate-400">Loading Jarvis workspace...</div>;
  }

  const recent: ApplicationRecord[] = allApps.length > 0 ? allApps : summary?.recentApplications || [];
  const needsSetup = counts.profiles === 0 || counts.documents === 0;

  return (
    <div className="space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
        <div>
          <h2 className="text-2xl font-bold text-white tracking-tight">
            Welcome back, {user?.fullName}
          </h2>
          <p className="text-sm text-slate-400 mt-0.5">
            Jarvis prepares tailored drafts and form previews; you choose every profile, resume, and final submission.
          </p>
        </div>
        <div className="flex flex-wrap gap-2">
          <Link
            to="/jobs"
            className="inline-flex items-center gap-2 px-4 py-2 rounded-xl bg-gradient-to-r from-cyan-500 to-blue-600 text-white text-sm font-semibold shadow-lg shadow-cyan-500/20"
          >
            <ScanSearch className="w-4 h-4" /> Intake New Job
          </Link>
          <Link
            to="/apply"
            className="inline-flex items-center gap-2 px-4 py-2 rounded-xl bg-slate-800 hover:bg-slate-700 text-slate-100 text-sm font-medium border border-slate-700"
          >
            <Send className="w-4 h-4" /> Open Apply Studio
          </Link>
        </div>
      </div>

      {needsSetup && (
        <div className="p-4 rounded-2xl bg-cyan-950/30 border border-cyan-800/50 flex flex-col sm:flex-row sm:items-center justify-between gap-4">
          <div className="flex items-start gap-3">
            <Sparkles className="w-5 h-5 text-cyan-400 shrink-0 mt-0.5" />
            <div>
              <h3 className="text-sm font-semibold text-white">Complete your Jarvis Setup Wizard</h3>
              <p className="text-xs text-slate-300 mt-0.5">
                Add your personal details, education, at least one professional profile (e.g. Fresher &amp; Experienced), and upload a resume to start applying.
              </p>
            </div>
          </div>
          <div className="flex gap-2 shrink-0">
            <Link to="/profile-data" className="px-3 py-1.5 rounded-lg bg-slate-800 text-xs font-medium text-white hover:bg-slate-700">
              1. Personal Data
            </Link>
            <Link to="/documents" className="px-3 py-1.5 rounded-lg bg-slate-800 text-xs font-medium text-white hover:bg-slate-700">
              2. Upload Resume
            </Link>
            <Link to="/profiles" className="px-3 py-1.5 rounded-lg bg-cyan-600 text-xs font-semibold text-white hover:bg-cyan-500">
              3. Create Profile
            </Link>
          </div>
        </div>
      )}

      {/* KPI Cards */}
      <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-4 gap-4">
        <div className="p-5 rounded-2xl bg-slate-900 border border-slate-800">
          <div className="flex items-center justify-between text-slate-400 text-xs font-medium">
            <span>Total Applications</span>
            <CheckCircle2 className="w-4 h-4 text-emerald-400" />
          </div>
          <p className="text-3xl font-bold text-white mt-2">{summary?.totalApplications ?? 0}</p>
          <p className="text-xs text-slate-400 mt-1">
            Submitted: {(summary?.byStatus?.SUBMITTED || 0) + (summary?.byStatus?.APPLIED || 0)} · Interviews: {summary?.byStatus?.INTERVIEW || 0}
          </p>
        </div>

        <div className="p-5 rounded-2xl bg-slate-900 border border-slate-800">
          <div className="flex items-center justify-between text-slate-400 text-xs font-medium">
            <span>Pending Human Approval</span>
            <Clock className="w-4 h-4 text-amber-400" />
          </div>
          <p className="text-3xl font-bold text-amber-300 mt-2">{summary?.pendingApprovals ?? 0}</p>
          <p className="text-xs text-slate-400 mt-1">Drafts &amp; previews awaiting your sign-off</p>
        </div>

        <div className="p-5 rounded-2xl bg-slate-900 border border-slate-800">
          <div className="flex items-center justify-between text-slate-400 text-xs font-medium">
            <span>Profiles &amp; Documents</span>
            <Briefcase className="w-4 h-4 text-cyan-400" />
          </div>
          <p className="text-3xl font-bold text-white mt-2">
            {counts.profiles} <span className="text-base font-normal text-slate-400">/ {counts.documents} docs</span>
          </p>
          <p className="text-xs text-slate-400 mt-1">{counts.jobs} analyzed job opportunities</p>
        </div>

        <div className="p-5 rounded-2xl bg-slate-900 border border-slate-800">
          <div className="flex items-center justify-between text-slate-400 text-xs font-medium">
            <span>AI Quota &amp; Priority</span>
            <Cpu className="w-4 h-4 text-violet-400" />
          </div>
          <p className="text-2xl font-bold text-white mt-2">
            {aiStatus?.dailyRequestsUsed ?? 0}
            <span className="text-sm font-normal text-slate-400"> / {aiStatus?.dailyRequestLimit ?? 50} today</span>
          </p>
          <p className="text-xs text-slate-400 mt-1">
            Model: <span className="text-cyan-300">{aiStatus?.activeModel || "local-fallback"}</span> · Priority: {aiStatus?.yourPriorityScore ?? 40}
          </p>
        </div>
      </div>

      {/* AI Queue & Quota Notification Bar (FR-085) */}
      {aiStatus && (
        <div className="p-4 rounded-2xl bg-slate-900 border border-slate-800 flex flex-wrap items-center justify-between gap-4 text-xs">
          <div className="flex items-center gap-3">
            <span className={`w-2.5 h-2.5 rounded-full ${aiStatus.aiPaused ? "bg-rose-500" : "bg-emerald-400"}`} />
            <div>
              <span className="font-semibold text-white">AI Scheduler Status: </span>
              <span className="text-slate-300">
                {aiStatus.aiPaused
                  ? "Member AI access is currently paused by Owner"
                  : aiStatus.geminiConfigured
                  ? `Connected to Gemini (${aiStatus.activeModel})`
                  : "Running in Local Heuristic Fallback mode (set GEMINI_API_KEY in .env for Gemini Developer API)"}
              </span>
            </div>
          </div>
          <div className="flex items-center gap-4 text-slate-400">
            <span>Queue Depth: <strong className="text-white">{aiStatus.queueDepth}</strong></span>
            <span>Owner Active: <strong className="text-cyan-300">{aiStatus.ownerActive ? "Yes" : "No"}</strong></span>
            <span>Daily Cost: <strong className="text-white">${Number(aiStatus.dailyCostUsedUsd || 0).toFixed(4)} / ${Number(aiStatus.dailyCostLimitUsd || 0).toFixed(2)}</strong></span>
          </div>
        </div>
      )}

      {aiStatus?.aiPaused && (
        <div className="p-4 rounded-2xl bg-rose-950/50 border border-rose-700/60 flex items-center gap-3 text-sm text-rose-200">
          <AlertTriangle className="w-5 h-5 shrink-0" />
          <span>AI access is currently paused for your account. You can still apply manually using all Jarvis tools (graceful degradation).</span>
        </div>
      )}

      {/* Recent Applications */}
      <div className="rounded-2xl bg-slate-900 border border-slate-800 overflow-hidden">
        <div className="px-5 py-4 border-b border-slate-800 flex items-center justify-between">
          <h3 className="font-semibold text-white">Recent Applications</h3>
          <Link to="/applications" className="text-xs text-cyan-400 hover:text-cyan-300 inline-flex items-center gap-1">
            View all history <ArrowRight className="w-3.5 h-3.5" />
          </Link>
        </div>
        {recent.length === 0 ? (
          <div className="p-8 text-center text-sm text-slate-400">
            No applications recorded yet. Start by pasting a LinkedIn post or uploading a screenshot in{" "}
            <Link to="/jobs" className="text-cyan-400 underline">Job Intake &amp; AI</Link>.
          </div>
        ) : (
          <>
            <div className="divide-y divide-slate-800">
              {recent.slice(0, visibleCount).map((app) => (
                <Link
                  key={app.id}
                  to={`/applications/${app.id}`}
                  className="px-5 py-3.5 flex flex-col sm:flex-row sm:items-center justify-between gap-2 hover:bg-slate-800/40 transition"
                >
                  <div>
                    <p className="text-sm font-semibold text-white">
                      {app.jobTitle} <span className="text-slate-400 font-normal">@ {app.companyName}</span>
                    </p>
                    <p className="text-xs text-slate-400 mt-0.5">
                      Method: {app.applicationMethod} · Profile: {app.profileNameSnapshot || "—"} · File: {app.submittedFilename || "—"}
                    </p>
                  </div>
                  <div className="flex items-center gap-2">
                    <StatusBadge value={app.channelState} />
                    <StatusBadge value={app.status} />
                  </div>
                </Link>
              ))}
            </div>
            {recent.length > PAGE_SIZE && (
              <div className="px-5 py-3 border-t border-slate-800 flex flex-wrap items-center justify-between gap-2 text-xs">
                <span className="text-slate-400">
                  Showing {Math.min(visibleCount, recent.length)} of {recent.length} applications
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
                  {visibleCount < recent.length && (
                    <button
                      type="button"
                      onClick={() => setVisibleCount((c) => c + PAGE_SIZE)}
                      className="px-4 py-1.5 rounded-lg bg-cyan-600 hover:bg-cyan-500 text-white font-semibold"
                    >
                      Load More ({recent.length - visibleCount} remaining)
                    </button>
                  )}
                </div>
              </div>
            )}
          </>
        )}
      </div>

      {/* Quick Links Grid */}
      <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
        <Link to="/profiles" className="p-4 rounded-2xl bg-slate-900 border border-slate-800 hover:border-cyan-500/40 transition">
          <Briefcase className="w-5 h-5 text-cyan-400 mb-2" />
          <h4 className="font-semibold text-white text-sm">Multi-Variant Role Profiles</h4>
          <p className="text-xs text-slate-400 mt-1">Maintain Fresher &amp; Experienced variants for the same role without duplicating personal data.</p>
        </Link>
        <Link to="/documents" className="p-4 rounded-2xl bg-slate-900 border border-slate-800 hover:border-cyan-500/40 transition">
          <FileText className="w-5 h-5 text-emerald-400 mb-2" />
          <h4 className="font-semibold text-white text-sm">Immutable Document Vault</h4>
          <p className="text-xs text-slate-400 mt-1">Compress PDFs/images and create renamed application-specific copies while preserving originals.</p>
        </Link>
        <Link to="/apply" className="p-4 rounded-2xl bg-slate-900 border border-slate-800 hover:border-cyan-500/40 transition">
          <Send className="w-5 h-5 text-violet-400 mb-2" />
          <h4 className="font-semibold text-white text-sm">Email, WhatsApp &amp; Playwright</h4>
          <p className="text-xs text-slate-400 mt-1">Draft emails, launch prefilled WhatsApp handoffs, or preview career forms before explicit approval.</p>
        </Link>
      </div>
    </div>
  );
};
