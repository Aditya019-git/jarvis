import React, { useEffect, useMemo, useState } from "react";
import { Link } from "react-router-dom";
import {
  Wand2,
  FolderGit2,
  Sparkles,
  Plus,
  X,
  Pencil,
  Trash2,
  Eye,
  Code2,
  FileCheck2,
  CheckCircle2,
  AlertTriangle,
  Download,
  ExternalLink,
  RotateCcw,
  Import,
  Check,
  Send,
} from "lucide-react";
import { apiRequest, downloadAuthorizedFile } from "../api/client";
import {
  DocumentVariant,
  JarvisDocument,
  JobRecord,
  ProfessionalProfile,
  UserProjectRecord,
} from "../types";
import { JsonInputPanel } from "../components/JsonInputPanel";
import { StatusBadge } from "../components/StatusBadge";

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

const COMMON_TECH_SKILLS = [
  "Java", "Spring Boot", "Spring Security", "Spring MVC", "Hibernate", "JPA", "Microservices",
  "REST API", "GraphQL", "SQL", "PostgreSQL", "MySQL", "MongoDB", "Redis", "Kafka", "RabbitMQ",
  "React", "React.js", "TypeScript", "JavaScript", "HTML", "CSS", "Tailwind CSS", "Angular", "Next.js", "Node.js",
  "Python", "Django", "FastAPI", "C++", "C#", ".NET", "Go", "Docker", "Kubernetes",
  "AWS", "Azure", "GCP", "CI/CD", "Jenkins", "Git", "GitHub", "Linux", "Maven", "Gradle",
  "JUnit", "Mockito", "Playwright", "Selenium", "Postman", "Swagger", "JWT", "OAuth2",
  "Data Structures", "Algorithms", "OOP", "System Design", "Agile", "Scrum",
];

function extractJdSkillCandidates(skillsCsv: string, jdText: string, jobTitle: string): string[] {
  const seen = new Set<string>();
  const out: string[] = [];
  const add = (raw: string) => {
    const clean = raw.trim();
    if (!clean || clean.length > 40) return;
    const key = clean.toLowerCase();
    if (!seen.has(key)) {
      seen.add(key);
      out.push(clean);
    }
  };

  if (skillsCsv) {
    skillsCsv.split(/[,;\n|]+/).forEach(add);
  }
  const combined = `${jobTitle || ""} ${jdText || ""}`.toLowerCase();
  if (combined.trim()) {
    for (const skill of COMMON_TECH_SKILLS) {
      const escaped = skill.toLowerCase().replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
      const re = new RegExp(`(^|[^a-z0-9])${escaped}($|[^a-z0-9])`, "i");
      if (re.test(combined)) add(skill);
    }
  }
  return out;
}

const EMPTY_PROJECT_FORM = {
  title: "",
  role: "",
  duration: "",
  technologies: "",
  githubUrl: "",
  liveUrl: "",
  detailedDescription: "",
  highlights: "",
};

export const ResumeBuilderPage: React.FC = () => {
  const PAGE_SIZE = 5;
  const [activeTab, setActiveTab] = useState<"builder" | "projects">("builder");

  // Shared loaded records
  const [documents, setDocuments] = useState<JarvisDocument[]>([]);
  const [variants, setVariants] = useState<DocumentVariant[]>([]);
  const [profiles, setProfiles] = useState<ProfessionalProfile[]>([]);
  const [jobs, setJobs] = useState<JobRecord[]>([]);
  const [projects, setProjects] = useState<UserProjectRecord[]>([]);

  // Builder state
  const [resumeDocId, setResumeDocId] = useState("");
  const [profileId, setProfileId] = useState("");
  const [includePortfolio, setIncludePortfolio] = useState(true);
  const [selectedJobId, setSelectedJobId] = useState("");
  const [companyName, setCompanyName] = useState("");
  const [jobTitle, setJobTitle] = useState("");
  const [skillsRequired, setSkillsRequired] = useState("");
  const [jobDescription, setJobDescription] = useState("");
  const [customInstructions, setCustomInstructions] = useState("");

  // Curated projects & skills state
  const [selectedProjectIds, setSelectedProjectIds] = useState<string[]>([]);
  const [curatedSkills, setCuratedSkills] = useState<string[]>([]);
  const [newSkillInput, setNewSkillInput] = useState("");

  // Generation & preview state
  const [generated, setGenerated] = useState<GeneratedResumePayload | null>(null);
  const [editableHtml, setEditableHtml] = useState("");
  const [desiredFilename, setDesiredFilename] = useState("");
  const [saveAlsoInVault, setSaveAlsoInVault] = useState(true);
  const [viewMode, setViewMode] = useState<"preview" | "html">("preview");
  const [lastSavedVariant, setLastSavedVariant] = useState<{ variant: DocumentVariant; downloadPath: string } | null>(null);

  // Projects Bank CRUD state
  const [showProjectForm, setShowProjectForm] = useState(false);
  const [editingProjectId, setEditingProjectId] = useState<string | null>(null);
  const [projectForm, setProjectForm] = useState(EMPTY_PROJECT_FORM);
  const [visibleProjectsCount, setVisibleProjectsCount] = useState(PAGE_SIZE);
  const [visibleVariantsCount, setVisibleVariantsCount] = useState(PAGE_SIZE);

  // UI feedback
  const [generating, setGenerating] = useState(false);
  const [savingPdf, setSavingPdf] = useState(false);
  const [savingProject, setSavingProject] = useState(false);
  const [message, setMessage] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const resumeDocs = useMemo(() => {
    const resumes = documents.filter((d) => d.documentType === "RESUME");
    return resumes.length > 0 ? resumes : documents;
  }, [documents]);

  const tailoredVariants = useMemo(
    () => variants.filter((v) => v.processingStatus === "TAILORED_READY"),
    [variants]
  );

  const jdSkillSuggestions = useMemo(
    () => extractJdSkillCandidates(skillsRequired, jobDescription, jobTitle),
    [skillsRequired, jobDescription, jobTitle]
  );

  const loadAll = async (preserveSelections = false) => {
    const [docs, vars, profs, jobList, projList] = await Promise.all([
      apiRequest<JarvisDocument[]>("/api/documents"),
      apiRequest<DocumentVariant[]>("/api/documents/variants"),
      apiRequest<ProfessionalProfile[]>("/api/profiles?activeOnly=true"),
      apiRequest<JobRecord[]>("/api/jobs"),
      apiRequest<UserProjectRecord[]>("/api/me/projects"),
    ]);
    setDocuments(docs);
    setVariants(vars);
    setProfiles(profs);
    setJobs(jobList);
    setProjects(projList);

    if (!preserveSelections) {
      const firstResume = docs.find((d) => d.documentType === "RESUME") || docs[0];
      if (firstResume) setResumeDocId(firstResume.id);
      const defaultProf = profs.find((p) => p.defaultProfile) || profs[0];
      if (defaultProf) {
        setProfileId(defaultProf.id);
        setIncludePortfolio(Boolean(defaultProf.portfolioUrl));
        setCuratedSkills(defaultProf.skills.map((s) => s.skillName).filter(Boolean));
      }
      if (projList.length > 0) {
        setSelectedProjectIds(projList.slice(0, 3).map((p) => p.id));
      }
    }
  };

  useEffect(() => {
    loadAll(false).catch((e) => setError(e.message));
  }, []);

  const handleSelectProfile = (id: string) => {
    setProfileId(id);
    const prof = profiles.find((p) => p.id === id);
    if (prof) {
      setIncludePortfolio(Boolean(prof.portfolioUrl));
      setCuratedSkills(prof.skills.map((s) => s.skillName).filter(Boolean));
      const linkedResume = documents.find(
        (d) => prof.documentIds?.includes(d.id) && d.documentType === "RESUME"
      );
      if (linkedResume) setResumeDocId(linkedResume.id);
    }
  };

  const handleSelectJob = (id: string) => {
    setSelectedJobId(id);
    const j = jobs.find((x) => x.id === id);
    if (j) {
      setCompanyName(j.companyName || "");
      setJobTitle(j.jobTitle || "");
      setSkillsRequired(j.skillsRequired || "");
      setJobDescription(j.jobDescription || "");
    }
  };

  const toggleProjectSelection = (id: string) => {
    setSelectedProjectIds((prev) =>
      prev.includes(id) ? prev.filter((x) => x !== id) : [...prev, id]
    );
  };

  const hasSkill = (skill: string) =>
    curatedSkills.some((s) => s.toLowerCase() === skill.trim().toLowerCase());

  const addSkill = (raw: string) => {
    const parts = raw.split(/[,;\n]+/).map((s) => s.trim()).filter(Boolean);
    if (parts.length === 0) return;
    setCuratedSkills((prev) => {
      const next = [...prev];
      for (const item of parts) {
        if (!next.some((existing) => existing.toLowerCase() === item.toLowerCase())) {
          next.push(item);
        }
      }
      return next;
    });
  };

  const removeSkill = (skill: string) => {
    setCuratedSkills((prev) => prev.filter((s) => s.toLowerCase() !== skill.toLowerCase()));
  };

  const handleAddSkillSubmit = (e?: React.FormEvent) => {
    if (e) e.preventDefault();
    if (!newSkillInput.trim()) return;
    addSkill(newSkillInput);
    setNewSkillInput("");
  };

  const resetSkillsFromProfile = () => {
    const prof = profiles.find((p) => p.id === profileId);
    if (prof) {
      setCuratedSkills(prof.skills.map((s) => s.skillName).filter(Boolean));
    }
  };

  const handleGenerateResume = async () => {
    if (!resumeDocId) {
      setError("Please select an existing Resume template from your Document Vault first.");
      return;
    }
    setGenerating(true);
    setError(null);
    setMessage(null);
    setLastSavedVariant(null);
    try {
      const res = await apiRequest<GeneratedResumePayload>("/api/resume-builder/generate", {
        method: "POST",
        body: JSON.stringify({
          resumeDocumentId: resumeDocId,
          profileId: profileId || null,
          jobId: selectedJobId || null,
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
      setMessage(
        `Custom resume built (${res.aiProvider}) using your existing template format, ${selectedProjectIds.length} selected project(s), and ${curatedSkills.length} curated skill(s).`
      );
    } catch (err: any) {
      setError(err.message);
    } finally {
      setGenerating(false);
    }
  };

  const handleSavePdf = async (autoDownload = true) => {
    if (!resumeDocId || !editableHtml.trim()) return;
    setSavingPdf(true);
    setError(null);
    setMessage(null);
    try {
      const res = await apiRequest<{ variant: DocumentVariant; downloadPath: string; renderer: string }>(
        "/api/resume-builder/save-pdf",
        {
          method: "POST",
          body: JSON.stringify({
            sourceDocumentId: resumeDocId,
            resumeHtml: editableHtml,
            desiredFilename: desiredFilename || undefined,
            compress: false,
            saveAlsoInVault,
          }),
        }
      );
      setLastSavedVariant({ variant: res.variant, downloadPath: res.downloadPath });
      setMessage(
        `Saved A4 PDF "${res.variant.generatedFilename}" (${(res.variant.sizeBytes / 1024).toFixed(1)} KB, ${res.renderer})${
          saveAlsoInVault ? " and added to Document Vault!" : "."
        }`
      );
      await loadAll(true);
      if (autoDownload) {
        await downloadAuthorizedFile(res.downloadPath, res.variant.generatedFilename);
      }
    } catch (err: any) {
      setError(err.message);
    } finally {
      setSavingPdf(false);
    }
  };

  // === PROJECTS BANK HANDLERS ===
  const openNewProjectForm = () => {
    setEditingProjectId(null);
    setProjectForm(EMPTY_PROJECT_FORM);
    setShowProjectForm(true);
    setActiveTab("projects");
  };

  const openEditProjectForm = (p: UserProjectRecord) => {
    setEditingProjectId(p.id);
    setProjectForm({
      title: p.title || "",
      role: p.role || "",
      duration: p.duration || "",
      technologies: p.technologies || "",
      githubUrl: p.githubUrl || "",
      liveUrl: p.liveUrl || "",
      detailedDescription: p.detailedDescription || "",
      highlights: p.highlights || "",
    });
    setShowProjectForm(true);
  };

  const handleSaveProject = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!projectForm.title.trim()) {
      setError("Project title is required.");
      return;
    }
    setSavingProject(true);
    setError(null);
    setMessage(null);
    try {
      if (editingProjectId) {
        await apiRequest(`/api/me/projects/${editingProjectId}`, {
          method: "PUT",
          body: JSON.stringify(projectForm),
        });
        setMessage(`Project "${projectForm.title}" updated.`);
      } else {
        const created = await apiRequest<UserProjectRecord>("/api/me/projects", {
          method: "POST",
          body: JSON.stringify(projectForm),
        });
        setSelectedProjectIds((prev) => (prev.includes(created.id) ? prev : [...prev, created.id]));
        setMessage(`Project "${created.title}" added and selected for Resume Builder!`);
      }
      setProjectForm(EMPTY_PROJECT_FORM);
      setEditingProjectId(null);
      setShowProjectForm(false);
      await loadAll(true);
    } catch (err: any) {
      setError(err.message);
    } finally {
      setSavingProject(false);
    }
  };

  const handleDeleteProject = async (p: UserProjectRecord) => {
    setError(null);
    try {
      await apiRequest(`/api/me/projects/${p.id}`, { method: "DELETE" });
      setSelectedProjectIds((prev) => prev.filter((id) => id !== p.id));
      setMessage(`Deleted project "${p.title}".`);
      await loadAll(true);
    } catch (err: any) {
      setError(err.message);
    }
  };

  const handleImportFromProfiles = async () => {
    setError(null);
    setMessage(null);
    try {
      const res = await apiRequest<{ imported: number; totalProjects: number }>(
        "/api/me/projects/import-from-profiles",
        { method: "POST" }
      );
      await loadAll(true);
      if (res.imported > 0) {
        setMessage(`Imported ${res.imported} project(s) from your Role Profiles into My Projects Bank!`);
      } else {
        setMessage("All Role Profile projects are already in your Projects Bank (or none found).");
      }
    } catch (err: any) {
      setError(err.message);
    }
  };

  return (
    <div className="space-y-6">
      {/* Header & Tabs */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
        <div>
          <h2 className="text-2xl font-bold text-white flex items-center gap-2">
            <Wand2 className="w-6 h-6 text-violet-400" />
            Resume Builder &amp; Projects Bank
          </h2>
          <p className="text-sm text-slate-400">
            Build JD-tailored resumes using your existing resume template, AI-condensed detailed projects, and an interactive skills editor.
          </p>
        </div>
        <div className="flex items-center gap-2 bg-slate-900 p-1 rounded-xl border border-slate-800 self-start">
          <button
            type="button"
            onClick={() => setActiveTab("builder")}
            className={`inline-flex items-center gap-1.5 px-3.5 py-2 rounded-lg text-xs font-semibold transition ${
              activeTab === "builder"
                ? "bg-gradient-to-r from-violet-600 to-cyan-600 text-white"
                : "text-slate-300 hover:bg-slate-800"
            }`}
          >
            <Wand2 className="w-3.5 h-3.5" /> Build Resume
          </button>
          <button
            type="button"
            onClick={() => setActiveTab("projects")}
            className={`inline-flex items-center gap-1.5 px-3.5 py-2 rounded-lg text-xs font-semibold transition ${
              activeTab === "projects"
                ? "bg-gradient-to-r from-violet-600 to-cyan-600 text-white"
                : "text-slate-300 hover:bg-slate-800"
            }`}
          >
            <FolderGit2 className="w-3.5 h-3.5" /> My Projects ({projects.length})
          </button>
        </div>
      </div>

      {message && (
        <div className="p-3.5 rounded-xl bg-emerald-950/60 border border-emerald-700/60 text-emerald-200 text-sm">
          {message}
        </div>
      )}
      {error && (
        <div className="p-3.5 rounded-xl bg-rose-950/60 border border-rose-700/60 text-rose-200 text-sm">
          {error}
        </div>
      )}

      {/* ==================== TAB 1: BUILD CUSTOM RESUME ==================== */}
      {activeTab === "builder" && (
        <div className="space-y-6">
          {/* Step 1 & Step 2 Grid */}
          <div className="grid grid-cols-1 lg:grid-cols-2 gap-5">
            {/* 1. Existing Resume Template & Profile */}
            <div className="p-5 rounded-2xl bg-slate-900 border border-slate-800 space-y-4">
              <div className="flex items-center justify-between gap-2">
                <h3 className="font-semibold text-white text-sm">1. Existing Resume Template &amp; Profile</h3>
                <span className="text-[11px] px-2 py-0.5 rounded-full bg-cyan-500/15 border border-cyan-500/30 text-cyan-300 font-medium">
                  Format Preserved
                </span>
              </div>

              <div className="space-y-3 text-xs">
                <div>
                  <label className="block text-slate-400 mb-1">Base Resume Template (from Document Vault) *</label>
                  <select
                    value={resumeDocId}
                    onChange={(e) => setResumeDocId(e.target.value)}
                    className="w-full px-3 py-2.5 rounded-xl bg-slate-950 border border-slate-700 text-sm"
                  >
                    <option value="">-- Select Your Existing Resume --</option>
                    {resumeDocs.map((d) => (
                      <option key={d.id} value={d.id}>
                        {d.originalFilename} ({(d.sizeBytes / 1024).toFixed(0)} KB)
                      </option>
                    ))}
                  </select>
                  <p className="text-[11px] text-slate-400 mt-1">
                    Jarvis studies your selected PDF's visual layout &amp; structure and preserves it without touching the original file.
                  </p>
                </div>

                <div>
                  <label className="block text-slate-400 mb-1">Role Profile (pre-loads experience &amp; base skills)</label>
                  <select
                    value={profileId}
                    onChange={(e) => handleSelectProfile(e.target.value)}
                    className="w-full px-3 py-2.5 rounded-xl bg-slate-950 border border-slate-700 text-sm"
                  >
                    <option value="">-- Select Role Profile --</option>
                    {profiles.map((p) => (
                      <option key={p.id} value={p.id}>
                        {p.profileName} ({p.experienceCategory})
                      </option>
                    ))}
                  </select>
                </div>

                <label className="flex items-center gap-2 text-xs text-slate-300 cursor-pointer pt-1">
                  <input
                    type="checkbox"
                    checked={includePortfolio}
                    onChange={(e) => setIncludePortfolio(e.target.checked)}
                  />
                  Include Portfolio URL in resume header
                </label>
              </div>
            </div>

            {/* 2. Target Job / JD */}
            <div className="p-5 rounded-2xl bg-slate-900 border border-slate-800 space-y-3">
              <div className="flex items-center justify-between gap-2">
                <h3 className="font-semibold text-white text-sm">2. Target Job Description (JD)</h3>
                <Link to="/jobs" className="text-xs text-cyan-400 hover:underline">
                  Manage Saved Jobs →
                </Link>
              </div>

              <div className="space-y-2.5 text-xs">
                <select
                  value={selectedJobId}
                  onChange={(e) => handleSelectJob(e.target.value)}
                  className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm"
                >
                  <option value="">-- Optional: Pick from Saved Jobs --</option>
                  {jobs.map((j) => (
                    <option key={j.id} value={j.id}>
                      {(j.jobTitle || "Role") + (j.companyName ? ` @ ${j.companyName}` : "")}
                    </option>
                  ))}
                </select>

                <div className="grid grid-cols-1 sm:grid-cols-2 gap-2">
                  <input
                    placeholder="Target Job Title (e.g. Java Backend Developer)"
                    value={jobTitle}
                    onChange={(e) => setJobTitle(e.target.value)}
                    className="px-3 py-2 rounded-xl bg-slate-950 border border-slate-700"
                  />
                  <input
                    placeholder="Company Name (optional)"
                    value={companyName}
                    onChange={(e) => setCompanyName(e.target.value)}
                    className="px-3 py-2 rounded-xl bg-slate-950 border border-slate-700"
                  />
                </div>

                <input
                  placeholder="Required JD Skills (comma-separated: Java, Spring Boot, Microservices, Docker...)"
                  value={skillsRequired}
                  onChange={(e) => setSkillsRequired(e.target.value)}
                  className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-700"
                />

                <textarea
                  rows={3}
                  placeholder="Paste full Job Description here so AI aligns your projects & skills to the JD..."
                  value={jobDescription}
                  onChange={(e) => setJobDescription(e.target.value)}
                  className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-700"
                />
              </div>
            </div>
          </div>

          {/* 3. Select Projects from Projects Bank */}
          <div className="p-5 rounded-2xl bg-slate-900 border border-slate-800 space-y-4">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div>
                <h3 className="font-semibold text-white text-sm flex items-center gap-2">
                  <FolderGit2 className="w-4 h-4 text-cyan-400" />
                  3. Select Projects to Include ({selectedProjectIds.length} selected)
                </h3>
                <p className="text-xs text-slate-400 mt-0.5">
                  Add detailed project info in <strong>My Projects</strong> — if you write lots of details, Gemini AI automatically condenses them into crisp, JD-aligned bullets.
                </p>
              </div>
              <div className="flex flex-wrap items-center gap-2">
                {projects.length === 0 && (
                  <button
                    type="button"
                    onClick={handleImportFromProfiles}
                    className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-slate-800 hover:bg-slate-700 text-cyan-300 text-xs font-semibold"
                  >
                    <Import className="w-3.5 h-3.5" /> Import from Role Profiles
                  </button>
                )}
                <button
                  type="button"
                  onClick={openNewProjectForm}
                  className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-cyan-600 hover:bg-cyan-500 text-white text-xs font-semibold"
                >
                  <Plus className="w-3.5 h-3.5" /> Add Project
                </button>
              </div>
            </div>

            {projects.length === 0 ? (
              <div className="p-4 rounded-xl bg-slate-950 border border-dashed border-slate-700 text-center text-xs text-slate-400 space-y-1">
                <p>No projects in your Projects Bank yet.</p>
                <p>Click <strong>Add Project</strong> to add detailed project info (or <strong>Import from Role Profiles</strong>). If none are selected, Jarvis uses projects already inside your existing resume/profile.</p>
              </div>
            ) : (
              <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
                {projects.map((p) => {
                  const checked = selectedProjectIds.includes(p.id);
                  return (
                    <div
                      key={p.id}
                      onClick={() => toggleProjectSelection(p.id)}
                      className={`p-3.5 rounded-xl border cursor-pointer transition space-y-1.5 ${
                        checked
                          ? "bg-cyan-950/30 border-cyan-500/60"
                          : "bg-slate-950 border-slate-800 hover:border-slate-700"
                      }`}
                    >
                      <div className="flex items-start justify-between gap-2">
                        <div className="flex items-start gap-2 min-w-0">
                          <input
                            type="checkbox"
                            checked={checked}
                            onChange={() => {}}
                            className="mt-1 shrink-0"
                          />
                          <div className="min-w-0">
                            <p className="text-xs font-bold text-white truncate">{p.title}</p>
                            <p className="text-[11px] text-slate-400 truncate">
                              {[p.role, p.duration].filter(Boolean).join(" · ") || "Project"}
                            </p>
                          </div>
                        </div>
                        <button
                          type="button"
                          onClick={(e) => {
                            e.stopPropagation();
                            openEditProjectForm(p);
                            setActiveTab("projects");
                          }}
                          className="text-[11px] text-cyan-400 hover:underline shrink-0"
                        >
                          Edit
                        </button>
                      </div>
                      {p.technologies && (
                        <p className="text-[11px] text-cyan-300 truncate">{p.technologies}</p>
                      )}
                      {p.detailedDescription && (
                        <p className="text-[11px] text-slate-400 line-clamp-2">
                          {p.detailedDescription}
                        </p>
                      )}
                    </div>
                  );
                })}
              </div>
            )}
          </div>

          {/* 4. Interactive Skills Section Editor */}
          <div className="p-5 rounded-2xl bg-slate-900 border border-slate-800 space-y-4">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div>
                <h3 className="font-semibold text-white text-sm">
                  4. Edit Skills Section ({curatedSkills.length} skills on this resume)
                </h3>
                <p className="text-xs text-slate-400 mt-0.5">
                  Add JD-related skills you know or click <strong>×</strong> to remove unrelated skills — Jarvis will use this exact curated list.
                </p>
              </div>
              <div className="flex items-center gap-2">
                {profileId && (
                  <button
                    type="button"
                    onClick={resetSkillsFromProfile}
                    className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-slate-300 text-xs"
                  >
                    <RotateCcw className="w-3.5 h-3.5" /> Reset from Profile
                  </button>
                )}
                {curatedSkills.length > 0 && (
                  <button
                    type="button"
                    onClick={() => setCuratedSkills([])}
                    className="px-2.5 py-1.5 rounded-lg bg-slate-800 hover:bg-rose-950/60 text-slate-400 hover:text-rose-300 text-xs"
                  >
                    Clear All
                  </button>
                )}
              </div>
            </div>

            {/* Active Curated Skill Pills */}
            <div className="flex flex-wrap gap-1.5 p-3 rounded-xl bg-slate-950 border border-slate-800 min-h-[52px]">
              {curatedSkills.length === 0 ? (
                <span className="text-xs text-slate-500">
                  No skills selected yet — add skills below or pick a Role Profile above.
                </span>
              ) : (
                curatedSkills.map((skill) => {
                  const matchesJd = jdSkillSuggestions.some(
                    (js) => js.toLowerCase() === skill.toLowerCase()
                  );
                  return (
                    <span
                      key={skill}
                      className={`inline-flex items-center gap-1.5 px-2.5 py-1 rounded-lg text-xs font-medium border ${
                        matchesJd
                          ? "bg-emerald-950/60 border-emerald-600/60 text-emerald-300"
                          : "bg-slate-900 border-slate-700 text-slate-200"
                      }`}
                    >
                      {matchesJd && <Check className="w-3 h-3 text-emerald-400" />}
                      {skill}
                      <button
                        type="button"
                        onClick={() => removeSkill(skill)}
                        className="text-slate-400 hover:text-rose-400 ml-0.5"
                        title={`Remove ${skill}`}
                      >
                        <X className="w-3.5 h-3.5" />
                      </button>
                    </span>
                  );
                })
              )}
            </div>

            {/* Quick Add Custom Skill */}
            <form onSubmit={handleAddSkillSubmit} className="flex flex-col sm:flex-row gap-2">
              <input
                value={newSkillInput}
                onChange={(e) => setNewSkillInput(e.target.value)}
                placeholder="Add skill(s) separated by commas (e.g. Spring Security, Docker, Redis, Kafka)..."
                className="flex-1 px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-xs"
              />
              <button
                type="submit"
                className="inline-flex items-center justify-center gap-1.5 px-4 py-2 rounded-xl bg-slate-800 hover:bg-slate-700 text-cyan-300 text-xs font-semibold"
              >
                <Plus className="w-3.5 h-3.5" /> Add Skill
              </button>
            </form>

            {/* Auto-Detected JD Skill Suggestions */}
            {jdSkillSuggestions.length > 0 && (
              <div className="space-y-1.5 pt-1">
                <p className="text-[11px] font-semibold text-slate-400">
                  Detected from JD — click to add/remove:
                </p>
                <div className="flex flex-wrap gap-1.5">
                  {jdSkillSuggestions.map((skill) => {
                    const included = hasSkill(skill);
                    return (
                      <button
                        key={skill}
                        type="button"
                        onClick={() => (included ? removeSkill(skill) : addSkill(skill))}
                        className={`inline-flex items-center gap-1 px-2.5 py-1 rounded-full text-[11px] font-semibold border transition ${
                          included
                            ? "bg-emerald-500/20 border-emerald-600/60 text-emerald-300"
                            : "bg-violet-500/15 border-violet-600/50 text-violet-300 hover:bg-violet-500/25"
                        }`}
                      >
                        {included ? <Check className="w-3 h-3" /> : <Plus className="w-3 h-3" />}
                        {skill}
                      </button>
                    );
                  })}
                </div>
              </div>
            )}
          </div>

          {/* 5. Generate Action Bar */}
          <div className="p-4 rounded-2xl bg-slate-900 border border-violet-700/50 flex flex-col sm:flex-row gap-3">
            <input
              value={customInstructions}
              onChange={(e) => setCustomInstructions(e.target.value)}
              placeholder="Optional instructions (e.g. Keep strictly 1 page, highlight Spring Boot & React projects)"
              className="flex-1 px-3.5 py-2.5 rounded-xl bg-slate-950 border border-slate-700 text-xs"
            />
            <button
              type="button"
              disabled={generating || !resumeDocId}
              onClick={handleGenerateResume}
              className="inline-flex items-center justify-center gap-2 px-6 py-2.5 rounded-xl bg-gradient-to-r from-violet-600 to-cyan-600 hover:from-violet-500 hover:to-cyan-500 text-white text-sm font-semibold disabled:opacity-50 whitespace-nowrap"
            >
              <Sparkles className="w-4 h-4" />
              {generating
                ? "Building Resume with AI..."
                : generated
                ? "Regenerate Custom Resume"
                : "Build Custom Resume"}
            </button>
          </div>

          {/* 6. Generated Preview, ATS Analysis & Save PDF */}
          {generated && (
            <div className="p-5 rounded-2xl bg-slate-900 border border-slate-800 space-y-4">
              <div className="flex flex-wrap items-center justify-between gap-3">
                <div className="flex flex-wrap items-center gap-2 text-xs">
                  <span className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg bg-emerald-500/20 border border-emerald-700/50 text-emerald-300 font-bold">
                    <CheckCircle2 className="w-3.5 h-3.5" />
                    ATS Match: {generated.atsMatchScoreBefore}% → {generated.atsMatchScoreAfter}%
                  </span>
                  {generated.originalLayoutReferenced && (
                    <span className="px-2.5 py-1 rounded-lg bg-cyan-500/20 border border-cyan-500/40 text-cyan-300 font-semibold">
                      Original Template Format Preserved
                    </span>
                  )}
                  <span className="text-[11px] text-slate-400">Engine: {generated.aiProvider}</span>
                </div>

                <div className="flex items-center gap-1.5">
                  <button
                    type="button"
                    onClick={() => setViewMode("preview")}
                    className={`inline-flex items-center gap-1 px-3 py-1.5 rounded-lg text-xs font-semibold border ${
                      viewMode === "preview"
                        ? "bg-cyan-500/20 text-cyan-300 border-cyan-500/40"
                        : "bg-slate-950 text-slate-400 border-slate-700"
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
                        : "bg-slate-950 text-slate-400 border-slate-700"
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
                    <AlertTriangle className="w-3.5 h-3.5" /> Missing JD Skills (click to add to your Skills Editor):
                  </span>
                  {generated.missingJdSkills.map((kw) => (
                    <button
                      key={kw}
                      type="button"
                      onClick={() => addSkill(kw)}
                      className="inline-flex items-center gap-1 px-2 py-0.5 rounded-md bg-amber-950/60 hover:bg-amber-900/60 border border-amber-700/50 text-amber-300 text-[11px]"
                    >
                      <Plus className="w-3 h-3" /> {kw}
                    </button>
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

              {viewMode === "preview" ? (
                <div className="rounded-xl border border-slate-700 bg-slate-200 p-4 flex justify-center">
                  <iframe
                    title="Custom Resume A4 Preview"
                    srcDoc={editableHtml}
                    sandbox=""
                    className="w-full max-w-[794px] h-[620px] bg-white rounded-lg shadow-lg border border-slate-300"
                  />
                </div>
              ) : (
                <textarea
                  rows={20}
                  value={editableHtml}
                  onChange={(e) => setEditableHtml(e.target.value)}
                  className="w-full p-3.5 rounded-xl bg-slate-950 border border-slate-700 text-xs font-mono leading-relaxed"
                />
              )}

              {/* Save PDF Bar */}
              <div className="p-4 rounded-xl bg-slate-950 border border-slate-800 flex flex-col sm:flex-row sm:items-end justify-between gap-3">
                <div className="flex-1 flex flex-col sm:flex-row sm:items-end gap-3">
                  <div className="flex-1">
                    <label className="block text-[11px] text-slate-400 mb-1">Output A4 PDF Filename</label>
                    <input
                      value={desiredFilename}
                      onChange={(e) => setDesiredFilename(e.target.value)}
                      placeholder="Aditya_Pande_Company_Role.pdf"
                      className="w-full px-3 py-2 rounded-lg bg-slate-900 border border-slate-700 text-xs"
                    />
                  </div>
                  <label className="flex items-center gap-1.5 text-xs text-slate-300 pb-2 whitespace-nowrap cursor-pointer">
                    <input
                      type="checkbox"
                      checked={saveAlsoInVault}
                      onChange={(e) => setSaveAlsoInVault(e.target.checked)}
                    />
                    Also save to Document Vault
                  </label>
                </div>
                <div className="flex flex-wrap items-center gap-2">
                  <button
                    type="button"
                    disabled={savingPdf}
                    onClick={() => handleSavePdf(true)}
                    className="inline-flex items-center gap-1.5 px-5 py-2.5 rounded-xl bg-emerald-600 hover:bg-emerald-500 text-white text-xs font-semibold disabled:opacity-50"
                  >
                    <FileCheck2 className="w-4 h-4" />
                    {savingPdf ? "Rendering A4 PDF..." : "Save & Download A4 PDF"}
                  </button>
                  {lastSavedVariant && (
                    <Link
                      to={selectedJobId ? `/apply?jobId=${selectedJobId}` : "/apply"}
                      className="inline-flex items-center gap-1.5 px-4 py-2.5 rounded-xl bg-cyan-600 hover:bg-cyan-500 text-white text-xs font-semibold"
                    >
                      <Send className="w-3.5 h-3.5" /> Use in Apply Studio
                    </Link>
                  )}
                </div>
              </div>
            </div>
          )}

          {/* Previously Built Custom Resumes */}
          {tailoredVariants.length > 0 && (
            <div className="p-5 rounded-2xl bg-slate-900 border border-slate-800 space-y-3">
              <h3 className="font-semibold text-white text-sm">
                Recently Built Custom Resumes ({tailoredVariants.length})
              </h3>
              <div className="divide-y divide-slate-800">
                {tailoredVariants.slice(0, visibleVariantsCount).map((v) => (
                  <div key={v.id} className="py-3 flex flex-wrap items-center justify-between gap-2 text-xs">
                    <div className="space-y-0.5">
                      <div className="flex flex-wrap items-center gap-2">
                        <p className="font-semibold text-white">{v.generatedFilename}</p>
                        <StatusBadge value={v.processingStatus} />
                      </div>
                      <p className="text-slate-400">
                        {(v.sizeBytes / 1024).toFixed(1)} KB · {new Date(v.createdAt).toLocaleString()}
                      </p>
                    </div>
                    <button
                      type="button"
                      onClick={() =>
                        downloadAuthorizedFile(`/api/documents/variants/${v.id}/download`, v.generatedFilename)
                      }
                      className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-cyan-300 font-semibold"
                    >
                      <Download className="w-3.5 h-3.5" /> Download PDF
                    </button>
                  </div>
                ))}
              </div>
              {tailoredVariants.length > PAGE_SIZE && (
                <div className="pt-2 flex items-center justify-between text-xs text-slate-400">
                  <span>
                    Showing {Math.min(visibleVariantsCount, tailoredVariants.length)} of {tailoredVariants.length}
                  </span>
                  {visibleVariantsCount < tailoredVariants.length ? (
                    <button
                      type="button"
                      onClick={() => setVisibleVariantsCount((c) => c + PAGE_SIZE)}
                      className="px-3 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-cyan-300 font-semibold"
                    >
                      Load More
                    </button>
                  ) : (
                    <button
                      type="button"
                      onClick={() => setVisibleVariantsCount(PAGE_SIZE)}
                      className="px-3 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-slate-300 font-semibold"
                    >
                      Show Less
                    </button>
                  )}
                </div>
              )}
            </div>
          )}
        </div>
      )}

      {/* ==================== TAB 2: MY PROJECTS BANK ==================== */}
      {activeTab === "projects" && (
        <div className="space-y-5">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div>
              <h3 className="font-semibold text-white text-base">My Projects Bank</h3>
              <p className="text-xs text-slate-400">
                Store full details of every project you built. When generating a resume, Jarvis AI automatically selects &amp; condenses your details to match each JD.
              </p>
            </div>
            <div className="flex flex-wrap items-center gap-2">
              <button
                type="button"
                onClick={handleImportFromProfiles}
                className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl bg-slate-800 hover:bg-slate-700 text-cyan-300 text-xs font-semibold"
              >
                <Import className="w-3.5 h-3.5" /> Import from Role Profiles
              </button>
              <JsonInputPanel
                title="Add Project(s) via JSON"
                buttonLabel="Projects JSON Input"
                applyLabel="Save Project(s)"
                sampleJson={[
                  {
                    title: "Jarvis — AI Job Application & Workflow Platform",
                    role: "Full-Stack Java Developer",
                    duration: "2025 – Present",
                    technologies: "Java 21, Spring Boot 3.4, React 19, TypeScript, PostgreSQL, Flyway, Gemini AI, Playwright, Docker",
                    githubUrl: "https://github.com/Aditya019-git/jarvis",
                    liveUrl: "https://jarvis-ten-eosin.vercel.app",
                    detailedDescription:
                      "Designed and engineered a multi-user AI job application platform with JWT/RBAC isolation, AES-256-GCM credential encryption, non-blocking async SMTP email dispatch, IMAPS employer reply classification, multimodal JD-tailored resume PDF generation, and Playwright career form automation.",
                    highlights: "Reduced per-application turnaround time by 80%; deployed live on Render + Vercel + Neon PostgreSQL.",
                  },
                ]}
                onApply={async (parsed) => {
                  const items = Array.isArray(parsed) ? parsed : [parsed];
                  for (const item of items) {
                    const created = await apiRequest<UserProjectRecord>("/api/me/projects", {
                      method: "POST",
                      body: JSON.stringify(item),
                    });
                    setSelectedProjectIds((prev) => (prev.includes(created.id) ? prev : [...prev, created.id]));
                  }
                  setMessage(`Added ${items.length} project(s) via JSON!`);
                  await loadAll(true);
                }}
              />
              <button
                type="button"
                onClick={() => {
                  setEditingProjectId(null);
                  setProjectForm(EMPTY_PROJECT_FORM);
                  setShowProjectForm(!showProjectForm);
                }}
                className="inline-flex items-center gap-1.5 px-4 py-2 rounded-xl bg-cyan-600 hover:bg-cyan-500 text-white text-xs font-semibold"
              >
                <Plus className="w-4 h-4" /> {showProjectForm && !editingProjectId ? "Close Form" : "Add Project"}
              </button>
            </div>
          </div>

          {/* Add / Edit Project Form */}
          {showProjectForm && (
            <form
              onSubmit={handleSaveProject}
              className="p-5 rounded-2xl bg-slate-900 border border-cyan-700/60 space-y-4 text-xs"
            >
              <div className="flex items-center justify-between">
                <h4 className="font-bold text-white text-sm">
                  {editingProjectId ? "Edit Project Details" : "Add New Project to Projects Bank"}
                </h4>
                <button
                  type="button"
                  onClick={() => {
                    setShowProjectForm(false);
                    setEditingProjectId(null);
                  }}
                  className="text-slate-400 hover:text-white"
                >
                  <X className="w-4 h-4" />
                </button>
              </div>

              <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
                <div className="sm:col-span-1">
                  <label className="block text-slate-400 mb-1">Project Title *</label>
                  <input
                    required
                    value={projectForm.title}
                    onChange={(e) => setProjectForm({ ...projectForm, title: e.target.value })}
                    placeholder="e.g. Jarvis AI Job Apply Platform"
                    className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-700"
                  />
                </div>
                <div>
                  <label className="block text-slate-400 mb-1">Your Role</label>
                  <input
                    value={projectForm.role}
                    onChange={(e) => setProjectForm({ ...projectForm, role: e.target.value })}
                    placeholder="e.g. Full-Stack Java Developer"
                    className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-700"
                  />
                </div>
                <div>
                  <label className="block text-slate-400 mb-1">Duration / Timeline</label>
                  <input
                    value={projectForm.duration}
                    onChange={(e) => setProjectForm({ ...projectForm, duration: e.target.value })}
                    placeholder="e.g. Jan 2025 – Present"
                    className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-700"
                  />
                </div>

                <div className="sm:col-span-3">
                  <label className="block text-slate-400 mb-1">Technologies / Tech Stack (comma-separated)</label>
                  <input
                    value={projectForm.technologies}
                    onChange={(e) => setProjectForm({ ...projectForm, technologies: e.target.value })}
                    placeholder="Java 21, Spring Boot, React, PostgreSQL, Docker, JWT, REST APIs..."
                    className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-700"
                  />
                </div>

                <div className="sm:col-span-1">
                  <label className="block text-slate-400 mb-1">GitHub URL (optional)</label>
                  <input
                    value={projectForm.githubUrl}
                    onChange={(e) => setProjectForm({ ...projectForm, githubUrl: e.target.value })}
                    placeholder="https://github.com/..."
                    className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-700"
                  />
                </div>
                <div className="sm:col-span-2">
                  <label className="block text-slate-400 mb-1">Live Demo / Deployed URL (optional)</label>
                  <input
                    value={projectForm.liveUrl}
                    onChange={(e) => setProjectForm({ ...projectForm, liveUrl: e.target.value })}
                    placeholder="https://..."
                    className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-700"
                  />
                </div>

                <div className="sm:col-span-3">
                  <label className="block text-slate-400 mb-1">
                    Detailed Project Information (write as much detail as you want — AI will make it concise &amp; JD-aligned!)
                  </label>
                  <textarea
                    rows={6}
                    value={projectForm.detailedDescription}
                    onChange={(e) => setProjectForm({ ...projectForm, detailedDescription: e.target.value })}
                    placeholder="Describe the problem solved, architecture, backend/frontend modules, security, database design, integrations, challenges solved, etc. You can paste detailed notes here — Resume Builder AI automatically condenses them into 2–4 crisp resume bullets tailored to each JD!"
                    className="w-full px-3 py-2.5 rounded-xl bg-slate-950 border border-slate-700"
                  />
                </div>

                <div className="sm:col-span-3">
                  <label className="block text-slate-400 mb-1">Key Metrics / Achievements / Highlights (optional)</label>
                  <textarea
                    rows={2}
                    value={projectForm.highlights}
                    onChange={(e) => setProjectForm({ ...projectForm, highlights: e.target.value })}
                    placeholder="e.g. Handled 100+ job applications, reduced email wait time from 20s to <100ms via async thread pool..."
                    className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-700"
                  />
                </div>
              </div>

              <div className="flex justify-end gap-2">
                <button
                  type="button"
                  onClick={() => {
                    setShowProjectForm(false);
                    setEditingProjectId(null);
                  }}
                  className="px-4 py-2 rounded-xl bg-slate-800 hover:bg-slate-700 text-slate-300 font-semibold"
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  disabled={savingProject}
                  className="px-5 py-2 rounded-xl bg-emerald-600 hover:bg-emerald-500 text-white font-semibold disabled:opacity-50"
                >
                  {savingProject ? "Saving..." : editingProjectId ? "Update Project" : "Save Project"}
                </button>
              </div>
            </form>
          )}

          {/* Projects List */}
          <div className="space-y-3">
            {projects.length === 0 ? (
              <div className="p-8 rounded-2xl bg-slate-900 border border-slate-800 text-center space-y-2 text-xs text-slate-400">
                <p className="text-sm font-semibold text-white">Your Projects Bank is empty</p>
                <p>
                  Add your projects here with full details — then select them in <strong>Build Resume</strong> so Gemini AI condenses them to match every JD.
                </p>
              </div>
            ) : (
              projects.slice(0, visibleProjectsCount).map((p) => {
                const isSelected = selectedProjectIds.includes(p.id);
                return (
                  <div
                    key={p.id}
                    className="p-5 rounded-2xl bg-slate-900 border border-slate-800 space-y-2.5"
                  >
                    <div className="flex flex-wrap items-start justify-between gap-2">
                      <div>
                        <div className="flex flex-wrap items-center gap-2">
                          <h4 className="font-bold text-white text-sm">{p.title}</h4>
                          {isSelected && (
                            <span className="px-2 py-0.5 rounded-full bg-cyan-500/20 border border-cyan-500/40 text-cyan-300 text-[10px] font-semibold">
                              Selected for Resume
                            </span>
                          )}
                        </div>
                        <p className="text-xs text-slate-400 mt-0.5">
                          {[p.role, p.duration].filter(Boolean).join(" · ")}
                        </p>
                      </div>
                      <div className="flex flex-wrap items-center gap-1.5 text-xs">
                        <button
                          type="button"
                          onClick={() => toggleProjectSelection(p.id)}
                          className={`px-2.5 py-1.5 rounded-lg font-semibold border ${
                            isSelected
                              ? "bg-cyan-500/20 border-cyan-500/40 text-cyan-300"
                              : "bg-slate-800 border-slate-700 text-slate-300"
                          }`}
                        >
                          {isSelected ? "Included ✓" : "+ Include in Resume"}
                        </button>
                        <button
                          type="button"
                          onClick={() => openEditProjectForm(p)}
                          className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-slate-200"
                        >
                          <Pencil className="w-3.5 h-3.5" /> Edit
                        </button>
                        <button
                          type="button"
                          onClick={() => handleDeleteProject(p)}
                          className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg bg-slate-800 hover:bg-rose-950/60 text-rose-300"
                        >
                          <Trash2 className="w-3.5 h-3.5" />
                        </button>
                      </div>
                    </div>

                    {p.technologies && (
                      <div className="flex flex-wrap gap-1.5">
                        {p.technologies.split(",").map((t) => t.trim()).filter(Boolean).map((tech) => (
                          <span
                            key={tech}
                            className="px-2 py-0.5 rounded-md bg-slate-950 border border-slate-800 text-cyan-300 text-[11px]"
                          >
                            {tech}
                          </span>
                        ))}
                      </div>
                    )}

                    {p.detailedDescription && (
                      <p className="text-xs text-slate-300 whitespace-pre-wrap leading-relaxed">
                        {p.detailedDescription}
                      </p>
                    )}

                    {p.highlights && (
                      <p className="text-xs text-emerald-300">
                        <strong>Highlights:</strong> {p.highlights}
                      </p>
                    )}

                    {(p.githubUrl || p.liveUrl) && (
                      <div className="flex flex-wrap gap-3 text-xs pt-1">
                        {p.githubUrl && (
                          <a
                            href={p.githubUrl}
                            target="_blank"
                            rel="noreferrer"
                            className="inline-flex items-center gap-1 text-cyan-400 hover:underline"
                          >
                            GitHub <ExternalLink className="w-3 h-3" />
                          </a>
                        )}
                        {p.liveUrl && (
                          <a
                            href={p.liveUrl}
                            target="_blank"
                            rel="noreferrer"
                            className="inline-flex items-center gap-1 text-emerald-400 hover:underline"
                          >
                            Live Demo <ExternalLink className="w-3 h-3" />
                          </a>
                        )}
                      </div>
                    )}
                  </div>
                );
              })
            )}

            {projects.length > PAGE_SIZE && (
              <div className="pt-1 flex items-center justify-between text-xs text-slate-400">
                <span>
                  Showing {Math.min(visibleProjectsCount, projects.length)} of {projects.length} projects
                </span>
                {visibleProjectsCount < projects.length ? (
                  <button
                    type="button"
                    onClick={() => setVisibleProjectsCount((c) => c + PAGE_SIZE)}
                    className="px-3.5 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-cyan-300 font-semibold"
                  >
                    Load More
                  </button>
                ) : (
                  <button
                    type="button"
                    onClick={() => setVisibleProjectsCount(PAGE_SIZE)}
                    className="px-3.5 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-slate-300 font-semibold"
                  >
                    Show Less
                  </button>
                )}
              </div>
            )}
          </div>
        </div>
      )}
    </div>
  );
};
