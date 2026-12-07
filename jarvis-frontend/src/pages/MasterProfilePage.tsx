import React, { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { Camera, GraduationCap, User, Download, Trash2, Plus, Check, Briefcase } from "lucide-react";
import { apiRequest, fetchAuthorizedBlobUrl } from "../api/client";
import { EducationRecord, PersonalDetails, UserPhoto } from "../types";
import { StatusBadge } from "../components/StatusBadge";
import { JsonInputPanel } from "../components/JsonInputPanel";

export const MasterProfilePage: React.FC = () => {
  const [tab, setTab] = useState<"personal" | "photo" | "education" | "sessions">("personal");
  const [personal, setPersonal] = useState<PersonalDetails | null>(null);
  const [photos, setPhotos] = useState<UserPhoto[]>([]);
  const [photoPreviews, setPhotoPreviews] = useState<Record<string, { orig?: string; opt?: string }>>({});
  const [education, setEducation] = useState<EducationRecord[]>([]);
  const [sessions, setSessions] = useState<any[]>([]);
  const [message, setMessage] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  // Education form
  const [eduForm, setEduForm] = useState({
    qualification: "",
    institution: "",
    boardOrUniversity: "",
    fieldOfStudy: "",
    startYear: "",
    passingYear: "",
    gradeType: "CGPA",
    marksValue: "",
    location: "",
    achievements: "",
  });

  const loadAll = async () => {
    const [pd, ph, edu, sess] = await Promise.all([
      apiRequest<PersonalDetails>("/api/me/personal"),
      apiRequest<UserPhoto[]>("/api/me/photos"),
      apiRequest<EducationRecord[]>("/api/me/education"),
      apiRequest<any[]>("/api/auth/sessions"),
    ]);
    setPersonal(pd);
    setPhotos(ph);
    setEducation(edu);
    setSessions(sess);

    if (ph.length > 0) {
      const latest = ph[0];
      try {
        const [origUrl, optUrl] = await Promise.all([
          fetchAuthorizedBlobUrl(`/api/me/photos/${latest.id}/file?optimized=false`),
          fetchAuthorizedBlobUrl(`/api/me/photos/${latest.id}/file?optimized=true`),
        ]);
        setPhotoPreviews({ [latest.id]: { orig: origUrl, opt: optUrl } });
      } catch {
        // ignore
      }
    }
  };

  useEffect(() => {
    loadAll().catch((e) => setError(e.message));
  }, []);

  const savePersonal = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!personal) return;
    setError(null);
    setMessage(null);
    try {
      const updated = await apiRequest<PersonalDetails>("/api/me/personal", {
        method: "PUT",
        body: JSON.stringify(personal),
      });
      setPersonal(updated);
      setMessage("Personal details saved successfully.");
    } catch (err: any) {
      setError(err.message);
    }
  };

  const uploadPhoto = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    setError(null);
    setMessage(null);
    const fd = new FormData();
    fd.append("file", file);
    fd.append("maxDimension", "600");
    fd.append("quality", "0.80");
    try {
      await apiRequest("/api/me/photos", { method: "POST", body: fd });
      setMessage("Photo uploaded! Original preserved immutably and optimized derivative created (AC-003).");
      await loadAll();
    } catch (err: any) {
      setError(err.message);
    }
  };

  const addEducation = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    try {
      await apiRequest("/api/me/education", {
        method: "POST",
        body: JSON.stringify({
          ...eduForm,
          startYear: eduForm.startYear ? Number(eduForm.startYear) : null,
          passingYear: eduForm.passingYear ? Number(eduForm.passingYear) : null,
        }),
      });
      setEduForm({
        qualification: "", institution: "", boardOrUniversity: "", fieldOfStudy: "",
        startYear: "", passingYear: "", gradeType: "CGPA", marksValue: "", location: "", achievements: "",
      });
      setMessage("Education record added.");
      await loadAll();
    } catch (err: any) {
      setError(err.message);
    }
  };

  const deleteEducation = async (id: string) => {
    await apiRequest(`/api/me/education/${id}`, { method: "DELETE" });
    await loadAll();
  };

  const exportMyData = async () => {
    const data = await apiRequest("/api/auth/export");
    const blob = new Blob([JSON.stringify(data, null, 2)], { type: "application/json" });
    const url = URL.createObjectURL(blob);
    const a = document.createElement("a");
    a.href = url;
    a.download = "jarvis-my-data-export.json";
    a.click();
    URL.revokeObjectURL(url);
  };

  const revokeSession = async (id: string) => {
    await apiRequest(`/api/auth/sessions/${id}`, { method: "DELETE" });
    await loadAll();
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
        <div>
          <h2 className="text-2xl font-bold text-white">Personal &amp; Career Master Data</h2>
          <p className="text-sm text-slate-400">
            Shared master data reused cleanly across all your role profiles without duplication (FR-020).
          </p>
        </div>
        <button
          onClick={exportMyData}
          className="inline-flex items-center gap-2 px-3.5 py-2 rounded-xl bg-slate-800 hover:bg-slate-700 text-xs font-medium text-slate-200 border border-slate-700"
        >
          <Download className="w-4 h-4" /> Export My Data (JSON)
        </button>
      </div>

      {/* Role-Specific Separation Notice */}
      <div className="p-4 rounded-2xl bg-cyan-950/30 border border-cyan-800/50 flex flex-col sm:flex-row sm:items-center justify-between gap-3 text-xs">
        <p className="text-slate-300">
          <strong className="text-cyan-300">Shared Master Data only:</strong> Keep your name, phone, city, photo, and education here. Manage role-specific{" "}
          <strong>LinkedIn URL, Role Email, optional Portfolio, Experience, and Projects</strong> separately for each Fresher / Experienced variant in{" "}
          <strong className="text-white">Role Profiles</strong>.
        </p>
        <Link to="/profiles" className="shrink-0 inline-flex items-center gap-1.5 px-3.5 py-1.5 rounded-xl bg-cyan-600 text-white font-semibold">
          <Briefcase className="w-3.5 h-3.5" /> Open Role Profiles
        </Link>
      </div>

      {/* Tabs */}
      <div className="flex flex-wrap gap-2 border-b border-slate-800 pb-3">
        {[
          { id: "personal", label: "Personal Details", icon: User },
          { id: "photo", label: "Profile Photo", icon: Camera },
          { id: "education", label: `Education (${education.length})`, icon: GraduationCap },
          { id: "sessions", label: `Sessions (${sessions.length})`, icon: Check },
        ].map((t) => {
          const Icon = t.icon;
          return (
            <button
              key={t.id}
              onClick={() => setTab(t.id as any)}
              className={`inline-flex items-center gap-2 px-3.5 py-2 rounded-xl text-xs font-semibold transition ${
                tab === t.id
                  ? "bg-cyan-500/20 text-cyan-300 border border-cyan-500/40"
                  : "bg-slate-900 text-slate-400 hover:text-white border border-slate-800"
              }`}
            >
              <Icon className="w-4 h-4" /> {t.label}
            </button>
          );
        })}
      </div>

      {message && <div className="p-3 rounded-xl bg-emerald-950/60 border border-emerald-700/60 text-emerald-200 text-sm">{message}</div>}
      {error && <div className="p-3 rounded-xl bg-rose-950/60 border border-rose-700/60 text-rose-200 text-sm">{error}</div>}

      {tab === "personal" && personal && (
        <div className="space-y-4">
          <div className="flex justify-end">
            <JsonInputPanel
              title="Paste Personal Details JSON"
              buttonLabel="Personal JSON Input"
              applyLabel="Save Personal JSON"
              sampleJson={{
                fullName: personal.fullName || "Aditya Pande",
                email: personal.email || "adityapande019@gmail.com",
                mobile: personal.mobile || "+91 9876543210",
                currentCity: personal.currentCity || "Pune",
                preferredLocations: personal.preferredLocations || "Pune, Bengaluru, Hyderabad",
                nationality: personal.nationality || "Indian",
                address: personal.address || "",
              }}
              onApply={async (parsed) => {
                const merged = { ...personal, ...parsed };
                const updated = await apiRequest<PersonalDetails>("/api/me/personal", {
                  method: "PUT",
                  body: JSON.stringify(merged),
                });
                setPersonal(updated);
                setMessage("Personal details saved from JSON.");
              }}
            />
          </div>
          <form onSubmit={savePersonal} className="p-6 rounded-2xl bg-slate-900 border border-slate-800 grid grid-cols-1 md:grid-cols-2 gap-4">
          {[
            ["Full Name *", "fullName", "text", true],
            ["Primary Account Email *", "email", "email", true],
            ["Mobile Number", "mobile", "text", false],
            ["Alternate Phone", "alternatePhone", "text", false],
            ["Current City", "currentCity", "text", false],
            ["Preferred Locations (Default)", "preferredLocations", "text", false],
            ["Nationality", "nationality", "text", false],
          ].map(([label, key, type, required]) => (
            <div key={String(key)}>
              <label className="block text-xs font-medium text-slate-300 mb-1">{label as string}</label>
              <input
                type={type as string}
                required={Boolean(required)}
                value={(personal as any)[key as string] || ""}
                onChange={(e) => setPersonal({ ...personal, [key as string]: e.target.value })}
                className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm focus:outline-none focus:border-cyan-500"
              />
            </div>
          ))}
          <div className="md:col-span-2">
            <label className="block text-xs font-medium text-slate-300 mb-1">Full Address</label>
            <textarea
              rows={2}
              value={personal.address || ""}
              onChange={(e) => setPersonal({ ...personal, address: e.target.value })}
              className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm"
            />
          </div>
          <div className="md:col-span-2 flex justify-end">
            <button type="submit" className="px-5 py-2.5 rounded-xl bg-cyan-600 hover:bg-cyan-500 text-white font-semibold text-sm">
              Save Personal Details
            </button>
          </div>
        </form>
        </div>
      )}

      {tab === "photo" && (
        <div className="p-6 rounded-2xl bg-slate-900 border border-slate-800 space-y-5">
          <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
            <div>
              <h3 className="font-semibold text-white">Profile Photograph (Original + Optimized)</h3>
              <p className="text-xs text-slate-400 mt-0.5">
                Upload JPEG or PNG. Jarvis preserves your exact original bytes immutably and generates a compressed derivative (FR-007, AC-003).
              </p>
            </div>
            <label className="cursor-pointer inline-flex items-center gap-2 px-4 py-2 rounded-xl bg-cyan-600 hover:bg-cyan-500 text-white text-sm font-semibold">
              <Camera className="w-4 h-4" /> Upload Photo
              <input type="file" accept="image/jpeg,image/png,image/webp" onChange={uploadPhoto} className="hidden" />
            </label>
          </div>

          {photos.length > 0 && (
            <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
              <div className="p-4 rounded-xl bg-slate-950 border border-slate-800 space-y-2">
                <div className="flex items-center justify-between">
                  <span className="text-xs font-semibold text-cyan-300">Immutable Original</span>
                  <span className="text-xs text-slate-400">
                    {photos[0].originalWidth}×{photos[0].originalHeight} · {(photos[0].originalSizeBytes / 1024).toFixed(1)} KB
                  </span>
                </div>
                {photoPreviews[photos[0].id]?.orig && (
                  <img src={photoPreviews[photos[0].id].orig} alt="Original" className="w-44 h-44 object-cover rounded-xl border border-slate-700" />
                )}
                <p className="text-[11px] text-slate-500 break-all">SHA-256: {photos[0].checksumSha256}</p>
              </div>
              <div className="p-4 rounded-xl bg-slate-950 border border-slate-800 space-y-2">
                <div className="flex items-center justify-between">
                  <span className="text-xs font-semibold text-emerald-300">Optimized Derivative</span>
                  <span className="text-xs text-slate-400">
                    {photos[0].optimizedWidth}×{photos[0].optimizedHeight} · {((photos[0].optimizedSizeBytes || 0) / 1024).toFixed(1)} KB
                  </span>
                </div>
                {photoPreviews[photos[0].id]?.opt && (
                  <img src={photoPreviews[photos[0].id].opt} alt="Optimized" className="w-44 h-44 object-cover rounded-xl border border-emerald-700/50" />
                )}
                <p className="text-[11px] text-emerald-400">Ready for career portals with image size limits</p>
              </div>
            </div>
          )}
        </div>
      )}

      {tab === "education" && (
        <div className="space-y-4">
          <div className="flex justify-end">
            <JsonInputPanel
              title="Import Education Record(s) via JSON (Single or Array)"
              buttonLabel="Education JSON Input"
              applyLabel="Import Education JSON"
              sampleJson={[
                {
                  qualification: "B.Tech",
                  institution: "Example Institute of Technology",
                  fieldOfStudy: "Computer Science",
                  passingYear: 2024,
                  gradeType: "CGPA",
                  marksValue: "8.5",
                },
              ]}
              onApply={async (parsed) => {
                const items = Array.isArray(parsed) ? parsed : [parsed];
                for (const item of items) {
                  await apiRequest("/api/me/education", { method: "POST", body: JSON.stringify(item) });
                }
                setMessage(`Imported ${items.length} education record(s) from JSON.`);
                await loadAll();
              }}
            />
          </div>
          <form onSubmit={addEducation} className="p-5 rounded-2xl bg-slate-900 border border-slate-800 grid grid-cols-1 md:grid-cols-3 gap-3">
            <h3 className="md:col-span-3 font-semibold text-white text-sm">Add Education Record (FR-008)</h3>
            <input required placeholder="Qualification (e.g. B.Tech, 12th, 10th) *" value={eduForm.qualification} onChange={(e) => setEduForm({ ...eduForm, qualification: e.target.value })} className="px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm" />
            <input required placeholder="Institution / School / College *" value={eduForm.institution} onChange={(e) => setEduForm({ ...eduForm, institution: e.target.value })} className="px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm" />
            <input placeholder="Field of Study (e.g. Computer Science)" value={eduForm.fieldOfStudy} onChange={(e) => setEduForm({ ...eduForm, fieldOfStudy: e.target.value })} className="px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm" />
            <input type="number" placeholder="Passing Year (e.g. 2025)" value={eduForm.passingYear} onChange={(e) => setEduForm({ ...eduForm, passingYear: e.target.value })} className="px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm" />
            <select value={eduForm.gradeType} onChange={(e) => setEduForm({ ...eduForm, gradeType: e.target.value })} className="px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm">
              <option value="CGPA">CGPA</option>
              <option value="PERCENTAGE">Percentage</option>
              <option value="GPA">GPA</option>
            </select>
            <input required placeholder="Marks / CGPA (e.g. 8.7 or 91%) *" value={eduForm.marksValue} onChange={(e) => setEduForm({ ...eduForm, marksValue: e.target.value })} className="px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm" />
            <div className="md:col-span-3 flex justify-end">
              <button type="submit" className="inline-flex items-center gap-1.5 px-4 py-2 rounded-xl bg-cyan-600 hover:bg-cyan-500 text-white text-xs font-semibold">
                <Plus className="w-4 h-4" /> Add Education
              </button>
            </div>
          </form>

          <div className="space-y-2">
            {education.map((edu) => (
              <div key={edu.id} className="p-4 rounded-xl bg-slate-900 border border-slate-800 flex items-center justify-between gap-4">
                <div>
                  <p className="font-semibold text-white text-sm">{edu.qualification} {edu.fieldOfStudy ? `in ${edu.fieldOfStudy}` : ""}</p>
                  <p className="text-xs text-slate-400">{edu.institution} · Passing Year: {edu.passingYear || "—"} · {edu.gradeType}: <strong className="text-cyan-300">{edu.marksValue}</strong></p>
                </div>
                <button onClick={() => deleteEducation(edu.id)} className="p-2 rounded-lg text-slate-400 hover:text-rose-400 hover:bg-rose-950/30">
                  <Trash2 className="w-4 h-4" />
                </button>
              </div>
            ))}
          </div>
        </div>
      )}

      {tab === "sessions" && (
        <div className="rounded-2xl bg-slate-900 border border-slate-800 divide-y divide-slate-800">
          {sessions.map((s) => (
            <div key={s.id} className="p-4 flex items-center justify-between gap-4 text-xs">
              <div>
                <p className="font-semibold text-white">{s.userAgent || "Browser Session"}</p>
                <p className="text-slate-400 mt-0.5">IP: {s.ipAddress || "local"} · Created: {new Date(s.createdAt).toLocaleString()}</p>
              </div>
              <div className="flex items-center gap-2">
                <StatusBadge value={s.revoked ? "ARCHIVED" : "ACTIVE"} />
                {!s.revoked && (
                  <button onClick={() => revokeSession(s.id)} className="px-2.5 py-1 rounded-lg bg-rose-950/50 text-rose-300 hover:bg-rose-900/60">
                    Revoke
                  </button>
                )}
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
};
