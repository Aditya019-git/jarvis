import React, { useEffect, useState } from "react";
import { Upload, Download, Copy, ShieldCheck, FileText, CheckCircle2, Tag } from "lucide-react";
import { apiRequest, downloadAuthorizedFile } from "../api/client";
import { DocumentVariant, JarvisDocument } from "../types";
import { StatusBadge } from "../components/StatusBadge";

const DOC_CATEGORIES = [
  { value: "RESUME", label: "Resume" },
  { value: "CERTIFICATE", label: "Certificate" },
  { value: "COVER_LETTER", label: "Cover Letter" },
  { value: "MARKSHEET", label: "Marksheet" },
  { value: "ID_PROOF", label: "ID Proof" },
  { value: "PHOTO", label: "Photo" },
  { value: "OTHER", label: "Other" },
] as const;

const CATEGORY_BADGE_STYLES: Record<string, string> = {
  RESUME: "bg-cyan-500/20 text-cyan-300 border-cyan-500/40",
  CERTIFICATE: "bg-emerald-500/20 text-emerald-300 border-emerald-700/50",
  COVER_LETTER: "bg-violet-500/20 text-violet-300 border-violet-700/60",
  MARKSHEET: "bg-amber-950/60 text-amber-300 border-amber-700/50",
  ID_PROOF: "bg-sky-950/70 text-sky-300 border-sky-700/60",
  PHOTO: "bg-indigo-950/70 text-indigo-300 border-indigo-700/60",
  OTHER: "bg-slate-800 text-slate-300 border-slate-700",
};

const formatCategoryLabel = (type: string) =>
  DOC_CATEGORIES.find((c) => c.value === type)?.label || type;

export const DocumentsPage: React.FC = () => {
  const PAGE_SIZE = 5;
  const [docs, setDocs] = useState<JarvisDocument[]>([]);
  const [variants, setVariants] = useState<DocumentVariant[]>([]);
  const [visibleDocsCount, setVisibleDocsCount] = useState(PAGE_SIZE);
  const [visibleVariantsCount, setVisibleVariantsCount] = useState(PAGE_SIZE);
  const [docType, setDocType] = useState("RESUME");
  const [categoryFilter, setCategoryFilter] = useState<string>("ALL");
  const [notes, setNotes] = useState("");
  const [selectedDocId, setSelectedDocId] = useState<string>("");
  const [desiredFilename, setDesiredFilename] = useState("");
  const [targetMaxSizeKb, setTargetMaxSizeKb] = useState("300");
  const [compress, setCompress] = useState(true);
  const [updatingTypeId, setUpdatingTypeId] = useState<string | null>(null);
  const [message, setMessage] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const load = async () => {
    const [d, v] = await Promise.all([
      apiRequest<JarvisDocument[]>("/api/documents"),
      apiRequest<DocumentVariant[]>("/api/documents/variants"),
    ]);
    setDocs(d);
    setVariants(v);
    if (d.length > 0 && !selectedDocId) setSelectedDocId(d[0].id);
  };

  useEffect(() => {
    load().catch((e) => setError(e.message));
  }, []);

  const handleUpload = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const files = e.target.files ? Array.from(e.target.files) : [];
    if (files.length === 0) return;
    setError(null);
    setMessage(null);
    setBusy(true);
    try {
      for (const file of files) {
        const fd = new FormData();
        fd.append("file", file);
        fd.append("documentType", docType);
        if (notes) fd.append("notes", notes);
        await apiRequest("/api/documents", { method: "POST", body: fd });
      }
      setNotes("");
      e.target.value = "";
      setMessage(
        files.length === 1
          ? `Uploaded "${files[0].name}" as ${formatCategoryLabel(docType)} with immutable SHA-256 checksum.`
          : `Uploaded ${files.length} files under category "${formatCategoryLabel(docType)}".`
      );
      await load();
    } catch (err: any) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  const handleChangeCategory = async (doc: JarvisDocument, newType: string) => {
    if (newType === doc.documentType) return;
    setUpdatingTypeId(doc.id);
    setError(null);
    setMessage(null);
    try {
      const updated = await apiRequest<JarvisDocument>(
        `/api/documents/${doc.id}/type?documentType=${encodeURIComponent(newType)}`,
        { method: "PATCH" }
      );
      setDocs((prev) => prev.map((d) => (d.id === updated.id ? updated : d)));
      setMessage(`Updated "${updated.originalFilename}" category to ${formatCategoryLabel(updated.documentType)}.`);
    } catch (err: any) {
      setError(err.message);
    } finally {
      setUpdatingTypeId(null);
    }
  };

  const handleCreateCopy = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedDocId) return;
    setError(null);
    setMessage(null);
    setBusy(true);
    try {
      const created = await apiRequest<DocumentVariant>(`/api/documents/${selectedDocId}/variants`, {
        method: "POST",
        body: JSON.stringify({
          desiredFilename: desiredFilename || undefined,
          targetMaxSizeKb: targetMaxSizeKb ? Number(targetMaxSizeKb) : null,
          compress,
        }),
      });
      setDesiredFilename("");
      setMessage(`Created application copy "${created.generatedFilename}" (${(created.sizeBytes / 1024).toFixed(1)} KB). Original file remained completely untouched!`);
      await load();
    } catch (err: any) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  const filteredDocs = categoryFilter === "ALL" ? docs : docs.filter((d) => d.documentType === categoryFilter);
  const countByType = (type: string) => docs.filter((d) => d.documentType === type).length;

  return (
    <div className="space-y-6">
      <div>
        <h2 className="text-2xl font-bold text-white">Immutable Document Vault</h2>
        <p className="text-sm text-slate-400">
          Classify uploads by category (Resume, Certificate, Cover Letter, Marksheet, etc.). In Apply Studio, you pick <strong>1 Resume</strong> plus <strong>multiple Certificates / supporting files</strong>.
        </p>
      </div>

      {message && <div className="p-3 rounded-xl bg-emerald-950/60 border border-emerald-700/60 text-emerald-200 text-sm">{message}</div>}
      {error && <div className="p-3 rounded-xl bg-rose-950/60 border border-rose-700/60 text-rose-200 text-sm">{error}</div>}

      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        {/* Upload Original */}
        <div className="p-5 rounded-2xl bg-slate-900 border border-slate-800 space-y-4">
          <div className="flex items-center gap-2">
            <ShieldCheck className="w-5 h-5 text-cyan-400" />
            <h3 className="font-semibold text-white">Upload Immutable Original(s)</h3>
          </div>
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <div>
              <label className="block text-xs text-slate-400 mb-1">Document Category *</label>
              <select value={docType} onChange={(e) => setDocType(e.target.value)} className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm">
                {DOC_CATEGORIES.map((c) => (
                  <option key={c.value} value={c.value}>{c.label}</option>
                ))}
              </select>
            </div>
            <div>
              <label className="block text-xs text-slate-400 mb-1">Notes (optional)</label>
              <input
                placeholder="e.g. Java 2026 Master / AWS Cert"
                value={notes}
                onChange={(e) => setNotes(e.target.value)}
                className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm"
              />
            </div>
          </div>
          <label className="flex flex-col items-center justify-center p-6 rounded-xl border-2 border-dashed border-slate-700 hover:border-cyan-500/60 bg-slate-950/50 cursor-pointer transition">
            <Upload className="w-7 h-7 text-cyan-400 mb-2" />
            <span className="text-sm font-medium text-white">
              {busy ? "Uploading..." : `Click to upload ${formatCategoryLabel(docType)} file(s)`}
            </span>
            <span className="text-xs text-slate-400 mt-1">Select one or multiple PDF, DOCX, JPG, PNG · Max 15 MB each</span>
            <input type="file" multiple accept=".pdf,.doc,.docx,.jpg,.jpeg,.png,.webp" onChange={handleUpload} className="hidden" />
          </label>
        </div>

        {/* Create Application Copy */}
        <form onSubmit={handleCreateCopy} className="p-5 rounded-2xl bg-slate-900 border border-slate-800 space-y-4">
          <div className="flex items-center gap-2">
            <Copy className="w-5 h-5 text-emerald-400" />
            <h3 className="font-semibold text-white">Generate Application-Specific Copy</h3>
          </div>
          <div>
            <label className="block text-xs text-slate-400 mb-1">Source Original Document</label>
            <select
              required
              value={selectedDocId}
              onChange={(e) => setSelectedDocId(e.target.value)}
              className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm"
            >
              <option value="">-- Select Source Document --</option>
              {docs.map((d) => (
                <option key={d.id} value={d.id}>
                  [{formatCategoryLabel(d.documentType)}] {d.originalFilename} ({(d.sizeBytes / 1024).toFixed(1)} KB)
                </option>
              ))}
            </select>
          </div>
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <div>
              <label className="block text-xs text-slate-400 mb-1">Custom Target Filename</label>
              <input
                placeholder="Aditya_Acme_Java_Resume.pdf"
                value={desiredFilename}
                onChange={(e) => setDesiredFilename(e.target.value)}
                className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm"
              />
            </div>
            <div>
              <label className="block text-xs text-slate-400 mb-1">Max Target Size (KB)</label>
              <input
                type="number"
                min={20}
                placeholder="300"
                value={targetMaxSizeKb}
                onChange={(e) => setTargetMaxSizeKb(e.target.value)}
                className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm"
              />
            </div>
          </div>
          <label className="flex items-center gap-2 text-xs text-slate-300">
            <input type="checkbox" checked={compress} onChange={(e) => setCompress(e.target.checked)} />
            Compress PDF / Image and verify PDF readability (FR-025, FR-026)
          </label>
          <button
            type="submit"
            disabled={busy || !selectedDocId}
            className="w-full py-2.5 rounded-xl bg-emerald-600 hover:bg-emerald-500 text-white text-sm font-semibold disabled:opacity-50"
          >
            Generate Application Copy
          </button>
        </form>
      </div>

      {/* Originals Table with Category Filters & Instant Reclassification */}
      <div className="rounded-2xl bg-slate-900 border border-slate-800 overflow-hidden">
        <div className="px-5 py-3.5 border-b border-slate-800 flex flex-wrap items-center justify-between gap-3">
          <div>
            <h3 className="font-semibold text-white text-sm">Original Uploads ({docs.length})</h3>
            <p className="text-xs text-slate-400 mt-0.5">
              Use the category selector on any file to classify it as Resume, Certificate, Cover Letter, etc. Original file bytes are never altered.
            </p>
          </div>
          <div className="flex flex-wrap gap-1.5">
            <button
              type="button"
              onClick={() => {
                setCategoryFilter("ALL");
                setVisibleDocsCount(PAGE_SIZE);
              }}
              className={`px-2.5 py-1 rounded-lg text-xs font-medium border transition ${
                categoryFilter === "ALL"
                  ? "bg-cyan-500/20 text-cyan-300 border-cyan-500/40"
                  : "bg-slate-950 text-slate-400 border-slate-800 hover:text-white"
              }`}
            >
              All ({docs.length})
            </button>
            {DOC_CATEGORIES.filter((c) => countByType(c.value) > 0 || c.value === "RESUME" || c.value === "CERTIFICATE").map((c) => (
              <button
                type="button"
                key={c.value}
                onClick={() => {
                  setCategoryFilter(c.value);
                  setVisibleDocsCount(PAGE_SIZE);
                }}
                className={`px-2.5 py-1 rounded-lg text-xs font-medium border transition ${
                  categoryFilter === c.value
                    ? "bg-cyan-500/20 text-cyan-300 border-cyan-500/40"
                    : "bg-slate-950 text-slate-400 border-slate-800 hover:text-white"
                }`}
              >
                {c.label} ({countByType(c.value)})
              </button>
            ))}
          </div>
        </div>
        <div className="divide-y divide-slate-800">
          {filteredDocs.length === 0 ? (
            <p className="p-6 text-sm text-slate-400 text-center">No documents in this category yet.</p>
          ) : (
            filteredDocs.slice(0, visibleDocsCount).map((d) => (
              <div key={d.id} className="px-5 py-3.5 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
                <div className="flex items-start gap-3 min-w-0">
                  <FileText className="w-5 h-5 text-cyan-400 shrink-0 mt-0.5" />
                  <div className="min-w-0">
                    <div className="flex flex-wrap items-center gap-2">
                      <p className="text-sm font-semibold text-white truncate">{d.originalFilename}</p>
                      <span className={`inline-flex items-center gap-1 px-2 py-0.5 rounded-md text-[11px] font-semibold border ${CATEGORY_BADGE_STYLES[d.documentType] || CATEGORY_BADGE_STYLES.OTHER}`}>
                        <Tag className="w-3 h-3" /> {formatCategoryLabel(d.documentType)}
                      </span>
                    </div>
                    <p className="text-xs text-slate-400 mt-0.5">
                      v{d.versionNumber} · {(d.sizeBytes / 1024).toFixed(1)} KB · SHA-256: {d.checksumSha256.slice(0, 12)}…
                    </p>
                  </div>
                </div>
                <div className="flex items-center gap-2 shrink-0">
                  <select
                    aria-label={`Category for ${d.originalFilename}`}
                    value={d.documentType}
                    disabled={updatingTypeId === d.id}
                    onChange={(e) => handleChangeCategory(d, e.target.value)}
                    className="px-2.5 py-1.5 rounded-lg bg-slate-950 border border-slate-700 text-xs font-medium"
                    title="Change document category"
                  >
                    {DOC_CATEGORIES.map((c) => (
                      <option key={c.value} value={c.value}>{c.label}</option>
                    ))}
                  </select>
                  <button
                    onClick={() => downloadAuthorizedFile(`/api/documents/${d.id}/download`, d.originalFilename)}
                    className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-xs font-medium text-cyan-300"
                  >
                    <Download className="w-3.5 h-3.5" /> Download
                  </button>
                </div>
              </div>
            ))
          )}
        </div>
        {filteredDocs.length > PAGE_SIZE && (
          <div className="px-5 py-3 border-t border-slate-800 flex flex-wrap items-center justify-between gap-2 text-xs">
            <span className="text-slate-400">
              Showing {Math.min(visibleDocsCount, filteredDocs.length)} of {filteredDocs.length} documents
            </span>
            <div className="flex items-center gap-2">
              {visibleDocsCount > PAGE_SIZE && (
                <button
                  type="button"
                  onClick={() => setVisibleDocsCount(PAGE_SIZE)}
                  className="px-3 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-slate-300 font-semibold"
                >
                  Show Less
                </button>
              )}
              {visibleDocsCount < filteredDocs.length && (
                <button
                  type="button"
                  onClick={() => setVisibleDocsCount((c) => c + PAGE_SIZE)}
                  className="px-4 py-1.5 rounded-lg bg-cyan-600 hover:bg-cyan-500 text-white font-semibold"
                >
                  Load More ({filteredDocs.length - visibleDocsCount} remaining)
                </button>
              )}
            </div>
          </div>
        )}
      </div>

      {/* Application Copies */}
      <div className="rounded-2xl bg-slate-900 border border-slate-800 overflow-hidden">
        <div className="px-5 py-3.5 border-b border-slate-800">
          <h3 className="font-semibold text-white text-sm">Generated Application Copies ({variants.length})</h3>
        </div>
        <div className="divide-y divide-slate-800">
          {variants.length === 0 ? (
            <p className="p-6 text-sm text-slate-400 text-center">No application-specific copies generated yet.</p>
          ) : (
            variants.slice(0, visibleVariantsCount).map((v) => (
              <div key={v.id} className="px-5 py-3.5 flex flex-col sm:flex-row sm:items-center justify-between gap-2">
                <div>
                  <div className="flex items-center gap-2">
                    <p className="text-sm font-semibold text-white">{v.generatedFilename}</p>
                    <StatusBadge value={v.processingStatus} />
                    {v.readabilityVerified && (
                      <span className="inline-flex items-center gap-1 text-[11px] text-emerald-400">
                        <CheckCircle2 className="w-3 h-3" /> Readability Verified
                      </span>
                    )}
                  </div>
                  <p className="text-xs text-slate-400 mt-0.5">
                    {(v.sizeBytes / 1024).toFixed(1)} KB · {v.processingNotes}
                  </p>
                </div>
                <button
                  onClick={() => downloadAuthorizedFile(`/api/documents/variants/${v.id}/download`, v.generatedFilename)}
                  className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-xs font-medium text-emerald-300"
                >
                  <Download className="w-3.5 h-3.5" /> Download Copy
                </button>
              </div>
            ))
          )}
        </div>
        {variants.length > PAGE_SIZE && (
          <div className="px-5 py-3 border-t border-slate-800 flex flex-wrap items-center justify-between gap-2 text-xs">
            <span className="text-slate-400">
              Showing {Math.min(visibleVariantsCount, variants.length)} of {variants.length} copies
            </span>
            <div className="flex items-center gap-2">
              {visibleVariantsCount > PAGE_SIZE && (
                <button
                  type="button"
                  onClick={() => setVisibleVariantsCount(PAGE_SIZE)}
                  className="px-3 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-slate-300 font-semibold"
                >
                  Show Less
                </button>
              )}
              {visibleVariantsCount < variants.length && (
                <button
                  type="button"
                  onClick={() => setVisibleVariantsCount((c) => c + PAGE_SIZE)}
                  className="px-4 py-1.5 rounded-lg bg-cyan-600 hover:bg-cyan-500 text-white font-semibold"
                >
                  Load More ({variants.length - visibleVariantsCount} remaining)
                </button>
              )}
            </div>
          </div>
        )}
      </div>
    </div>
  );
};
