import React, { useEffect, useState } from "react";
import {
  X,
  Sparkles,
  FileCheck2,
  Eye,
  Code2,
  CheckCircle2,
  AlertTriangle,
  Wand2,
  Plus,
  FolderGit2,
} from "lucide-react";
import { apiRequest } from "../api/client";
import { DocumentVariant, JarvisDocument, JobRecord, ProfessionalProfile, UserProjectRecord } from "../types";

interface ResumeBuilderModalProps {
  isOpen: boolean;
  onClose: () => void;
  resumeDoc: JarvisDocument | null;
  selectedJob: JobRecord | null;
  profileId: string;
  includePortfolio: boolean;
  onSaved: (variant: DocumentVariant, downloadPath: string) => void;
}

interface GeneratedResumePayload {
  sourceDocumentId: string;
  sourceFilename: string;
  suggestedFilename: string;
  resumeHtml: string;
  atsMatchScoreBefore: number;
  atsMatchScoreAfter: number;
  addedKeywords: string[];
  missingJdSkills: string[];
  tailoringSummary: string[];
  originalLayoutReferenced: boolean;
  aiProvider: string;
  aiModel: string;
}

export const ResumeBuilderModal: React.FC<ResumeBuilderModalProps> = ({
  isOpen,
  onClose,
  resumeDoc,
  selectedJob,
  profileId,
  includePortfolio,
  onSaved,
}) => {
  const [companyName, setCompanyName] = useState("");
  const [jobTitle, setJobTitle] = useState("");
  const [skillsRequired, setSkillsRequired] = useState("");
  const [jobDescription, setJobDescription] = useState("");
  const [customInstructions, setCustomInstructions] = useState("");
  const [showJdInputs, setShowJdInputs] = useState(false);
  const [showProjectsSkills, setShowProjectsSkills] = useState(false);
  const [projects, setProjects] = useState<UserProjectRecord[]>([]);
  const [selectedProjectIds, setSelectedProjectIds] = useState<string[]>([]);
  const [curatedSkills, setCuratedSkills] = useState<string[]>([]);
  const [newSkillText, setNewSkillText] = useState("");

  const [generated, setGenerated] = useState<GeneratedResumePayload | null>(null);
  const [editableHtml, setEditableHtml] = useState("");
  const [desiredFilename, setDesiredFilename] = useState("");
  const [saveAlsoInVault, setSaveAlsoInVault] = useState(false);
  const [viewMode, setViewMode] = useState<"preview" | "html">("preview");

  const [generating, setGenerating] = useState(false);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!isOpen) return;
    setError(null);
    if (selectedJob) {
      setCompanyName(selectedJob.companyName || "");
      setJobTitle(selectedJob.jobTitle || "");
      setSkillsRequired(selectedJob.skillsRequired || "");
      setJobDescription(selectedJob.jobDescription || "");
      setShowJdInputs(!selectedJob.jobDescription && !selectedJob.skillsRequired);
    } else {
      setShowJdInputs(true);
    }
    apiRequest<UserProjectRecord[]>("/api/me/projects")
      .then((list) => {
        setProjects(list);
        if (list.length > 0) setSelectedProjectIds(list.slice(0, 3).map((p) => p.id));
      })
      .catch(() => {});
    if (profileId) {
      apiRequest<ProfessionalProfile>(`/api/profiles/${profileId}`)
        .then((prof) => setCuratedSkills(prof.skills.map((s) => s.skillName).filter(Boolean)))
        .catch(() => {});
    }
  }, [isOpen, selectedJob, profileId]);

  if (!isOpen) return null;

  const handleGenerate = async () => {
    if (!resumeDoc) {
      setError("Please select a reference Resume first.");
      return;
    }
    if (!jobDescription.trim() && !skillsRequired.trim() && !customInstructions.trim()) {
      setError("Please select a Target Job or paste the Job Description / Required Skills below.");
      setShowJdInputs(true);
      return;
    }
    setGenerating(true);
    setError(null);
    try {
      const res = await apiRequest<GeneratedResumePayload>("/api/resume-builder/generate", {
        method: "POST",
        body: JSON.stringify({
          resumeDocumentId: resumeDoc.id,
          profileId: profileId || null,
          jobId: selectedJob?.id || null,
          companyName: companyName || null,
          jobTitle: jobTitle || null,
          skillsRequired: skillsRequired || null,
          jobDescription: jobDescription || null,
          customInstructions: customInstructions || null,
          includePortfolio,
          projectIds: selectedProjectIds,
          selectedSkills: curatedSkills,
        }),
      });
      setGenerated(res);
      setEditableHtml(res.resumeHtml);
      setDesiredFilename(res.suggestedFilename);
      setViewMode("preview");
    } catch (err: any) {
      setError(err.message);
    } finally {
      setGenerating(false);
    }
  };

  const handleSavePdf = async () => {
    if (!resumeDoc || !editableHtml.trim()) return;
    setSaving(true);
    setError(null);
    try {
      const res = await apiRequest<{ variant: DocumentVariant; downloadPath: string; renderer: string }>(
        "/api/resume-builder/save-pdf",
        {
          method: "POST",
          body: JSON.stringify({
            sourceDocumentId: resumeDoc.id,
            resumeHtml: editableHtml,
            desiredFilename: desiredFilename || undefined,
            compress: false,
            saveAlsoInVault,
          }),
        }
      );
      onSaved(res.variant, res.downloadPath);
      onClose();
    } catch (err: any) {
      setError(err.message);
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 bg-black/70 backdrop-blur-sm flex items-center justify-center p-3 sm:p-5">
      <div className="w-full max-w-5xl max-h-[92vh] rounded-2xl bg-slate-900 border border-slate-700 shadow-2xl flex flex-col overflow-hidden">
        {/* Header */}
        <div className="px-5 py-4 border-b border-slate-800 flex items-center justify-between gap-3">
          <div className="flex items-center gap-2.5 min-w-0">
            <div className="w-9 h-9 rounded-xl bg-gradient-to-br from-violet-500 to-cyan-500 flex items-center justify-center shrink-0">
              <Wand2 className="w-5 h-5 text-white" />
            </div>
            <div className="min-w-0">
              <h3 className="font-bold text-white text-base truncate">
                Custom JD Resume Builder
              </h3>
              <p className="text-xs text-slate-400 truncate">
                Reference format: <strong className="text-cyan-300">{resumeDoc?.originalFilename || "No resume selected"}</strong> · Original file stays untouched
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="p-2 rounded-xl text-slate-400 hover:bg-slate-800 hover:text-white"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        {/* Scrollable Content */}
        <div className="flex-1 overflow-y-auto p-5 space-y-4">
          {error && (
            <div className="p-3 rounded-xl bg-rose-950/60 border border-rose-700/60 text-rose-200 text-xs">
              {error}
            </div>
          )}

          {/* Target JD & Custom Instructions Controls */}
          <div className="p-4 rounded-xl bg-slate-950 border border-slate-800 space-y-3">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div className="text-xs text-slate-300">
                Target Role:{" "}
                <strong className="text-white">
                  {jobTitle || "Custom Role"}
                  {companyName ? ` @ ${companyName}` : ""}
                </strong>
              </div>
              <div className="flex items-center gap-3">
                <button
                  type="button"
                  onClick={() => setShowProjectsSkills(!showProjectsSkills)}
                  className="text-xs text-violet-300 hover:underline font-medium"
                >
                  {showProjectsSkills
                    ? "Hide Projects & Skills"
                    : `Projects (${selectedProjectIds.length}) & Skills (${curatedSkills.length})`}
                </button>
                <button
                  type="button"
                  onClick={() => setShowJdInputs(!showJdInputs)}
                  className="text-xs text-cyan-400 hover:underline font-medium"
                >
                  {showJdInputs ? "Hide JD Details" : "Edit / Paste JD Details"}
                </button>
              </div>
            </div>

            {showProjectsSkills && (
              <div className="p-3 rounded-xl bg-slate-900 border border-slate-800 space-y-3 text-xs">
                {projects.length > 0 && (
                  <div className="space-y-1.5">
                    <p className="text-[11px] font-semibold text-slate-300 flex items-center gap-1">
                      <FolderGit2 className="w-3.5 h-3.5 text-cyan-400" /> Include Projects from Projects Bank (AI auto-condenses for JD):
                    </p>
                    <div className="flex flex-wrap gap-1.5">
                      {projects.map((p) => {
                        const sel = selectedProjectIds.includes(p.id);
                        return (
                          <button
                            key={p.id}
                            type="button"
                            onClick={() =>
                              setSelectedProjectIds((prev) =>
                                prev.includes(p.id) ? prev.filter((x) => x !== p.id) : [...prev, p.id]
                              )
                            }
                            className={`px-2.5 py-1 rounded-lg border text-[11px] font-medium ${
                              sel
                                ? "bg-cyan-500/20 border-cyan-500/50 text-cyan-200"
                                : "bg-slate-950 border-slate-700 text-slate-400"
                            }`}
                          >
                            {sel ? "✓ " : "+ "}
                            {p.title}
                          </button>
                        );
                      })}
                    </div>
                  </div>
                )}

                <div className="space-y-1.5">
                  <p className="text-[11px] font-semibold text-slate-300">Edit Skills (click × to remove or add JD skills):</p>
                  <div className="flex flex-wrap gap-1">
                    {curatedSkills.map((sk) => (
                      <span
                        key={sk}
                        className="inline-flex items-center gap-1 px-2 py-0.5 rounded-md bg-slate-950 border border-slate-700 text-slate-200 text-[11px]"
                      >
                        {sk}
                        <button
                          type="button"
                          onClick={() => setCuratedSkills((prev) => prev.filter((x) => x !== sk))}
                          className="text-slate-400 hover:text-rose-400"
                        >
                          <X className="w-3 h-3" />
                        </button>
                      </span>
                    ))}
                  </div>
                  <div className="flex gap-1.5">
                    <input
                      value={newSkillText}
                      onChange={(e) => setNewSkillText(e.target.value)}
                      onKeyDown={(e) => {
                        if (e.key === "Enter") {
                          e.preventDefault();
                          const parts = newSkillText.split(",").map((s) => s.trim()).filter(Boolean);
                          if (parts.length > 0) {
                            setCuratedSkills((prev) => [
                              ...prev,
                              ...parts.filter((p) => !prev.some((x) => x.toLowerCase() === p.toLowerCase())),
                            ]);
                            setNewSkillText("");
                          }
                        }
                      }}
                      placeholder="Add JD skill(s) (comma-separated) and press Enter"
                      className="flex-1 px-2.5 py-1.5 rounded-lg bg-slate-950 border border-slate-700 text-[11px]"
                    />
                    <button
                      type="button"
                      onClick={() => {
                        const parts = newSkillText.split(",").map((s) => s.trim()).filter(Boolean);
                        if (parts.length > 0) {
                          setCuratedSkills((prev) => [
                            ...prev,
                            ...parts.filter((p) => !prev.some((x) => x.toLowerCase() === p.toLowerCase())),
                          ]);
                          setNewSkillText("");
                        }
                      }}
                      className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-cyan-300 text-[11px] font-semibold"
                    >
                      <Plus className="w-3 h-3" /> Add
                    </button>
                  </div>
                </div>
              </div>
            )}

            {showJdInputs && (
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5 text-xs pt-1">
                <input
                  placeholder="Target Job Title (e.g. Java Spring Boot Developer)"
                  value={jobTitle}
                  onChange={(e) => setJobTitle(e.target.value)}
                  className="px-3 py-2 rounded-lg bg-slate-900 border border-slate-700"
                />
                <input
                  placeholder="Company Name (optional)"
                  value={companyName}
                  onChange={(e) => setCompanyName(e.target.value)}
                  className="px-3 py-2 rounded-lg bg-slate-900 border border-slate-700"
                />
                <input
                  placeholder="Required JD Skills (comma-separated: Java, Spring Boot, Docker...)"
                  value={skillsRequired}
                  onChange={(e) => setSkillsRequired(e.target.value)}
                  className="sm:col-span-2 px-3 py-2 rounded-lg bg-slate-900 border border-slate-700"
                />
                <textarea
                  rows={4}
                  placeholder="Paste the Job Description here so Jarvis can tailor your resume format & bullets to match..."
                  value={jobDescription}
                  onChange={(e) => setJobDescription(e.target.value)}
                  className="sm:col-span-2 px-3 py-2 rounded-lg bg-slate-900 border border-slate-700"
                />
              </div>
            )}

            <div className="flex flex-col sm:flex-row gap-2.5">
              <input
                value={customInstructions}
                onChange={(e) => setCustomInstructions(e.target.value)}
                placeholder="Optional instructions (e.g. Keep strictly 1 page, highlight Spring Boot Microservices & SQL)"
                className="flex-1 px-3 py-2 rounded-xl bg-slate-900 border border-slate-700 text-xs"
              />
              <button
                type="button"
                onClick={handleGenerate}
                disabled={generating || !resumeDoc}
                className="inline-flex items-center justify-center gap-2 px-5 py-2 rounded-xl bg-gradient-to-r from-violet-600 to-cyan-600 text-white text-xs font-semibold disabled:opacity-50 whitespace-nowrap"
              >
                <Sparkles className="w-4 h-4" />
                {generating
                  ? "Building Custom Resume..."
                  : generated
                  ? "Regenerate Custom Resume"
                  : "Build Custom Resume"}
              </button>
            </div>
          </div>

          {/* Generated Result: ATS Diff + Live A4 Preview / HTML Editor */}
          {generated && (
            <div className="space-y-4">
              {/* ATS Score & Keyword Summary */}
              <div className="p-4 rounded-xl bg-slate-950 border border-slate-800 space-y-3">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div className="flex flex-wrap items-center gap-2 text-xs">
                    <span className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg bg-emerald-500/20 border border-emerald-700/50 text-emerald-300 font-bold">
                      <CheckCircle2 className="w-3.5 h-3.5" />
                      ATS Match: {generated.atsMatchScoreBefore}% → {generated.atsMatchScoreAfter}%
                    </span>
                    {generated.originalLayoutReferenced && (
                      <span className="px-2.5 py-1 rounded-lg bg-cyan-500/20 border border-cyan-500/40 text-cyan-300 font-semibold">
                        Original Visual Format Referenced
                      </span>
                    )}
                    <span className="text-[11px] text-slate-400">
                      Engine: {generated.aiProvider}
                    </span>
                  </div>

                  <div className="flex items-center gap-1.5">
                    <button
                      type="button"
                      onClick={() => setViewMode("preview")}
                      className={`inline-flex items-center gap-1 px-3 py-1.5 rounded-lg text-xs font-semibold border ${
                        viewMode === "preview"
                          ? "bg-cyan-500/20 text-cyan-300 border-cyan-500/40"
                          : "bg-slate-900 text-slate-400 border-slate-700"
                      }`}
                    >
                      <Eye className="w-3.5 h-3.5" /> A4 Preview
                    </button>
                    <button
                      type="button"
                      onClick={() => setViewMode("html")}
                      className={`inline-flex items-center gap-1 px-3 py-1.5 rounded-lg text-xs font-semibold border ${
                        viewMode === "html"
                          ? "bg-cyan-500/20 text-cyan-300 border-cyan-500/40"
                          : "bg-slate-900 text-slate-400 border-slate-700"
                      }`}
                    >
                      <Code2 className="w-3.5 h-3.5" /> Edit HTML
                    </button>
                  </div>
                </div>

                {generated.addedKeywords.length > 0 && (
                  <div className="flex flex-wrap items-center gap-1.5 text-xs">
                    <span className="text-slate-400 font-medium">JD Keywords Highlighted:</span>
                    {generated.addedKeywords.map((kw) => (
                      <span
                        key={kw}
                        className="px-2 py-0.5 rounded-md bg-emerald-950/60 border border-emerald-700/50 text-emerald-300 text-[11px]"
                      >
                        {kw}
                      </span>
                    ))}
                  </div>
                )}

                {generated.missingJdSkills.length > 0 && (
                  <div className="flex flex-wrap items-center gap-1.5 text-xs">
                    <span className="inline-flex items-center gap-1 text-amber-300 font-medium">
                      <AlertTriangle className="w-3.5 h-3.5" /> JD Skills Not In Profile (not fabricated):
                    </span>
                    {generated.missingJdSkills.map((kw) => (
                      <span
                        key={kw}
                        className="px-2 py-0.5 rounded-md bg-amber-950/60 border border-amber-700/50 text-amber-300 text-[11px]"
                      >
                        {kw}
                      </span>
                    ))}
                  </div>
                )}

                {generated.tailoringSummary.length > 0 && (
                  <ul className="list-disc list-inside text-xs text-slate-300 space-y-0.5">
                    {generated.tailoringSummary.map((item, idx) => (
                      <li key={idx}>{item}</li>
                    ))}
                  </ul>
                )}
              </div>

              {/* Live Visual Preview OR HTML Editor */}
              {viewMode === "preview" ? (
                <div className="rounded-xl border border-slate-700 bg-slate-200 p-4 flex justify-center">
                  <iframe
                    title="Custom Resume A4 Preview"
                    srcDoc={editableHtml}
                    sandbox=""
                    className="w-full max-w-[794px] h-[540px] bg-white rounded-lg shadow-lg border border-slate-300"
                  />
                </div>
              ) : (
                <textarea
                  rows={18}
                  value={editableHtml}
                  onChange={(e) => setEditableHtml(e.target.value)}
                  className="w-full p-3.5 rounded-xl bg-slate-950 border border-slate-700 text-xs font-mono leading-relaxed"
                />
              )}
            </div>
          )}
        </div>

        {/* Footer Save Bar */}
        {generated && (
          <div className="px-5 py-4 border-t border-slate-800 bg-slate-950/70 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
            <div className="flex-1 flex flex-col sm:flex-row sm:items-center gap-2.5">
              <div className="flex-1">
                <label className="block text-[11px] text-slate-400 mb-0.5">PDF Output Filename</label>
                <input
                  value={desiredFilename}
                  onChange={(e) => setDesiredFilename(e.target.value)}
                  placeholder="Aditya_Pande_Company_Role.pdf"
                  className="w-full px-3 py-1.5 rounded-lg bg-slate-900 border border-slate-700 text-xs"
                />
              </div>
              <label className="flex items-center gap-1.5 text-xs text-slate-300 sm:mt-4 whitespace-nowrap cursor-pointer">
                <input
                  type="checkbox"
                  checked={saveAlsoInVault}
                  onChange={(e) => setSaveAlsoInVault(e.target.checked)}
                />
                Also save in Document Vault
              </label>
            </div>
            <div className="flex items-center gap-2 shrink-0 sm:mt-3">
              <button
                type="button"
                onClick={onClose}
                className="px-4 py-2 rounded-xl bg-slate-800 hover:bg-slate-700 text-slate-300 text-xs font-semibold"
              >
                Cancel
              </button>
              <button
                type="button"
                disabled={saving}
                onClick={handleSavePdf}
                className="inline-flex items-center gap-2 px-5 py-2 rounded-xl bg-emerald-600 hover:bg-emerald-500 text-white text-xs font-semibold disabled:opacity-50"
              >
                <FileCheck2 className="w-4 h-4" />
                {saving ? "Rendering A4 PDF..." : "Save PDF & Use for This Job"}
              </button>
            </div>
          </div>
        )}
      </div>
    </div>
  );
};
