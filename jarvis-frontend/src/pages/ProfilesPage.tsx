import React, { useEffect, useState } from "react";
import { Plus, Archive, Trash2, Edit3, CheckCircle2, Link2, Briefcase, FolderGit2, Mail, X } from "lucide-react";
import { apiRequest } from "../api/client";
import {
  ConnectedEmailAccount,
  JarvisDocument,
  ProfessionalProfile,
  ProfileExperience,
  ProfileProject,
} from "../types";
import { StatusBadge } from "../components/StatusBadge";
import { JsonInputPanel } from "../components/JsonInputPanel";

const emptyProject = (): ProfileProject => ({
  title: "",
  role: "",
  technologies: "",
  projectUrl: "",
  description: "",
  highlights: "",
});

const emptyExperience = (): ProfileExperience => ({
  recordType: "EMPLOYMENT",
  organization: "",
  designationOrRole: "",
  location: "",
  startDate: "",
  endDate: "",
  currentlyWorking: false,
  technologies: "",
  responsibilities: "",
  projectUrl: "",
});

export const ProfilesPage: React.FC = () => {
  const [profiles, setProfiles] = useState<ProfessionalProfile[]>([]);
  const [documents, setDocuments] = useState<JarvisDocument[]>([]);
  const [emailAccounts, setEmailAccounts] = useState<ConnectedEmailAccount[]>([]);
  const [editingId, setEditingId] = useState<string | null>(null);
  const [showForm, setShowForm] = useState(false);
  const [showSenderManager, setShowSenderManager] = useState(false);
  const [smtpForm, setSmtpForm] = useState({
    emailAddress: "",
    displayName: "",
    smtpHost: "smtp.gmail.com",
    smtpPort: 587,
    smtpPassword: "",
  });
  const [error, setError] = useState<string | null>(null);
  const [message, setMessage] = useState<string | null>(null);

  const [form, setForm] = useState({
    profileName: "",
    roleType: "",
    experienceCategory: "FRESHER" as "FRESHER" | "EXPERIENCED",
    headline: "",
    summary: "",
    responsibilities: "",
    certifications: "",
    preferredLocations: "",
    currentCtc: "",
    expectedSalary: "",
    noticePeriod: "",
    totalExperienceMonths: "",
    workModePreference: "HYBRID",
    contactEmail: "",
    preferredSenderEmailAccountId: "",
    linkedinUrl: "",
    githubUrl: "",
    portfolioUrl: "",
    defaultProfile: false,
    skillsCsv: "",
    projects: [] as ProfileProject[],
    experiences: [] as ProfileExperience[],
    documentIds: [] as string[],
  });

  const load = async () => {
    const [p, d, acc] = await Promise.all([
      apiRequest<ProfessionalProfile[]>("/api/profiles"),
      apiRequest<JarvisDocument[]>("/api/documents"),
      apiRequest<ConnectedEmailAccount[]>("/api/email/accounts"),
    ]);
    setProfiles(p);
    setDocuments(d);
    setEmailAccounts(acc);
  };

  useEffect(() => {
    load().catch((e) => setError(e.message));
  }, []);

  const resetForm = () => {
    setEditingId(null);
    setShowForm(false);
    setForm({
      profileName: "",
      roleType: "",
      experienceCategory: "FRESHER",
      headline: "",
      summary: "",
      responsibilities: "",
      certifications: "",
      preferredLocations: "",
      currentCtc: "",
      expectedSalary: "",
      noticePeriod: "",
      totalExperienceMonths: "",
      workModePreference: "HYBRID",
      contactEmail: "",
      preferredSenderEmailAccountId: "",
      linkedinUrl: "",
      githubUrl: "",
      portfolioUrl: "",
      defaultProfile: false,
      skillsCsv: "",
      projects: [],
      experiences: [],
      documentIds: [],
    });
  };

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setMessage(null);

    const skills = form.skillsCsv
      .split(",")
      .map((s) => s.trim())
      .filter(Boolean)
      .map((skillName) => ({
        skillName,
        proficiency: "INTERMEDIATE",
        yearsOfExperience: form.experienceCategory === "FRESHER" ? 0.5 : 2.0,
      }));

    const cleanedProjects = form.projects.filter((p) => p.title.trim().length > 0);
    const cleanedExperiences = form.experiences
      .filter((ex) => ex.organization.trim().length > 0 && ex.designationOrRole.trim().length > 0)
      .map((ex) => ({
        ...ex,
        startDate: ex.startDate || null,
        endDate: ex.currentlyWorking ? null : ex.endDate || null,
      }));

    const payload = {
      profileName: form.profileName,
      roleType: form.roleType,
      experienceCategory: form.experienceCategory,
      headline: form.headline,
      summary: form.summary,
      responsibilities: form.responsibilities,
      certifications: form.certifications,
      preferredLocations: form.preferredLocations,
      currentCtc: form.currentCtc,
      expectedSalary: form.expectedSalary,
      noticePeriod: form.noticePeriod,
      totalExperienceMonths: form.totalExperienceMonths !== "" ? Number(form.totalExperienceMonths) : null,
      workModePreference: form.workModePreference,
      contactEmail: form.contactEmail,
      preferredSenderEmailAccountId: form.preferredSenderEmailAccountId || null,
      linkedinUrl: form.linkedinUrl,
      githubUrl: form.githubUrl,
      portfolioUrl: form.portfolioUrl,
      defaultProfile: form.defaultProfile,
      skills,
      projects: cleanedProjects,
      experiences: cleanedExperiences,
      documentIds: form.documentIds,
    };

    try {
      if (editingId) {
        await apiRequest(`/api/profiles/${editingId}`, { method: "PUT", body: JSON.stringify(payload) });
        setMessage("Role profile updated with isolated links, projects, and experience.");
      } else {
        await apiRequest("/api/profiles", { method: "POST", body: JSON.stringify(payload) });
        setMessage("Role profile created with isolated links, projects, and experience.");
      }
      resetForm();
      await load();
    } catch (err: any) {
      setError(err.message);
    }
  };

  const startEdit = (p: ProfessionalProfile) => {
    setEditingId(p.id);
    setShowForm(true);
    setForm({
      profileName: p.profileName,
      roleType: p.roleType,
      experienceCategory: p.experienceCategory,
      headline: p.headline || "",
      summary: p.summary || "",
      responsibilities: p.responsibilities || "",
      certifications: p.certifications || "",
      preferredLocations: p.preferredLocations || "",
      currentCtc: p.currentCtc || "",
      expectedSalary: p.expectedSalary || "",
      noticePeriod: p.noticePeriod || "",
      totalExperienceMonths: p.totalExperienceMonths != null ? String(p.totalExperienceMonths) : "",
      workModePreference: p.workModePreference || "HYBRID",
      contactEmail: p.contactEmail || "",
      preferredSenderEmailAccountId: p.preferredSenderEmailAccountId || "",
      linkedinUrl: p.linkedinUrl || "",
      githubUrl: p.githubUrl || "",
      portfolioUrl: p.portfolioUrl || "",
      defaultProfile: p.defaultProfile,
      skillsCsv: p.skills.map((s) => s.skillName).join(", "),
      projects: p.projects ? p.projects.map((pr) => ({ ...pr })) : [],
      experiences: p.experiences ? p.experiences.map((ex) => ({ ...ex })) : [],
      documentIds: p.documentIds || [],
    });
    window.scrollTo({ top: 0, behavior: "smooth" });
  };

  const handleAddSenderEmail = async () => {
    if (!smtpForm.emailAddress.trim() || !smtpForm.smtpPassword.trim()) {
      setError("Please enter both Sender Email and Gmail App Password.");
      return;
    }
    setError(null);
    setMessage(null);
    try {
      const created = await apiRequest<ConnectedEmailAccount>("/api/email/accounts/smtp", {
        method: "POST",
        body: JSON.stringify(smtpForm),
      });
      setSmtpForm({ emailAddress: "", displayName: "", smtpHost: "smtp.gmail.com", smtpPort: 587, smtpPassword: "" });
      setMessage(`Connected sender email ${created.emailAddress} (App Password encrypted with AES-256-GCM).`);
      await load();
      if (showForm) {
        setForm((prev) => ({
          ...prev,
          preferredSenderEmailAccountId: created.id,
          contactEmail: prev.contactEmail || created.emailAddress,
        }));
      }
    } catch (err: any) {
      setError(err.message);
    }
  };

  const toggleDoc = (id: string) => {
    setForm((prev) => ({
      ...prev,
      documentIds: prev.documentIds.includes(id)
        ? prev.documentIds.filter((d) => d !== id)
        : [...prev.documentIds, id],
    }));
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
        <div>
          <h2 className="text-2xl font-bold text-white">Role-Specific Professional Profiles</h2>
          <p className="text-sm text-slate-400">
            Each profile keeps its own separate LinkedIn URL, role email, optional portfolio, projects, experience records, skills, and resumes — zero cross-leakage between Fresher &amp; Experienced variants.
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2 shrink-0">
          <button
            type="button"
            onClick={() => setShowSenderManager(!showSenderManager)}
            className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-slate-800 hover:bg-slate-700 text-xs font-semibold text-emerald-300 border border-slate-700 transition"
          >
            <Mail className="w-4 h-4" /> Sender Emails ({emailAccounts.length})
          </button>
          <JsonInputPanel
            title="Import Role Profile(s) via JSON (Single Object or Array)"
            buttonLabel="Profile JSON Input"
            applyLabel="Import Profile(s) JSON"
          sampleJson={{
            profileName: "Java Developer",
            roleType: "Java Developer",
            experienceCategory: "FRESHER",
            headline: "Java & Spring Boot Backend Developer",
            summary: "Java developer skilled in Spring Boot, REST APIs, and PostgreSQL.",
            contactEmail: "adityapande019@gmail.com",
            linkedinUrl: "https://linkedin.com/in/your-fresher-handle",
            githubUrl: "https://github.com/your-handle",
            portfolioUrl: "",
            totalExperienceMonths: 3,
            skills: ["Java", "Spring Boot", "MySQL", "PostgreSQL", "REST API"],
            experiences: [
              {
                recordType: "INTERNSHIP",
                organization: "Example Tech",
                designationOrRole: "Java Developer Intern",
                startDate: "2025-01-01",
                endDate: "2025-03-31",
                currentlyWorking: false,
                technologies: "Java, Spring Boot",
                responsibilities: "Built REST endpoints and unit tests.",
              },
            ],
            projects: [
              {
                title: "Jarvis AI Job Apply Agent",
                technologies: "Java 21, Spring Boot, React, PostgreSQL",
                description: "Multi-user job application assistant with human-in-the-loop controls.",
              },
            ],
          }}
          onApply={async (parsed) => {
            const items = Array.isArray(parsed) ? parsed : [parsed];
            for (const raw of items) {
              const normalizedSkills = Array.isArray(raw.skills)
                ? raw.skills.map((s: any) =>
                    typeof s === "string" ? { skillName: s, proficiency: "INTERMEDIATE" } : s
                  )
                : [];
              const normalized = {
                profileName: raw.profileName || raw.name || "Untitled Profile",
                roleType: raw.roleType || raw.role || raw.profileName || "Developer",
                experienceCategory: raw.experienceCategory || "FRESHER",
                headline: raw.headline || null,
                summary: raw.summary || null,
                responsibilities: raw.responsibilities || null,
                certifications: raw.certifications || null,
                preferredLocations: raw.preferredLocations || null,
                expectedSalary: raw.expectedSalary || null,
                workModePreference: raw.workModePreference || "HYBRID",
                contactEmail: raw.contactEmail || raw.email || null,
                preferredSenderEmailAccountId: raw.preferredSenderEmailAccountId || null,
                linkedinUrl: raw.linkedinUrl || null,
                githubUrl: raw.githubUrl || null,
                portfolioUrl: raw.portfolioUrl || null,
                currentCtc: raw.currentCtc || null,
                noticePeriod: raw.noticePeriod || null,
                totalExperienceMonths: raw.totalExperienceMonths ?? null,
                defaultProfile: Boolean(raw.defaultProfile),
                skills: normalizedSkills,
                projects: Array.isArray(raw.projects) ? raw.projects : [],
                experiences: Array.isArray(raw.experiences) ? raw.experiences : [],
                documentIds: Array.isArray(raw.documentIds) ? raw.documentIds : [],
              };
              await apiRequest("/api/profiles", { method: "POST", body: JSON.stringify(normalized) });
            }
            setMessage(`Imported ${items.length} role profile(s) from JSON!`);
            await load();
          }}
        />
          <button
            type="button"
            onClick={() => {
              if (showForm && !editingId) {
                setShowForm(false);
              } else {
                setEditingId(null);
                setForm({
                  profileName: "",
                  roleType: "",
                  experienceCategory: "FRESHER",
                  headline: "",
                  summary: "",
                  responsibilities: "",
                  certifications: "",
                  preferredLocations: "",
                  currentCtc: "",
                  expectedSalary: "",
                  noticePeriod: "",
                  totalExperienceMonths: "",
                  workModePreference: "HYBRID",
                  contactEmail: "",
                  preferredSenderEmailAccountId: "",
                  linkedinUrl: "",
                  githubUrl: "",
                  portfolioUrl: "",
                  defaultProfile: false,
                  skillsCsv: "",
                  projects: [],
                  experiences: [],
                  documentIds: [],
                });
                setShowForm(true);
              }
            }}
            className="inline-flex items-center gap-1.5 px-4 py-2 rounded-xl bg-cyan-600 hover:bg-cyan-500 text-white text-xs font-semibold shadow-sm transition"
          >
            <Plus className="w-4 h-4" /> Create New Profile
          </button>
        </div>
      </div>

      {message && <div className="p-3 rounded-xl bg-emerald-950/60 border border-emerald-700/60 text-emerald-200 text-sm">{message}</div>}
      {error && <div className="p-3 rounded-xl bg-rose-950/60 border border-rose-700/60 text-rose-200 text-sm">{error}</div>}

      {/* Sender Email Manager Panel */}
      {showSenderManager && (
        <div className="p-5 rounded-2xl bg-slate-900 border border-emerald-700/50 space-y-4">
          <div className="flex items-center justify-between">
            <div className="flex items-center gap-2">
              <Mail className="w-4 h-4 text-emerald-400" />
              <h3 className="font-semibold text-white text-sm">Connected Sender Email Accounts</h3>
            </div>
            <button type="button" onClick={() => setShowSenderManager(false)} className="p-1 rounded-lg text-slate-400 hover:text-white">
              <X className="w-4 h-4" />
            </button>
          </div>
          <p className="text-xs text-slate-400">
            Add each Gmail account you want to send job applications from (using your 16-character Google App Password). Once added, you can assign a preferred sender to each Role Profile and select it in Apply Studio.
          </p>
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 gap-2.5">
            <input
              type="email"
              placeholder="Sender Gmail *"
              value={smtpForm.emailAddress}
              onChange={(e) => setSmtpForm({ ...smtpForm, emailAddress: e.target.value })}
              className="px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-xs"
            />
            <input
              placeholder="Label (e.g. Fresher / Experienced)"
              value={smtpForm.displayName}
              onChange={(e) => setSmtpForm({ ...smtpForm, displayName: e.target.value })}
              className="px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-xs"
            />
            <input
              placeholder="SMTP Host"
              value={smtpForm.smtpHost}
              onChange={(e) => setSmtpForm({ ...smtpForm, smtpHost: e.target.value })}
              className="px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-xs"
            />
            <input
              type="password"
              placeholder="16-char Gmail App Password *"
              value={smtpForm.smtpPassword}
              onChange={(e) => setSmtpForm({ ...smtpForm, smtpPassword: e.target.value })}
              className="px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-xs"
            />
            <button
              type="button"
              onClick={handleAddSenderEmail}
              className="px-4 py-2 rounded-xl bg-emerald-600 hover:bg-emerald-500 text-white text-xs font-semibold"
            >
              + Connect Sender
            </button>
          </div>
          {emailAccounts.length > 0 && (
            <div className="flex flex-wrap gap-2 pt-2 border-t border-slate-800">
              {emailAccounts.map((acc) => (
                <div key={acc.id} className="inline-flex items-center gap-2 px-3 py-1.5 rounded-xl bg-slate-950 border border-slate-800 text-xs">
                  <span className="font-semibold text-white">{acc.emailAddress}</span>
                  {acc.displayName && acc.displayName !== acc.emailAddress && (
                    <span className="text-slate-400">({acc.displayName})</span>
                  )}
                  <button
                    type="button"
                    onClick={async () => {
                      await apiRequest(`/api/email/accounts/${acc.id}`, { method: "DELETE" });
                      await load();
                    }}
                    className="text-slate-500 hover:text-rose-400"
                    title="Disconnect"
                  >
                    <Trash2 className="w-3.5 h-3.5" />
                  </button>
                </div>
              ))}
            </div>
          )}
        </div>
      )}

      {showForm && (
      <form onSubmit={handleSave} className="p-6 rounded-2xl bg-slate-900 border border-slate-800 space-y-6">
        <div className="flex items-center justify-between">
          <h3 className="font-semibold text-white">{editingId ? "Edit Role Profile" : "Create New Role Profile"}</h3>
          <button type="button" onClick={resetForm} className="inline-flex items-center gap-1 text-xs text-slate-400 hover:text-white">
            <X className="w-4 h-4" /> Close
          </button>
        </div>

        {/* Section 1: Core Role Identity */}
        <div className="grid grid-cols-1 md:grid-cols-3 gap-3">
          <input required placeholder="Profile Name (e.g. Java Developer – Fresher) *" value={form.profileName} onChange={(e) => setForm({ ...form, profileName: e.target.value })} className="px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm" />
          <input required placeholder="Role Type (e.g. Java Developer) *" value={form.roleType} onChange={(e) => setForm({ ...form, roleType: e.target.value })} className="px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm" />
          <select value={form.experienceCategory} onChange={(e) => setForm({ ...form, experienceCategory: e.target.value as any })} className="px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm">
            <option value="FRESHER">Fresher</option>
            <option value="EXPERIENCED">Experienced</option>
          </select>
          <input placeholder="Headline" value={form.headline} onChange={(e) => setForm({ ...form, headline: e.target.value })} className="md:col-span-2 px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm" />
          <input type="number" min={0} placeholder="Total Experience (months, e.g. 3 or 30)" value={form.totalExperienceMonths} onChange={(e) => setForm({ ...form, totalExperienceMonths: e.target.value })} className="px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm" />
          <input placeholder="Skills (comma-separated: Java, Spring Boot, React, PostgreSQL)" value={form.skillsCsv} onChange={(e) => setForm({ ...form, skillsCsv: e.target.value })} className="md:col-span-3 px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm" />
          <textarea rows={2} placeholder="Tailored Professional Summary for this role" value={form.summary} onChange={(e) => setForm({ ...form, summary: e.target.value })} className="md:col-span-3 px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm" />
        </div>

        {/* Section 2: Role-Specific Email, LinkedIn & Optional Portfolio */}
        <div className="pt-4 border-t border-slate-800 space-y-3">
          <div className="flex items-center gap-2 text-xs font-semibold text-cyan-300">
            <Link2 className="w-4 h-4" /> Role-Specific Email, Links &amp; Compensation
          </div>
          <div className="grid grid-cols-1 md:grid-cols-3 gap-3">
            <input type="email" placeholder="Role Contact Email (for forms & signature)" value={form.contactEmail} onChange={(e) => setForm({ ...form, contactEmail: e.target.value })} className="px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm" />
            <div className="flex gap-1.5">
              <select
                value={form.preferredSenderEmailAccountId}
                onChange={(e) => {
                  const acc = emailAccounts.find((a) => a.id === e.target.value);
                  setForm({
                    ...form,
                    preferredSenderEmailAccountId: e.target.value,
                    contactEmail: form.contactEmail || acc?.emailAddress || "",
                  });
                }}
                className="flex-1 px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm"
              >
                <option value="">-- Preferred Sender Gmail (optional) --</option>
                {emailAccounts.map((acc) => (
                  <option key={acc.id} value={acc.id}>{acc.emailAddress} ({acc.provider})</option>
                ))}
              </select>
              <button
                type="button"
                onClick={() => setShowSenderManager(true)}
                className="px-2.5 py-2 rounded-xl bg-slate-800 hover:bg-slate-700 text-xs font-semibold text-emerald-300 border border-slate-700 whitespace-nowrap"
                title="Add a new sender email account"
              >
                + Add
              </button>
            </div>
            <input type="url" placeholder="Role-Specific LinkedIn URL" value={form.linkedinUrl} onChange={(e) => setForm({ ...form, linkedinUrl: e.target.value })} className="px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm" />
            <input type="url" placeholder="Role-Specific GitHub URL (optional)" value={form.githubUrl} onChange={(e) => setForm({ ...form, githubUrl: e.target.value })} className="px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm" />
            <input type="url" placeholder="Portfolio URL (optional — leave blank to omit)" value={form.portfolioUrl} onChange={(e) => setForm({ ...form, portfolioUrl: e.target.value })} className="md:col-span-2 px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm" />
            <input placeholder="Current CTC (optional)" value={form.currentCtc} onChange={(e) => setForm({ ...form, currentCtc: e.target.value })} className="px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm" />
            <input placeholder="Expected Salary / CTC" value={form.expectedSalary} onChange={(e) => setForm({ ...form, expectedSalary: e.target.value })} className="px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm" />
            <input placeholder="Notice Period (e.g. Immediate / 30 days)" value={form.noticePeriod} onChange={(e) => setForm({ ...form, noticePeriod: e.target.value })} className="px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm" />
          </div>
        </div>

        {/* Section 3: Role-Specific Experience List */}
        <div className="pt-4 border-t border-slate-800 space-y-3">
          <div className="flex items-center justify-between">
            <span className="inline-flex items-center gap-2 text-xs font-semibold text-cyan-300">
              <Briefcase className="w-4 h-4" /> Role-Specific Experience ({form.experiences.length})
            </span>
            <button
              type="button"
              onClick={() => setForm({ ...form, experiences: [...form.experiences, emptyExperience()] })}
              className="inline-flex items-center gap-1 px-3 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-xs font-semibold text-cyan-300"
            >
              <Plus className="w-3.5 h-3.5" /> Add Experience
            </button>
          </div>
          {form.experiences.length === 0 ? (
            <p className="text-xs text-slate-400">
              Add internships or employment records specific to this role profile (e.g. internship on Fresher, full-time roles on Experienced).
            </p>
          ) : (
            <div className="space-y-3">
              {form.experiences.map((exp, idx) => (
                <div key={idx} className="p-4 rounded-xl bg-slate-950 border border-slate-800 space-y-2.5">
                  <div className="grid grid-cols-1 md:grid-cols-3 gap-2.5">
                    <select
                      value={exp.recordType}
                      onChange={(e) => {
                        const next = [...form.experiences];
                        next[idx] = { ...exp, recordType: e.target.value as ProfileExperience["recordType"] };
                        setForm({ ...form, experiences: next });
                      }}
                      className="px-3 py-2 rounded-lg bg-slate-900 border border-slate-700 text-xs"
                    >
                      <option value="EMPLOYMENT">Full-Time Employment</option>
                      <option value="INTERNSHIP">Internship</option>
                      <option value="TRAINING">Training / Bootcamp</option>
                      <option value="ACADEMIC_PROJECT">Academic Project</option>
                    </select>
                    <input
                      placeholder="Employer / Organization *"
                      value={exp.organization}
                      onChange={(e) => {
                        const next = [...form.experiences];
                        next[idx] = { ...exp, organization: e.target.value };
                        setForm({ ...form, experiences: next });
                      }}
                      className="px-3 py-2 rounded-lg bg-slate-900 border border-slate-700 text-xs"
                    />
                    <input
                      placeholder="Role / Designation *"
                      value={exp.designationOrRole}
                      onChange={(e) => {
                        const next = [...form.experiences];
                        next[idx] = { ...exp, designationOrRole: e.target.value };
                        setForm({ ...form, experiences: next });
                      }}
                      className="px-3 py-2 rounded-lg bg-slate-900 border border-slate-700 text-xs"
                    />
                    <input
                      type="date"
                      value={exp.startDate || ""}
                      onChange={(e) => {
                        const next = [...form.experiences];
                        next[idx] = { ...exp, startDate: e.target.value };
                        setForm({ ...form, experiences: next });
                      }}
                      className="px-3 py-2 rounded-lg bg-slate-900 border border-slate-700 text-xs"
                    />
                    <input
                      type="date"
                      disabled={exp.currentlyWorking}
                      value={exp.endDate || ""}
                      onChange={(e) => {
                        const next = [...form.experiences];
                        next[idx] = { ...exp, endDate: e.target.value };
                        setForm({ ...form, experiences: next });
                      }}
                      className="px-3 py-2 rounded-lg bg-slate-900 border border-slate-700 text-xs disabled:opacity-40"
                    />
                    <div className="flex items-center justify-between gap-2 px-1">
                      <label className="flex items-center gap-1.5 text-xs text-slate-300">
                        <input
                          type="checkbox"
                          checked={exp.currentlyWorking}
                          onChange={(e) => {
                            const next = [...form.experiences];
                            next[idx] = { ...exp, currentlyWorking: e.target.checked };
                            setForm({ ...form, experiences: next });
                          }}
                        />
                        Current
                      </label>
                      <button
                        type="button"
                        onClick={() => setForm({ ...form, experiences: form.experiences.filter((_, i) => i !== idx) })}
                        className="text-rose-400 hover:text-rose-300 text-xs inline-flex items-center gap-1"
                      >
                        <Trash2 className="w-3.5 h-3.5" /> Remove
                      </button>
                    </div>
                  </div>
                  <input
                    placeholder="Technologies used"
                    value={exp.technologies || ""}
                    onChange={(e) => {
                      const next = [...form.experiences];
                      next[idx] = { ...exp, technologies: e.target.value };
                      setForm({ ...form, experiences: next });
                    }}
                    className="w-full px-3 py-2 rounded-lg bg-slate-900 border border-slate-700 text-xs"
                  />
                  <textarea
                    rows={2}
                    placeholder="Key responsibilities & contributions"
                    value={exp.responsibilities || ""}
                    onChange={(e) => {
                      const next = [...form.experiences];
                      next[idx] = { ...exp, responsibilities: e.target.value };
                      setForm({ ...form, experiences: next });
                    }}
                    className="w-full px-3 py-2 rounded-lg bg-slate-900 border border-slate-700 text-xs"
                  />
                </div>
              ))}
            </div>
          )}
        </div>

        {/* Section 4: Role-Specific Projects List (Multiple) */}
        <div className="pt-4 border-t border-slate-800 space-y-3">
          <div className="flex items-center justify-between">
            <span className="inline-flex items-center gap-2 text-xs font-semibold text-cyan-300">
              <FolderGit2 className="w-4 h-4" /> Role-Specific Projects ({form.projects.length})
            </span>
            <button
              type="button"
              onClick={() => setForm({ ...form, projects: [...form.projects, emptyProject()] })}
              className="inline-flex items-center gap-1 px-3 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-xs font-semibold text-cyan-300"
            >
              <Plus className="w-3.5 h-3.5" /> Add Project
            </button>
          </div>
          {form.projects.length === 0 ? (
            <p className="text-xs text-slate-400">Add separate projects tailored specifically for this role profile.</p>
          ) : (
            <div className="space-y-3">
              {form.projects.map((proj, idx) => (
                <div key={idx} className="p-4 rounded-xl bg-slate-950 border border-slate-800 space-y-2.5">
                  <div className="grid grid-cols-1 md:grid-cols-3 gap-2.5">
                    <input
                      placeholder="Project Title *"
                      value={proj.title}
                      onChange={(e) => {
                        const next = [...form.projects];
                        next[idx] = { ...proj, title: e.target.value };
                        setForm({ ...form, projects: next });
                      }}
                      className="px-3 py-2 rounded-lg bg-slate-900 border border-slate-700 text-xs"
                    />
                    <input
                      placeholder="Tech Stack (e.g. Spring Boot, React)"
                      value={proj.technologies || ""}
                      onChange={(e) => {
                        const next = [...form.projects];
                        next[idx] = { ...proj, technologies: e.target.value };
                        setForm({ ...form, projects: next });
                      }}
                      className="px-3 py-2 rounded-lg bg-slate-900 border border-slate-700 text-xs"
                    />
                    <div className="flex gap-2">
                      <input
                        placeholder="Project URL (optional)"
                        value={proj.projectUrl || ""}
                        onChange={(e) => {
                          const next = [...form.projects];
                          next[idx] = { ...proj, projectUrl: e.target.value };
                          setForm({ ...form, projects: next });
                        }}
                        className="flex-1 px-3 py-2 rounded-lg bg-slate-900 border border-slate-700 text-xs"
                      />
                      <button
                        type="button"
                        onClick={() => setForm({ ...form, projects: form.projects.filter((_, i) => i !== idx) })}
                        className="px-2 text-rose-400 hover:text-rose-300"
                        title="Remove project"
                      >
                        <Trash2 className="w-4 h-4" />
                      </button>
                    </div>
                  </div>
                  <textarea
                    rows={2}
                    placeholder="Project summary & impact"
                    value={proj.description || ""}
                    onChange={(e) => {
                      const next = [...form.projects];
                      next[idx] = { ...proj, description: e.target.value };
                      setForm({ ...form, projects: next });
                    }}
                    className="w-full px-3 py-2 rounded-lg bg-slate-900 border border-slate-700 text-xs"
                  />
                </div>
              ))}
            </div>
          )}
        </div>

        {/* Section 5: Link Resumes */}
        <div className="pt-4 border-t border-slate-800">
          <p className="text-xs font-medium text-slate-300 mb-2">Associate Resumes / Documents for this role (FR-019):</p>
          {documents.length === 0 ? (
            <p className="text-xs text-slate-500">Upload resumes in Document Vault first to link them here.</p>
          ) : (
            <div className="flex flex-wrap gap-2">
              {documents.map((doc) => {
                const selected = form.documentIds.includes(doc.id);
                return (
                  <button
                    type="button"
                    key={doc.id}
                    onClick={() => toggleDoc(doc.id)}
                    className={`inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs border transition ${
                      selected
                        ? "bg-cyan-500/20 border-cyan-500 text-cyan-200"
                        : "bg-slate-950 border-slate-700 text-slate-400 hover:text-white"
                    }`}
                  >
                    {selected && <CheckCircle2 className="w-3.5 h-3.5" />}
                    <span>{doc.originalFilename}</span>
                    <span className="px-1.5 py-0.5 rounded bg-slate-800 text-[10px] font-semibold text-slate-300">
                      {doc.documentType}
                    </span>
                  </button>
                );
              })}
            </div>
          )}
        </div>

        <div className="flex justify-end gap-2">
          <button type="button" onClick={resetForm} className="px-4 py-2.5 rounded-xl bg-slate-800 hover:bg-slate-700 text-slate-300 font-semibold text-sm">
            Cancel
          </button>
          <button type="submit" className="inline-flex items-center gap-2 px-5 py-2.5 rounded-xl bg-cyan-600 hover:bg-cyan-500 text-white font-semibold text-sm">
            <Plus className="w-4 h-4" /> {editingId ? "Update Role Profile" : "Save Role Profile"}
          </button>
        </div>
      </form>
      )}

      {/* Profile Cards */}
      <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
        {profiles.map((p) => (
          <div key={p.id} className="p-5 rounded-2xl bg-slate-900 border border-slate-800 flex flex-col justify-between gap-4">
            <div className="space-y-2">
              <div className="flex items-start justify-between gap-2">
                <div>
                  <h4 className="font-bold text-white">{p.profileName}</h4>
                  <p className="text-xs text-slate-400">
                    Role: {p.roleType} {p.totalExperienceMonths != null ? `· ${p.totalExperienceMonths} mos exp` : ""}
                  </p>
                </div>
                <div className="flex items-center gap-1.5">
                  <StatusBadge value={p.experienceCategory} />
                  <StatusBadge value={p.status} />
                </div>
              </div>
              {p.summary && <p className="text-xs text-slate-300 leading-relaxed">{p.summary}</p>}
              <div className="text-[11px] text-slate-400 space-y-0.5 pt-1">
                {p.contactEmail && <p>Role Email: <strong className="text-slate-200">{p.contactEmail}</strong></p>}
                {p.linkedinUrl && <p className="truncate">LinkedIn: <span className="text-cyan-400">{p.linkedinUrl}</span></p>}
                <p className="truncate">
                  Portfolio:{" "}
                  {p.portfolioUrl ? <span className="text-emerald-400">{p.portfolioUrl}</span> : <span>Not set (optional)</span>}
                </p>
              </div>
              <div className="flex flex-wrap gap-1.5 pt-1">
                {p.skills.map((s) => (
                  <span key={s.id || s.skillName} className="px-2 py-0.5 rounded-md bg-slate-800 text-cyan-300 text-[11px]">
                    {s.skillName}
                  </span>
                ))}
              </div>
              <p className="text-[11px] text-slate-400 pt-1">
                Experiences: <strong className="text-white">{p.experiences?.length || 0}</strong> · Projects:{" "}
                <strong className="text-white">{p.projects?.length || 0}</strong> · Resumes:{" "}
                <strong className="text-white">{p.documentIds.length}</strong>
              </p>
            </div>
            <div className="flex items-center gap-2 pt-3 border-t border-slate-800">
              <button onClick={() => startEdit(p)} className="inline-flex items-center gap-1 px-3 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-xs text-slate-200">
                <Edit3 className="w-3.5 h-3.5" /> Edit
              </button>
              <button
                onClick={async () => {
                  await apiRequest(`/api/profiles/${p.id}/archive?archived=${p.status === "ACTIVE"}`, { method: "PATCH" });
                  await load();
                }}
                className="inline-flex items-center gap-1 px-3 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-xs text-slate-300"
              >
                <Archive className="w-3.5 h-3.5" /> {p.status === "ACTIVE" ? "Archive" : "Restore"}
              </button>
              <button
                onClick={async () => {
                  await apiRequest(`/api/profiles/${p.id}`, { method: "DELETE" });
                  await load();
                }}
                className="ml-auto inline-flex items-center gap-1 px-3 py-1.5 rounded-lg bg-rose-950/40 hover:bg-rose-900/50 text-xs text-rose-300"
              >
                <Trash2 className="w-3.5 h-3.5" /> Delete
              </button>
            </div>
          </div>
        ))}
      </div>
    </div>
  );
};
