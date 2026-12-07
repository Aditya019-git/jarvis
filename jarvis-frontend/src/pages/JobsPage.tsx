import React, { useEffect, useState } from "react";
import { useNavigate } from "react-router-dom";
import {
  Sparkles,
  Image,
  FileText,
  Link2,
  Check,
  ArrowRight,
  AlertCircle,
  Code2,
  CheckCircle2,
  Edit3,
  X,
  Trash2,
  Mail,
  MessageCircle,
  Globe,
  Wand2,
} from "lucide-react";
import { apiRequest } from "../api/client";
import { ApplicationRecord, JobRecord, ProfileRecommendation } from "../types";
import { StatusBadge } from "../components/StatusBadge";
import { JsonInputPanel } from "../components/JsonInputPanel";

const APPLIED_STATUSES = new Set(["SUBMITTED", "APPLIED", "INTERVIEW"]);

export const JobsPage: React.FC = () => {
  const PAGE_SIZE = 5;
  const navigate = useNavigate();
  const [intakeTab, setIntakeTab] = useState<"text" | "screenshot" | "url" | "json">("text");
  const [jobs, setJobs] = useState<JobRecord[]>([]);
  const [visibleJobsCount, setVisibleJobsCount] = useState(PAGE_SIZE);
  const [appliedJobIds, setAppliedJobIds] = useState<Set<string>>(new Set());

  // Edit form stays hidden until the user clicks "Edit" on a saved job
  const [editingJob, setEditingJob] = useState<JobRecord | null>(null);
  const [hasUnsavedChanges, setHasUnsavedChanges] = useState(false);

  // Advisory AI profile match results (shown on demand)
  const [recJob, setRecJob] = useState<JobRecord | null>(null);
  const [recommendations, setRecommendations] = useState<ProfileRecommendation[]>([]);
  const [recNote, setRecNote] = useState<string | null>(null);

  // Intake Inputs
  const [rawText, setRawText] = useState("");
  const [sourceUrl, setSourceUrl] = useState("");
  const [careerUrl, setCareerUrl] = useState("");
  const [urlCompany, setUrlCompany] = useState("");
  const [urlTitle, setUrlTitle] = useState("");
  const [urlJd, setUrlJd] = useState("");

  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [message, setMessage] = useState<string | null>(null);
  const [lastCreatedJob, setLastCreatedJob] = useState<JobRecord | null>(null);

  const loadJobs = async () => {
    const [list, apps] = await Promise.all([
      apiRequest<JobRecord[]>("/api/jobs"),
      apiRequest<ApplicationRecord[]>("/api/applications"),
    ]);
    setJobs(list);
    setAppliedJobIds(
      new Set(apps.filter((a) => a.jobId && APPLIED_STATUSES.has(a.status)).map((a) => a.jobId as string))
    );
  };

  useEffect(() => {
    loadJobs().catch((e) => setError(e.message));
  }, []);

  const openEditForm = (job: JobRecord) => {
    setEditingJob({ ...job });
    setHasUnsavedChanges(false);
    setError(null);
    setMessage(null);
  };

  const closeEditForm = () => {
    setEditingJob(null);
    setHasUnsavedChanges(false);
  };

  const persistEditingJobIfDirty = async (): Promise<JobRecord | null> => {
    if (!editingJob) return null;
    if (!hasUnsavedChanges) return editingJob;
    const updated = await apiRequest<JobRecord>(`/api/jobs/${editingJob.id}`, {
      method: "PUT",
      body: JSON.stringify(editingJob),
    });
    setEditingJob(updated);
    setJobs((prev) => prev.map((j) => (j.id === updated.id ? updated : j)));
    setHasUnsavedChanges(false);
    return updated;
  };

  const handleNavigateApply = async (targetPath: string, jobIdBeingApplied: string) => {
    setError(null);
    try {
      if (editingJob && editingJob.id === jobIdBeingApplied) {
        await persistEditingJobIfDirty();
      }
      navigate(targetPath);
    } catch (err: any) {
      setError(err.message);
    }
  };

  const handleTextIntake = async (e: React.FormEvent) => {
    e.preventDefault();
    setBusy(true);
    setError(null);
    setMessage(null);
    try {
      const created = await apiRequest<JobRecord>("/api/jobs/intake/text", {
        method: "POST",
        body: JSON.stringify({ rawText, sourceUrl: sourceUrl || null, sourceType: "LINKEDIN_TEXT" }),
      });
      setRawText("");
      setSourceUrl("");
      setLastCreatedJob(created);
      setMessage(`Job extracted via ${created.extractionProvider} and added to Saved Job Opportunities.`);
      await loadJobs();
    } catch (err: any) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  const handleScreenshotIntake = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    setBusy(true);
    setError(null);
    setMessage(null);
    const fd = new FormData();
    fd.append("file", file);
    if (sourceUrl) fd.append("sourceUrl", sourceUrl);
    try {
      const created = await apiRequest<JobRecord>("/api/jobs/intake/screenshot", { method: "POST", body: fd });
      setLastCreatedJob(created);
      setMessage(`Screenshot processed via ${created.extractionProvider} and added to Saved Job Opportunities.`);
      await loadJobs();
    } catch (err: any) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  const handleUrlIntake = async (e: React.FormEvent) => {
    e.preventDefault();
    setBusy(true);
    setError(null);
    setMessage(null);
    try {
      const created = await apiRequest<JobRecord>("/api/jobs/intake/url", {
        method: "POST",
        body: JSON.stringify({ url: careerUrl, companyName: urlCompany || null, jobTitle: urlTitle || null, pastedJd: urlJd || null }),
      });
      setCareerUrl("");
      setUrlCompany("");
      setUrlTitle("");
      setUrlJd("");
      setLastCreatedJob(created);
      setMessage("Career / Google Form URL saved to Saved Job Opportunities.");
      await loadJobs();
    } catch (err: any) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  const handleSaveJobEdits = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!editingJob) return;
    setError(null);
    setMessage(null);
    try {
      const updated = await apiRequest<JobRecord>(`/api/jobs/${editingJob.id}`, {
        method: "PUT",
        body: JSON.stringify(editingJob),
      });
      setJobs((prev) => prev.map((j) => (j.id === updated.id ? updated : j)));
      setEditingJob(null);
      setHasUnsavedChanges(false);
      setLastCreatedJob(null);
      setMessage("Job details saved! Target Job name is updated across Jarvis.");
    } catch (err: any) {
      setError(err.message);
    }
  };

  const handleDeleteJob = async (job: JobRecord) => {
    if (!window.confirm(`Delete saved job "${job.jobTitle || "Untitled Role"}"?`)) return;
    setError(null);
    try {
      await apiRequest(`/api/jobs/${job.id}`, { method: "DELETE" });
      if (editingJob?.id === job.id) closeEditForm();
      if (recJob?.id === job.id) {
        setRecJob(null);
        setRecommendations([]);
      }
      setJobs((prev) => prev.filter((j) => j.id !== job.id));
      setMessage("Saved job opportunity deleted.");
    } catch (err: any) {
      setError(err.message);
    }
  };

  const handleRecommendProfiles = async (job: JobRecord) => {
    setBusy(true);
    setError(null);
    try {
      const target = editingJob?.id === job.id ? (await persistEditingJobIfDirty()) || job : job;
      const res = await apiRequest<{ recommendations: ProfileRecommendation[]; note: string; provider: string }>(
        `/api/jobs/${target.id}/recommend-profiles`,
        { method: "POST" }
      );
      setRecJob(target);
      setRecommendations(res.recommendations || []);
      setRecNote(`${res.note} (Source: ${res.provider})`);
    } catch (err: any) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="space-y-6">
      <div>
        <h2 className="text-2xl font-bold text-white">Job Intake &amp; Gemini AI Analyzer</h2>
        <p className="text-sm text-slate-400">
          Paste a LinkedIn post/JD, upload a screenshot, or add a career URL. Click <strong>Edit</strong> on any saved job whenever you want to review or update extracted fields.
        </p>
      </div>

      {message && (
        <div className="p-3.5 rounded-xl bg-emerald-950/60 border border-emerald-700/60 text-emerald-200 text-sm flex flex-wrap items-center justify-between gap-2">
          <span>{message}</span>
          {lastCreatedJob && editingJob?.id !== lastCreatedJob.id && (
            <button
              type="button"
              onClick={() => openEditForm(lastCreatedJob)}
              className="inline-flex items-center gap-1 px-3 py-1 rounded-lg bg-emerald-600 hover:bg-emerald-500 text-white text-xs font-semibold"
            >
              <Edit3 className="w-3.5 h-3.5" /> Edit Extracted Details
            </button>
          )}
        </div>
      )}
      {error && <div className="p-3.5 rounded-xl bg-rose-950/60 border border-rose-700/60 text-rose-200 text-sm">{error}</div>}

      {/* Intake Box */}
      <div className="p-5 rounded-2xl bg-slate-900 border border-slate-800 space-y-4">
        <div className="flex flex-wrap gap-2">
          <button onClick={() => setIntakeTab("text")} className={`inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl text-xs font-semibold ${intakeTab === "text" ? "bg-cyan-500/20 text-cyan-300 border border-cyan-500/40" : "bg-slate-950 text-slate-400 border border-slate-800"}`}>
            <FileText className="w-4 h-4" /> Paste LinkedIn Post / JD
          </button>
          <button onClick={() => setIntakeTab("screenshot")} className={`inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl text-xs font-semibold ${intakeTab === "screenshot" ? "bg-cyan-500/20 text-cyan-300 border border-cyan-500/40" : "bg-slate-950 text-slate-400 border border-slate-800"}`}>
            <Image className="w-4 h-4" /> Upload Job Screenshot
          </button>
          <button onClick={() => setIntakeTab("url")} className={`inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl text-xs font-semibold ${intakeTab === "url" ? "bg-cyan-500/20 text-cyan-300 border border-cyan-500/40" : "bg-slate-950 text-slate-400 border border-slate-800"}`}>
            <Link2 className="w-4 h-4" /> Career Site / Google Form URL
          </button>
          <button onClick={() => setIntakeTab("json")} className={`inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl text-xs font-semibold ${intakeTab === "json" ? "bg-cyan-500/20 text-cyan-300 border border-cyan-500/40" : "bg-slate-950 text-slate-400 border border-slate-800"}`}>
            <Code2 className="w-4 h-4" /> Paste JSON
          </button>
        </div>

        {intakeTab === "json" && (
          <JsonInputPanel
            title="Import Job Opportunity JSON (Single Object or Array)"
            buttonLabel="Open Job JSON Editor"
            applyLabel="Import Job(s)"
            sampleJson={{
              companyName: "Acme Cloud",
              jobTitle: "Java Developer",
              location: "Pune / Hybrid",
              workMode: "HYBRID",
              skillsRequired: "Java, Spring Boot, PostgreSQL, REST API",
              experienceRequired: "0-1 years",
              hrName: "Priya",
              hrEmail: "hr@acmecloud.example",
              hrMobile: "+91 9876543210",
              applicationUrl: "https://acmecloud.example/careers/java",
              jobDescription: "Looking for Java Spring Boot developer.",
            }}
            onApply={async (parsed) => {
              const items = Array.isArray(parsed) ? parsed : [parsed];
              let last: JobRecord | null = null;
              for (const raw of items) {
                const payload = {
                  ...raw,
                  skillsRequired: Array.isArray(raw.skillsRequired) ? raw.skillsRequired.join(", ") : raw.skillsRequired,
                };
                last = await apiRequest<JobRecord>("/api/jobs/intake/json", {
                  method: "POST",
                  body: JSON.stringify(payload),
                });
              }
              setLastCreatedJob(last);
              setMessage(`Imported ${items.length} job(s) directly from JSON.`);
              await loadJobs();
            }}
          />
        )}

        {intakeTab === "text" && (
          <form onSubmit={handleTextIntake} className="space-y-3">
            <textarea
              required
              rows={4}
              value={rawText}
              onChange={(e) => setRawText(e.target.value)}
              placeholder={"Paste LinkedIn hiring post or full JD here...\nExample:\nHiring for: Java Backend Developer (Fresher / 0-1 yrs)\nCompany: Acme FinTech\nLocation: Bengaluru (Hybrid)\nSkills: Java, Spring Boot, PostgreSQL, REST API\nReach out at priya@acmefintech.example or WhatsApp +91 9876543210"}
              className="w-full p-3.5 rounded-xl bg-slate-950 border border-slate-700 text-sm focus:outline-none focus:border-cyan-500"
            />
            <div className="flex flex-col sm:flex-row gap-3">
              <input
                value={sourceUrl}
                onChange={(e) => setSourceUrl(e.target.value)}
                placeholder="Original LinkedIn Post URL (optional)"
                className="flex-1 px-3.5 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm"
              />
              <button type="submit" disabled={busy} className="inline-flex items-center justify-center gap-2 px-5 py-2.5 rounded-xl bg-gradient-to-r from-cyan-500 to-blue-600 text-white text-sm font-semibold disabled:opacity-50">
                <Sparkles className="w-4 h-4" /> {busy ? "Extracting..." : "Extract Job Details"}
              </button>
            </div>
          </form>
        )}

        {intakeTab === "screenshot" && (
          <div className="space-y-3">
            <input
              value={sourceUrl}
              onChange={(e) => setSourceUrl(e.target.value)}
              placeholder="Original LinkedIn Post URL (optional)"
              className="w-full px-3.5 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm"
            />
            <label className="flex flex-col items-center justify-center p-6 rounded-xl border-2 border-dashed border-slate-700 hover:border-cyan-500/60 bg-slate-950/60 cursor-pointer">
              <Image className="w-7 h-7 text-cyan-400 mb-2" />
              <span className="text-sm font-medium text-white">{busy ? "Analyzing screenshot..." : "Upload LinkedIn / Job Post Screenshot (PNG, JPG)"}</span>
              <span className="text-xs text-slate-400 mt-1">Processed via Gemini Vision when GEMINI_API_KEY is configured</span>
              <input type="file" accept="image/png,image/jpeg,image/webp" onChange={handleScreenshotIntake} className="hidden" />
            </label>
          </div>
        )}

        {intakeTab === "url" && (
          <form onSubmit={handleUrlIntake} className="grid grid-cols-1 md:grid-cols-2 gap-3">
            <input required type="url" value={careerUrl} onChange={(e) => setCareerUrl(e.target.value)} placeholder="Career Portal or Google Form URL *" className="md:col-span-2 px-3.5 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm" />
            <input value={urlCompany} onChange={(e) => setUrlCompany(e.target.value)} placeholder="Company Name (optional)" className="px-3.5 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm" />
            <input value={urlTitle} onChange={(e) => setUrlTitle(e.target.value)} placeholder="Job Title (optional)" className="px-3.5 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm" />
            <textarea rows={3} value={urlJd} onChange={(e) => setUrlJd(e.target.value)} placeholder="Optional pasted JD text for AI profile matching" className="md:col-span-2 px-3.5 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm" />
            <div className="md:col-span-2 flex justify-end">
              <button type="submit" disabled={busy} className="px-5 py-2 rounded-xl bg-cyan-600 hover:bg-cyan-500 text-white text-sm font-semibold">
                Save URL Opportunity
              </button>
            </div>
          </form>
        )}
      </div>

      {/* Saved Job Opportunities (Clean Compact List) */}
      <div className="rounded-2xl bg-slate-900 border border-slate-800 overflow-hidden">
        <div className="px-5 py-3.5 border-b border-slate-800 flex items-center justify-between gap-2">
          <h3 className="font-semibold text-white text-sm">Saved Job Opportunities ({jobs.length})</h3>
          <span className="text-xs text-slate-400">Click Edit on any job to open its full extracted details form</span>
        </div>

        {jobs.length === 0 ? (
          <p className="p-8 text-sm text-slate-400 text-center">
            No saved job opportunities yet. Paste a job post, upload a screenshot, or add a career URL above.
          </p>
        ) : (
          <>
          <div className="divide-y divide-slate-800">
            {jobs.slice(0, visibleJobsCount).map((j) => {
              const isApplied = appliedJobIds.has(j.id);
              const isEditing = editingJob?.id === j.id;
              return (
                <div
                  key={j.id}
                  className={`px-5 py-4 flex flex-col lg:flex-row lg:items-center justify-between gap-3 transition ${
                    isEditing ? "bg-cyan-950/30 border-l-2 border-cyan-400" : "hover:bg-slate-800/30"
                  }`}
                >
                  <div className="min-w-0 space-y-1">
                    <div className="flex flex-wrap items-center gap-2">
                      <p className="text-sm font-bold text-white truncate">
                        {j.jobTitle?.trim() || "Untitled Role"}
                      </p>
                      {j.companyName?.trim() && (
                        <span className="text-xs font-medium text-cyan-300">@ {j.companyName.trim()}</span>
                      )}
                      {isApplied && (
                        <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-full text-[10px] font-semibold bg-emerald-500/20 text-emerald-300 border border-emerald-700/50">
                          <CheckCircle2 className="w-3 h-3" /> Applied
                        </span>
                      )}
                    </div>
                    <div className="flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-slate-400">
                      <span>{j.sourceType}</span>
                      {j.location && <span>· {j.location}</span>}
                      {j.hrEmail && <span>· {j.hrEmail}</span>}
                      {j.hrMobile && <span>· {j.hrMobile}</span>}
                      {j.skillsRequired && (
                        <span className="truncate max-w-md">· Skills: {j.skillsRequired}</span>
                      )}
                    </div>
                  </div>

                  {/* Clean Action Row */}
                  <div className="flex flex-wrap items-center gap-2 shrink-0">
                    <button
                      type="button"
                      onClick={() => (isEditing ? closeEditForm() : openEditForm(j))}
                      className={`inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl text-xs font-semibold border transition ${
                        isEditing
                          ? "bg-cyan-600 text-white border-cyan-600"
                          : "bg-slate-800 hover:bg-slate-700 text-slate-200 border-slate-700"
                      }`}
                    >
                      <Edit3 className="w-3.5 h-3.5" /> {isEditing ? "Editing" : "Edit"}
                    </button>
                    <button
                      type="button"
                      disabled={busy}
                      onClick={() => handleRecommendProfiles(j)}
                      className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-violet-600 hover:bg-violet-500 text-white text-xs font-semibold disabled:opacity-50"
                    >
                      <Sparkles className="w-3.5 h-3.5" /> Match Profiles
                    </button>
                    <button
                      type="button"
                      onClick={() => handleNavigateApply(`/apply?tab=email&jobId=${j.id}&openResumeBuilder=true`, j.id)}
                      className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-xl bg-slate-800 hover:bg-slate-700 text-xs font-semibold text-violet-300 border border-violet-700/60"
                      title="Build a JD-tailored custom resume PDF from your original resume"
                    >
                      <Wand2 className="w-3.5 h-3.5" /> Custom Resume
                    </button>
                    <button
                      type="button"
                      onClick={() => handleNavigateApply(`/apply?tab=email&jobId=${j.id}`, j.id)}
                      className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-xl bg-slate-800 hover:bg-slate-700 text-xs font-semibold text-cyan-300"
                      title="Apply via Email"
                    >
                      <Mail className="w-3.5 h-3.5" /> Email
                    </button>
                    <button
                      type="button"
                      onClick={() => handleNavigateApply(`/apply?tab=whatsapp&jobId=${j.id}`, j.id)}
                      className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-xl bg-slate-800 hover:bg-slate-700 text-xs font-semibold text-emerald-300"
                      title="Apply via WhatsApp"
                    >
                      <MessageCircle className="w-3.5 h-3.5" /> WhatsApp
                    </button>
                    <button
                      type="button"
                      onClick={() => handleNavigateApply(`/apply?tab=automation&jobId=${j.id}`, j.id)}
                      className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-xl bg-slate-800 hover:bg-slate-700 text-xs font-semibold text-violet-300"
                      title="Apply via Career Site / Google Form"
                    >
                      <Globe className="w-3.5 h-3.5" /> Form
                    </button>
                    <button
                      type="button"
                      onClick={() => handleDeleteJob(j)}
                      className="p-1.5 rounded-xl text-slate-400 hover:text-rose-400 hover:bg-rose-950/40 transition"
                      title="Delete saved job"
                    >
                      <Trash2 className="w-4 h-4" />
                    </button>
                  </div>
                </div>
              );
            })}
          </div>
          {jobs.length > PAGE_SIZE && (
            <div className="px-5 py-3 border-t border-slate-800 flex flex-wrap items-center justify-between gap-2 text-xs">
              <span className="text-slate-400">
                Showing {Math.min(visibleJobsCount, jobs.length)} of {jobs.length} saved jobs
              </span>
              <div className="flex items-center gap-2">
                {visibleJobsCount > PAGE_SIZE && (
                  <button
                    type="button"
                    onClick={() => setVisibleJobsCount(PAGE_SIZE)}
                    className="px-3 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-slate-300 font-semibold"
                  >
                    Show Less
                  </button>
                )}
                {visibleJobsCount < jobs.length && (
                  <button
                    type="button"
                    onClick={() => setVisibleJobsCount((c) => c + PAGE_SIZE)}
                    className="px-4 py-1.5 rounded-lg bg-cyan-600 hover:bg-cyan-500 text-white font-semibold"
                  >
                    Load More ({jobs.length - visibleJobsCount} remaining)
                  </button>
                )}
              </div>
            </div>
          )}
          </>
        )}
      </div>

      {/* Expandable Full Details Form — ONLY visible after clicking "Edit" on a saved job */}
      {editingJob && (
        <form onSubmit={handleSaveJobEdits} className="p-5 rounded-2xl bg-slate-900 border border-cyan-700/60 space-y-4">
          <div className="flex flex-wrap items-center justify-between gap-2 pb-3 border-b border-slate-800">
            <div>
              <h3 className="font-bold text-white">
                Edit Extracted Details — {editingJob.jobTitle?.trim() || "Untitled Role"}
              </h3>
              <p className="text-xs text-slate-400">
                Source: {editingJob.sourceType} · Provider: {editingJob.extractionProvider || "MANUAL"}
                {hasUnsavedChanges && <span className="ml-2 text-amber-400 font-semibold">· Unsaved edits</span>}
              </p>
            </div>
            <div className="flex items-center gap-2">
              <button
                type="submit"
                className="inline-flex items-center gap-1.5 px-4 py-2 rounded-xl bg-cyan-600 hover:bg-cyan-500 text-white text-xs font-semibold"
              >
                <Check className="w-3.5 h-3.5" /> Save Changes
              </button>
              <button
                type="button"
                onClick={closeEditForm}
                className="inline-flex items-center gap-1 px-3 py-2 rounded-xl bg-slate-800 hover:bg-slate-700 text-slate-300 text-xs font-semibold"
              >
                <X className="w-3.5 h-3.5" /> Close
              </button>
            </div>
          </div>

          {editingJob.extractionWarnings && (
            <div className="p-3 rounded-xl bg-amber-950/40 border border-amber-700/50 text-amber-200 text-xs flex items-start gap-2">
              <AlertCircle className="w-4 h-4 shrink-0 mt-0.5" />
              <span>{editingJob.extractionWarnings}</span>
            </div>
          )}

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 text-sm">
            {[
              ["Company Name", "companyName"],
              ["Job Title", "jobTitle"],
              ["Location", "location"],
              ["Experience Required", "experienceRequired"],
              ["Skills Required (comma separated)", "skillsRequired"],
              ["Salary Range", "salaryRange"],
              ["HR / Recruiter Name (blank if unknown)", "hrName"],
              ["HR Mobile (blank if unknown)", "hrMobile"],
              ["HR Email (blank if unknown)", "hrEmail"],
              ["Career / Application URL", "applicationUrl"],
            ].map(([label, key]) => (
              <div key={key}>
                <label className="block text-xs text-slate-400 mb-1">{label}</label>
                <input
                  value={(editingJob as any)[key] || ""}
                  onChange={(e) => {
                    setEditingJob({ ...editingJob, [key]: e.target.value });
                    setHasUnsavedChanges(true);
                  }}
                  className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm"
                />
              </div>
            ))}
            <div className="sm:col-span-2">
              <label className="block text-xs text-slate-400 mb-1">Job Description</label>
              <textarea
                rows={4}
                value={editingJob.jobDescription || ""}
                onChange={(e) => {
                  setEditingJob({ ...editingJob, jobDescription: e.target.value });
                  setHasUnsavedChanges(true);
                }}
                className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm"
              />
            </div>
          </div>

          <div className="flex flex-wrap items-center justify-between gap-2 pt-3 border-t border-slate-800">
            <div className="flex flex-wrap gap-2">
              <button
                type="button"
                onClick={() => handleNavigateApply(`/apply?tab=email&jobId=${editingJob.id}`, editingJob.id)}
                className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-slate-800 hover:bg-slate-700 text-xs font-semibold text-cyan-300"
              >
                Apply via Email <ArrowRight className="w-3.5 h-3.5" />
              </button>
              <button
                type="button"
                onClick={() => handleNavigateApply(`/apply?tab=whatsapp&jobId=${editingJob.id}`, editingJob.id)}
                className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-slate-800 hover:bg-slate-700 text-xs font-semibold text-emerald-300"
              >
                Apply via WhatsApp <ArrowRight className="w-3.5 h-3.5" />
              </button>
              <button
                type="button"
                onClick={() => handleNavigateApply(`/apply?tab=automation&jobId=${editingJob.id}`, editingJob.id)}
                className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-slate-800 hover:bg-slate-700 text-xs font-semibold text-violet-300"
              >
                Apply via Career / Google Form <ArrowRight className="w-3.5 h-3.5" />
              </button>
            </div>
            <div className="flex gap-2">
              <button
                type="button"
                onClick={closeEditForm}
                className="px-4 py-2 rounded-xl bg-slate-800 hover:bg-slate-700 text-slate-300 text-xs font-semibold"
              >
                Cancel
              </button>
              <button
                type="submit"
                className="inline-flex items-center gap-1.5 px-4 py-2 rounded-xl bg-cyan-600 hover:bg-cyan-500 text-white text-xs font-semibold"
              >
                <Check className="w-3.5 h-3.5" /> Save Changes
              </button>
            </div>
          </div>
        </form>
      )}

      {/* AI Profile Recommendations (shown when user clicks Match Profiles) */}
      {recJob && recommendations.length > 0 && (
        <div className="p-5 rounded-2xl bg-slate-900 border border-violet-800/50 space-y-3">
          <div className="flex items-center justify-between gap-2">
            <div>
              <h4 className="font-semibold text-white text-sm">
                AI Profile Recommendations for {recJob.jobTitle?.trim() || "Job"} (Advisory — You Choose Final Profile)
              </h4>
              {recNote && <p className="text-xs text-slate-400 mt-0.5">{recNote}</p>}
            </div>
            <button
              type="button"
              onClick={() => {
                setRecJob(null);
                setRecommendations([]);
              }}
              className="inline-flex items-center gap-1 text-xs text-slate-400 hover:text-white"
            >
              <X className="w-4 h-4" /> Close
            </button>
          </div>
          <div className="space-y-2.5">
            {recommendations.map((rec) => (
              <div key={rec.profileId} className="p-3.5 rounded-xl bg-slate-950 border border-slate-800 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
                <div className="space-y-1">
                  <div className="flex items-center gap-2">
                    <span className="font-bold text-white text-sm">{rec.profileName}</span>
                    <StatusBadge value={rec.experienceCategory} />
                    <span className="text-xs font-bold text-emerald-400">{rec.matchScore}% Match</span>
                  </div>
                  <p className="text-xs text-slate-300">{rec.explanation}</p>
                  <p className="text-[11px] text-slate-400">
                    Matched: {rec.matchedSkills?.join(", ") || "—"} · Missing: {rec.missingSkills?.join(", ") || "None"}
                  </p>
                </div>
                <button
                  onClick={() => handleNavigateApply(`/apply?tab=email&jobId=${recJob.id}&profileId=${rec.profileId}`, recJob.id)}
                  className="shrink-0 px-3 py-1.5 rounded-lg bg-cyan-600 hover:bg-cyan-500 text-white text-xs font-semibold"
                >
                  Use This Profile
                </button>
              </div>
            ))}
          </div>
        </div>
      )}
    </div>
  );
};
