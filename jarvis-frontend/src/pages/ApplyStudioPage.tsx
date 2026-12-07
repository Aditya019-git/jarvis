import React, { useEffect, useState } from "react";
import { useSearchParams, Link } from "react-router-dom";
import {
  Mail,
  MessageCircle,
  Globe,
  Send,
  ExternalLink,
  CheckCircle2,
  AlertTriangle,
  Download,
  ShieldAlert,
  Sparkles,
  Plus,
  Trash2,
  Paperclip,
  Copy,
  FileText,
  FolderOpen,
  Wand2,
  X,
} from "lucide-react";
import { apiRequest, downloadAuthorizedFile, fetchAuthorizedBlobUrl } from "../api/client";
import {
  ApplicationRecord,
  AttachmentInfo,
  ConnectedEmailAccount,
  DocumentVariant,
  JarvisDocument,
  JobRecord,
  ProfessionalProfile,
} from "../types";
import { StatusBadge } from "../components/StatusBadge";
import { JsonInputPanel } from "../components/JsonInputPanel";
import { ResumeBuilderModal } from "../components/ResumeBuilderModal";

const APPLIED_STATUSES = new Set(["SUBMITTED", "APPLIED", "INTERVIEW"]);

const SUPPORTING_CATEGORY_ORDER = [
  { key: "CERTIFICATE", label: "Certificates" },
  { key: "COVER_LETTER", label: "Cover Letters" },
  { key: "MARKSHEET", label: "Marksheets" },
  { key: "ID_PROOF", label: "ID Proofs" },
  { key: "PHOTO", label: "Photos" },
  { key: "OTHER", label: "Other Documents" },
] as const;

const CATEGORY_LABELS: Record<string, string> = {
  RESUME: "Resume",
  CERTIFICATE: "Certificate",
  COVER_LETTER: "Cover Letter",
  MARKSHEET: "Marksheet",
  ID_PROOF: "ID Proof",
  PHOTO: "Photo",
  OTHER: "Other",
};

const formatJobLabel = (j: JobRecord): string => {
  const title = j.jobTitle?.trim();
  const company = j.companyName?.trim();
  if (title && company) return `${title} @ ${company}`;
  if (title) return title;
  if (company) return company;
  return "Untitled Job";
};

export const ApplyStudioPage: React.FC = () => {
  const [params] = useSearchParams();
  const initialTab = (params.get("tab") as "email" | "whatsapp" | "automation") || "email";

  const [tab, setTab] = useState<"email" | "whatsapp" | "automation">(initialTab);
  const [jobs, setJobs] = useState<JobRecord[]>([]);
  const [applications, setApplications] = useState<ApplicationRecord[]>([]);
  const [showAppliedJobs, setShowAppliedJobs] = useState(false);
  const [profiles, setProfiles] = useState<ProfessionalProfile[]>([]);
  const [documents, setDocuments] = useState<JarvisDocument[]>([]);
  const [emailAccounts, setEmailAccounts] = useState<ConnectedEmailAccount[]>([]);

  // Shared explicit manual selectors (BR-001, BR-002, BR-003)
  const [jobId, setJobId] = useState(params.get("jobId") || "");
  const [profileId, setProfileId] = useState(params.get("profileId") || "");
  const [resumeId, setResumeId] = useState("");
  const [additionalDocIds, setAdditionalDocIds] = useState<string[]>([]);
  const [customFilename, setCustomFilename] = useState("");
  const [compressCopy, setCompressCopy] = useState(false);
  const [includePortfolio, setIncludePortfolio] = useState(true);
  const [showResumeBuilder, setShowResumeBuilder] = useState(params.get("openResumeBuilder") === "true");
  const [tailoredVariant, setTailoredVariant] = useState<DocumentVariant | null>(null);

  // Email state
  const [senderAccountId, setSenderAccountId] = useState("");
  const [toEmail, setToEmail] = useState("");
  const [emailApp, setEmailApp] = useState<ApplicationRecord | null>(null);
  const [emailAttachments, setEmailAttachments] = useState<AttachmentInfo[]>([]);
  const [emailSubject, setEmailSubject] = useState("");
  const [emailBody, setEmailBody] = useState("");
  const [emailConfirmed, setEmailConfirmed] = useState(false);
  const [showSmtpForm, setShowSmtpForm] = useState(false);
  const [smtpForm, setSmtpForm] = useState({ emailAddress: "", displayName: "", smtpHost: "smtp.gmail.com", smtpPort: 587, smtpPassword: "" });

  // WhatsApp state
  const [hrMobile, setHrMobile] = useState("");
  const [waApp, setWaApp] = useState<ApplicationRecord | null>(null);
  const [waAttachments, setWaAttachments] = useState<AttachmentInfo[]>([]);
  const [waMessage, setWaMessage] = useState("");
  const [autoDownloadOnWaOpen, setAutoDownloadOnWaOpen] = useState(false);

  // Automation state
  const [targetUrl, setTargetUrl] = useState("");
  const [autoSession, setAutoSession] = useState<any>(null);
  const [mappings, setMappings] = useState<any[]>([]);
  const [inspectShotUrl, setInspectShotUrl] = useState<string | null>(null);
  const [previewShotUrl, setPreviewShotUrl] = useState<string | null>(null);
  const [submittedShotUrl, setSubmittedShotUrl] = useState<string | null>(null);
  const [fillResult, setFillResult] = useState<any>(null);
  const [submitApproved, setSubmitApproved] = useState(false);
  const [submitResult, setSubmitResult] = useState<any>(null);

  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const loadBase = async () => {
    const [j, apps, p, d, acc] = await Promise.all([
      apiRequest<JobRecord[]>("/api/jobs"),
      apiRequest<ApplicationRecord[]>("/api/applications"),
      apiRequest<ProfessionalProfile[]>("/api/profiles?activeOnly=true"),
      apiRequest<JarvisDocument[]>("/api/documents"),
      apiRequest<ConnectedEmailAccount[]>("/api/email/accounts"),
    ]);
    setJobs(j);
    setApplications(apps);
    setProfiles(p);
    setDocuments(d);
    setEmailAccounts(acc);

    if (params.get("openResumeBuilder") === "true" && !resumeId) {
      const firstResume = d.find((doc) => doc.documentType === "RESUME");
      if (firstResume) setResumeId(firstResume.id);
    }

    const appliedIds = new Set(
      apps.filter((a) => a.jobId && APPLIED_STATUSES.has(a.status)).map((a) => a.jobId as string)
    );
    const activeJobId = params.get("jobId") || jobId;
    const chosenJob = j.find((x) => x.id === activeJobId);
    if (chosenJob) {
      if (appliedIds.has(chosenJob.id) && !showAppliedJobs) {
        if (params.get("jobId")) {
          setShowAppliedJobs(true);
          if (chosenJob.hrEmail && !toEmail) setToEmail(chosenJob.hrEmail);
          if (chosenJob.hrMobile && !hrMobile) setHrMobile(chosenJob.hrMobile);
          if (chosenJob.applicationUrl && !targetUrl) setTargetUrl(chosenJob.applicationUrl);
        } else {
          setJobId("");
        }
      } else {
        if (chosenJob.hrEmail && !toEmail) setToEmail(chosenJob.hrEmail);
        if (chosenJob.hrMobile && !hrMobile) setHrMobile(chosenJob.hrMobile);
        if (chosenJob.applicationUrl && !targetUrl) setTargetUrl(chosenJob.applicationUrl);
      }
    }
  };

  useEffect(() => {
    loadBase().catch((e) => setError(e.message));
  }, []);

  // Categorized document splits: strictly 1 Resume + multiple non-resume supporting documents
  const resumeDocs = documents.filter((d) => d.documentType === "RESUME");
  const supportingDocs = documents.filter((d) => d.documentType !== "RESUME");
  const selectedAdditionalDocs = supportingDocs.filter((d) => additionalDocIds.includes(d.id));
  const selectedResumeDoc = resumeDocs.find((d) => d.id === resumeId) || null;
  const selectedJobRecord = jobs.find((j) => j.id === jobId) || null;

  const buildLiveAttachments = (
    appRecord: ApplicationRecord | null,
    serverAttachments: AttachmentInfo[]
  ): AttachmentInfo[] => {
    if (!appRecord) return [];
    const primaryFromServer = serverAttachments.find((a) => a.primary);
    const primary: AttachmentInfo = primaryFromServer || {
      id: appRecord.resumeDocumentId || "resume",
      variantId: appRecord.submittedDocumentVariantId,
      filename: appRecord.submittedFilename || "Resume.pdf",
      documentType: "RESUME",
      sizeBytes: 0,
      primary: true,
      downloadPath: appRecord.submittedDocumentVariantId
        ? `/api/documents/variants/${appRecord.submittedDocumentVariantId}/download`
        : `/api/documents/${appRecord.resumeDocumentId}/download`,
    };
    const extras: AttachmentInfo[] = selectedAdditionalDocs.map((d) => ({
      id: d.id,
      filename: d.originalFilename,
      documentType: d.documentType,
      sizeBytes: d.sizeBytes,
      primary: false,
      downloadPath: `/api/documents/${d.id}/download`,
    }));
    return [primary, ...extras];
  };

  const effectiveEmailAttachments = buildLiveAttachments(emailApp, emailAttachments);
  const effectiveWaAttachments = buildLiveAttachments(waApp, waAttachments);

  // Filter already-applied jobs out of active Target Job dropdown by default
  const appliedJobIds = new Set(
    applications
      .filter((a) => a.jobId && APPLIED_STATUSES.has(a.status))
      .map((a) => a.jobId as string)
  );
  const visibleJobs = showAppliedJobs
    ? jobs
    : jobs.filter((j) => !appliedJobIds.has(j.id));

  const toggleAdditionalDoc = (docId: string) => {
    setAdditionalDocIds((prev) =>
      prev.includes(docId) ? prev.filter((id) => id !== docId) : [...prev, docId]
    );
  };

  const handleSelectProfile = (id: string) => {
    setProfileId(id);
    const prof = profiles.find((x) => x.id === id);
    if (prof) {
      if (prof.preferredSenderEmailAccountId) {
        setSenderAccountId(prof.preferredSenderEmailAccountId);
      }
      setIncludePortfolio(Boolean(prof.portfolioUrl));
      if (prof.documentIds && prof.documentIds.length > 0) {
        const linkedResume = documents.find(
          (d) => prof.documentIds.includes(d.id) && d.documentType === "RESUME"
        );
        if (!resumeId && linkedResume) {
          setResumeId(linkedResume.id);
        }
        const linkedSupporting = documents
          .filter((d) => prof.documentIds.includes(d.id) && d.documentType !== "RESUME")
          .map((d) => d.id);
        if (additionalDocIds.length === 0 && linkedSupporting.length > 0) {
          setAdditionalDocIds(linkedSupporting);
        }
      }
    }
  };

  const handleSelectJob = (id: string) => {
    setJobId(id);
    setTailoredVariant(null);
    const j = jobs.find((x) => x.id === id);
    if (j) {
      setToEmail(j.hrEmail || "");
      setHrMobile(j.hrMobile || "");
      setTargetUrl(j.applicationUrl || "");
    }
  };

  const refreshAfterSubmit = async (submittedJobId?: string | null) => {
    const apps = await apiRequest<ApplicationRecord[]>("/api/applications");
    setApplications(apps);
    if (submittedJobId && submittedJobId === jobId && !showAppliedJobs) {
      setJobId("");
    }
  };

  const downloadFilesSequentially = async (files: AttachmentInfo[]) => {
    for (let i = 0; i < files.length; i++) {
      const f = files[i];
      await downloadAuthorizedFile(f.downloadPath, f.filename);
      if (i < files.length - 1) {
        await new Promise((r) => setTimeout(r, 250));
      }
    }
  };

  // === EMAIL WORKFLOW ===
  const handleConnectGmail = async () => {
    setError(null);
    const res = await apiRequest<{ configured: boolean; authorizationUrl?: string; message?: string }>("/api/email/accounts/gmail/auth-url");
    if (res.configured && res.authorizationUrl) {
      window.location.href = res.authorizationUrl;
    } else {
      setError(res.message || "Gmail OAuth2 is not configured. Use SMTP connect instead.");
    }
  };

  const handleConnectSmtp = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    try {
      await apiRequest("/api/email/accounts/smtp", { method: "POST", body: JSON.stringify(smtpForm) });
      setShowSmtpForm(false);
      setSmtpForm({ emailAddress: "", displayName: "", smtpHost: "smtp.gmail.com", smtpPort: 587, smtpPassword: "" });
      setMessage("SMTP sender email account connected with AES-256-GCM encrypted credentials.");
      await loadBase();
    } catch (err: any) {
      setError(err.message);
    }
  };

  const handleGenerateEmailDraft = async () => {
    if (!profileId || !resumeId) {
      setError("Please manually select both a Professional Profile and a Resume first (BR-001, BR-002).");
      return;
    }
    setBusy(true);
    setError(null);
    setMessage(null);
    setEmailConfirmed(false);
    try {
      const res = await apiRequest<any>("/api/email/draft", {
        method: "POST",
        body: JSON.stringify({
          jobId: jobId || null,
          profileId,
          resumeDocumentId: resumeId,
          variantDocumentId: tailoredVariant?.id || null,
          additionalDocumentIds: additionalDocIds,
          senderEmailAccountId: senderAccountId || null,
          toEmail: toEmail || null,
          customAttachmentFilename: tailoredVariant ? null : customFilename || null,
          compressAttachment: tailoredVariant ? false : compressCopy,
          includePortfolio,
        }),
      });
      setEmailApp(res.application);
      setEmailAttachments(res.attachments || []);
      setEmailSubject(res.application.draftSubject || "");
      setEmailBody(res.application.draftMessage || "");
      if (res.application.hrEmail) setToEmail(res.application.hrEmail);
      const count = (res.attachments || []).length || 1;
      setMessage(`Draft prepared (${res.aiProvider}) with ${count} attachment(s) ready. Review and edit before confirming Send.`);
    } catch (err: any) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  const handleSendEmail = async () => {
    if (!emailApp) return;
    if (!emailConfirmed) {
      setError("Please check the explicit Send confirmation box first (FR-049).");
      return;
    }
    setBusy(true);
    setError(null);
    setMessage(null);
    try {
      const res = await apiRequest<any>(`/api/email/applications/${emailApp.id}/send`, {
        method: "POST",
        body: JSON.stringify({
          explicitUserConfirmation: true,
          senderEmailAccountId: senderAccountId || emailApp.senderEmailAccountId,
          toEmail,
          subject: emailSubject,
          body: emailBody,
          additionalDocumentIds: additionalDocIds,
        }),
      });
      if (res.status === "QUEUED") {
        setMessage(
          `Marked as APPLIED & sending (${res.attachedCount || 1} file(s)) in the background — you're free to apply to your next job right away! Any delivery error will show in Application Status & Alerts.`
        );
        setEmailApp(null);
        setEmailAttachments([]);
        setEmailSubject("");
        setEmailBody("");
        setEmailConfirmed(false);
        setToEmail("");
        setTailoredVariant(null);
        await refreshAfterSubmit(res.application?.jobId);
      } else if (res.status === "SUBMITTED") {
        setEmailApp(res.application);
        setMessage(`Email confirmed sent with ${res.attachedCount || 1} file(s) attached! Ref: ${res.confirmationReference}`);
        setTailoredVariant(null);
        await refreshAfterSubmit(res.application?.jobId);
      } else {
        setEmailApp(res.application);
        setError(`Email send failed truthfully (no fake success recorded): ${res.error}`);
      }
    } catch (err: any) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  // === WHATSAPP WORKFLOW ===
  const handleGenerateWhatsApp = async () => {
    if (!profileId || !resumeId) {
      setError("Please manually select both a Professional Profile and a Resume first (BR-001, BR-002).");
      return;
    }
    setBusy(true);
    setError(null);
    setMessage(null);
    try {
      const res = await apiRequest<any>("/api/whatsapp/draft", {
        method: "POST",
        body: JSON.stringify({
          jobId: jobId || null,
          profileId,
          resumeDocumentId: resumeId,
          variantDocumentId: tailoredVariant?.id || null,
          additionalDocumentIds: additionalDocIds,
          hrMobile: hrMobile || null,
          customAttachmentFilename: tailoredVariant ? null : customFilename || null,
          compressAttachment: tailoredVariant ? false : compressCopy,
          includePortfolio,
        }),
      });
      setWaApp(res.application);
      setWaMessage(res.application.draftMessage || "");
      setWaAttachments(res.selectedAttachments || []);
      setMessage("WhatsApp message drafted. Open WhatsApp Web to attach your selected file(s) and press Send.");
    } catch (err: any) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  const normalizeWhatsAppDigits = (phone: string) => {
    const digits = (phone || "").replace(/\D/g, "");
    return digits.length === 10 ? `91${digits}` : digits;
  };

  const buildLiveWhatsAppUrls = (phone: string, text: string) => {
    const digits = normalizeWhatsAppDigits(phone);
    const encoded = encodeURIComponent(text || "");
    const waDesktop = digits
      ? `whatsapp://send?phone=${digits}&text=${encoded}`
      : `whatsapp://send?text=${encoded}`;
    const waMe = digits ? `https://wa.me/${digits}?text=${encoded}` : `https://wa.me/?text=${encoded}`;
    const waWeb = digits
      ? `https://web.whatsapp.com/send?phone=${digits}&text=${encoded}`
      : `https://web.whatsapp.com/send?text=${encoded}`;
    return { digits, waDesktop, waMe, waWeb };
  };

  const trackWhatsAppHandoffOpened = async () => {
    if (!waApp) return;
    setError(null);
    const filesToDownload = effectiveWaAttachments;
    try {
      if (autoDownloadOnWaOpen && filesToDownload.length > 0) {
        downloadFilesSequentially(filesToDownload).catch(() => {});
      }
      await apiRequest<any>(`/api/whatsapp/applications/${waApp.id}/draft`, {
        method: "PUT",
        body: JSON.stringify({
          hrMobile,
          message: waMessage,
          additionalDocumentIds: additionalDocIds,
        }),
      });
      const opened = await apiRequest<ApplicationRecord>(`/api/whatsapp/applications/${waApp.id}/handoff-opened`, {
        method: "POST",
      });
      setWaApp(opened);
      setMessage(
        autoDownloadOnWaOpen && filesToDownload.length > 0
          ? `WhatsApp opened and ${filesToDownload.length} selected file(s) downloaded — drag them into the chat (or use the paperclip), press Send, then click "Mark Submitted".`
          : 'WhatsApp chat opened! Attach your file(s), press Send in WhatsApp, then click "Mark Submitted".'
      );
    } catch (err: any) {
      setError(err.message);
    }
  };

  const handleConfirmWhatsApp = async (sent: boolean) => {
    if (!waApp) return;
    setError(null);
    try {
      const res = await apiRequest<any>(`/api/whatsapp/applications/${waApp.id}/confirm`, {
        method: "POST",
        body: JSON.stringify({
          sent,
          confirmationNotes: sent
            ? `User confirmed pressing Send in WhatsApp with ${effectiveWaAttachments.length || 1} file(s).`
            : "User reported message was not sent.",
        }),
      });
      setWaApp(res.application);
      if (sent) {
        setMessage("Application confirmed as SUBMITTED in Jarvis history! This job is now hidden from Target Job.");
        await refreshAfterSubmit(res.application?.jobId);
      } else {
        setMessage("Application truthfully marked as FAILED / Not Sent.");
      }
    } catch (err: any) {
      setError(err.message);
    }
  };

  // === PLAYWRIGHT CAREER / GOOGLE FORM WORKFLOW ===
  const handleInspectForm = async () => {
    if (!profileId || !resumeId || !targetUrl) {
      setError("Select a Profile, a Resume, and enter a Career Site or Google Form URL first (FR-061).");
      return;
    }
    setBusy(true);
    setError(null);
    setMessage(null);
    setFillResult(null);
    setSubmitResult(null);
    setSubmitApproved(false);
    setInspectShotUrl(null);
    setPreviewShotUrl(null);
    setSubmittedShotUrl(null);

    try {
      const res = await apiRequest<any>("/api/automation/sessions/inspect", {
        method: "POST",
        body: JSON.stringify({
          jobId: jobId || null,
          targetUrl,
          profileId,
          resumeDocumentId: resumeId,
          variantDocumentId: tailoredVariant?.id || null,
          customAttachmentFilename: tailoredVariant ? null : customFilename || null,
          compressAttachment: tailoredVariant ? false : compressCopy,
          includePortfolio,
        }),
      });
      setAutoSession(res.session);
      if (res.session?.id && res.session?.inspectScreenshotKey) {
        fetchAuthorizedBlobUrl(`/api/automation/sessions/${res.session.id}/screenshots/inspect`)
          .then(setInspectShotUrl)
          .catch(() => {});
      }
      if (res.blocked) {
        setMappings([]);
        setError(`PAUSED FOR MANUAL INTERVENTION (${res.blockerType}): ${res.blockerMessage}`);
      } else {
        setMappings(res.proposedMappings || []);
        setMessage(`Form inspected (${res.proposedMappings?.length || 0} fields detected & backend-validated). Review/edit every field below before filling.`);
      }
    } catch (err: any) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  const handleFillAndPreview = async () => {
    if (!autoSession) return;
    setBusy(true);
    setError(null);
    setMessage(null);
    try {
      const approvedValues = mappings.map((m) => ({
        fieldId: m.fieldId,
        value: m.proposedValue ?? "",
      }));
      const res = await apiRequest<any>(`/api/automation/sessions/${autoSession.id}/fill`, {
        method: "POST",
        body: JSON.stringify({ approvedValues }),
      });
      setAutoSession(res.session);
      setFillResult(res);
      if (res.session?.previewScreenshotKey) {
        fetchAuthorizedBlobUrl(`/api/automation/sessions/${res.session.id}/screenshots/preview`)
          .then(setPreviewShotUrl)
          .catch(() => {});
      }
      if (res.blocked) {
        setError(`PAUSED FOR MANUAL INTERVENTION: ${res.session.blockerMessage}`);
      } else {
        setMessage(`Form filled and file '${res.attachedFilename}' attached! Review the preview screenshot below before giving explicit Submit approval.`);
      }
    } catch (err: any) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  const handleApproveAndSubmit = async () => {
    if (!autoSession || !submitApproved) {
      setError("Explicit approval checkbox must be checked before clicking Submit (FR-064 / BR-006).");
      return;
    }
    setBusy(true);
    setError(null);
    try {
      const res = await apiRequest<any>(`/api/automation/sessions/${autoSession.id}/submit`, {
        method: "POST",
        body: JSON.stringify({ explicitUserApproval: true }),
      });
      setAutoSession(res.session);
      setSubmitResult(res);
      if (res.session?.submittedScreenshotKey) {
        fetchAuthorizedBlobUrl(`/api/automation/sessions/${res.session.id}/screenshots/submitted`)
          .then(setSubmittedShotUrl)
          .catch(() => {});
      }
      if (res.status === "SUBMITTED") {
        setMessage(`Application submitted! Confirmation Reference: ${res.confirmationReference}`);
        await refreshAfterSubmit(res.application?.jobId);
      } else {
        setError(`Outcome: ${res.status} — ${res.message}`);
      }
    } catch (err: any) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="space-y-6">
      <div>
        <h2 className="text-2xl font-bold text-white">Jarvis Apply Studio</h2>
        <p className="text-sm text-slate-400">
          Human-in-the-loop application studio: select a target job, role profile, 1 resume, and optional certificates/supporting documents before sending.
        </p>
      </div>

      {/* Explicit Selection Bar (BR-001, BR-002) */}
      <div className="p-5 rounded-2xl bg-slate-900 border border-slate-800 space-y-4">
        <div className="grid grid-cols-1 md:grid-cols-4 gap-3">
          <div>
            <div className="flex items-center justify-between gap-2 mb-1">
              <label className="text-xs text-slate-400">Target Job (optional)</label>
              {appliedJobIds.size > 0 && (
                <label className="inline-flex items-center gap-1 text-[11px] text-slate-400 cursor-pointer">
                  <input
                    type="checkbox"
                    checked={showAppliedJobs}
                    onChange={(e) => setShowAppliedJobs(e.target.checked)}
                  />
                  Show applied ({appliedJobIds.size})
                </label>
              )}
            </div>
            <select
              value={jobId}
              onChange={(e) => handleSelectJob(e.target.value)}
              className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm"
            >
              <option value="">
                {visibleJobs.length === 0 ? "-- No pending jobs --" : "-- Select Saved Job --"}
              </option>
              {visibleJobs.map((j) => (
                <option key={j.id} value={j.id}>
                  {formatJobLabel(j)}
                  {appliedJobIds.has(j.id) ? " (Applied)" : ""}
                </option>
              ))}
            </select>
          </div>

          <div>
            <label className="block text-xs text-cyan-300 font-semibold mb-1">1. Select Profile * (Manual)</label>
            <select
              value={profileId}
              onChange={(e) => handleSelectProfile(e.target.value)}
              className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-cyan-700/60 text-sm"
            >
              <option value="">-- Choose Role Profile --</option>
              {profiles.map((p) => (
                <option key={p.id} value={p.id}>
                  {p.profileName} ({p.experienceCategory})
                </option>
              ))}
            </select>
          </div>

          <div>
            <label className="block text-xs text-cyan-300 font-semibold mb-1">2. Select Resume * (Only 1)</label>
            <select
              value={resumeId}
              onChange={(e) => {
                setResumeId(e.target.value);
                setTailoredVariant(null);
              }}
              className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-cyan-700/60 text-sm"
            >
              <option value="">-- Choose 1 Resume --</option>
              {resumeDocs.map((d) => (
                <option key={d.id} value={d.id}>
                  {d.originalFilename} ({(d.sizeBytes / 1024).toFixed(0)} KB)
                </option>
              ))}
            </select>
            {resumeDocs.length > 0 ? (
              <button
                type="button"
                onClick={() => {
                  if (!resumeId && resumeDocs.length > 0) setResumeId(resumeDocs[0].id);
                  setShowResumeBuilder(true);
                }}
                className="mt-1.5 inline-flex items-center gap-1.5 text-[11px] font-semibold text-violet-300 hover:underline"
              >
                <Wand2 className="w-3.5 h-3.5" /> Build Custom Resume for This Job
              </button>
            ) : (
              <p className="text-[11px] text-amber-400 mt-1">
                No Resume files found.{" "}
                <Link to="/documents" className="underline">
                  Classify in Document Vault
                </Link>
              </p>
            )}
          </div>

          <div>
            <label className="block text-xs text-slate-400 mb-1">App Copy Rename &amp; Options</label>
            <div className="flex items-center gap-2">
              <input
                placeholder="MyName_Company.pdf"
                value={customFilename}
                onChange={(e) => setCustomFilename(e.target.value)}
                className="flex-1 px-2.5 py-2 rounded-xl bg-slate-950 border border-slate-700 text-xs"
              />
              <label className="flex items-center gap-1 text-[11px] text-slate-300 whitespace-nowrap">
                <input type="checkbox" checked={compressCopy} onChange={(e) => setCompressCopy(e.target.checked)} />
                Compress
              </label>
            </div>
            <label className="mt-1.5 flex items-center gap-1.5 text-[11px] text-slate-300">
              <input type="checkbox" checked={includePortfolio} onChange={(e) => setIncludePortfolio(e.target.checked)} />
              Include Profile Portfolio URL (optional)
            </label>
          </div>
        </div>

        {/* Active Custom Tailored Resume Banner */}
        {tailoredVariant && (
          <div className="p-3.5 rounded-xl bg-violet-500/20 border border-violet-700/60 flex flex-wrap items-center justify-between gap-2 text-xs">
            <div className="flex flex-wrap items-center gap-2">
              <Wand2 className="w-4 h-4 text-violet-300 shrink-0" />
              <span className="font-semibold text-white">
                Custom Tailored Resume Active: {tailoredVariant.generatedFilename}
              </span>
              <span className="text-slate-300">
                ({Math.max(1, Math.round(tailoredVariant.sizeBytes / 1024))} KB · Original untouched)
              </span>
            </div>
            <div className="flex flex-wrap items-center gap-1.5">
              <button
                type="button"
                onClick={() =>
                  downloadAuthorizedFile(
                    `/api/documents/variants/${tailoredVariant.id}/download`,
                    tailoredVariant.generatedFilename
                  )
                }
                className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg bg-slate-900 hover:bg-slate-800 text-cyan-300 border border-slate-700 font-semibold"
              >
                <Download className="w-3.5 h-3.5" /> Download PDF
              </button>
              <button
                type="button"
                onClick={() => setShowResumeBuilder(true)}
                className="px-2.5 py-1 rounded-lg bg-slate-900 hover:bg-slate-800 text-violet-300 border border-slate-700 font-semibold"
              >
                Rebuild / Edit
              </button>
              <button
                type="button"
                onClick={() => setTailoredVariant(null)}
                className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg bg-slate-900 hover:bg-slate-800 text-slate-300 border border-slate-700"
                title="Use original resume instead"
              >
                <X className="w-3.5 h-3.5" /> Use Original
              </button>
            </div>
          </div>
        )}

        {/* Categorized Multi-Select Additional Documents (Certificates, Cover Letters, etc. — excludes Resumes) */}
        <div className="pt-3 border-t border-slate-800 space-y-2.5">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div className="flex flex-wrap items-center gap-2">
              <span className="inline-flex items-center gap-1.5 text-xs font-semibold text-slate-200">
                <Paperclip className="w-3.5 h-3.5 text-emerald-400" />
                3. Additional Documents (Optional · Multi-select Certificates / Docs)
              </span>
              <span className="px-2 py-0.5 rounded-full text-[11px] font-medium bg-slate-800 text-slate-300">
                {resumeId ? "1 Resume" : "0 Resumes"}
                {selectedAdditionalDocs.length > 0 ? ` + ${selectedAdditionalDocs.length} Extra` : ""}
              </span>
            </div>
            <Link
              to="/documents"
              className="inline-flex items-center gap-1 text-xs text-cyan-400 hover:underline"
            >
              <FolderOpen className="w-3.5 h-3.5" /> Manage Document Categories
            </Link>
          </div>

          {supportingDocs.length === 0 ? (
            <p className="text-xs text-slate-400">
              No Certificates or supporting documents categorized yet. Open{" "}
              <Link to="/documents" className="text-cyan-400 underline font-medium">
                Document Vault
              </Link>{" "}
              to tag certificate PDFs as <strong>Certificate</strong> so you can multi-select them here alongside your 1 Resume.
            </p>
          ) : (
            <div className="space-y-2.5">
              {SUPPORTING_CATEGORY_ORDER.map(({ key, label }) => {
                const group = supportingDocs.filter((d) => d.documentType === key);
                if (group.length === 0) return null;
                return (
                  <div key={key} className="space-y-1.5">
                    <p className="text-[11px] font-semibold uppercase tracking-wide text-slate-400">
                      {label} ({group.length})
                    </p>
                    <div className="flex flex-wrap gap-2">
                      {group.map((doc) => {
                        const checked = additionalDocIds.includes(doc.id);
                        return (
                          <button
                            type="button"
                            key={doc.id}
                            onClick={() => toggleAdditionalDoc(doc.id)}
                            className={`inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl text-xs border transition ${
                              checked
                                ? "bg-emerald-500/20 border-emerald-700/60 text-emerald-200 font-semibold"
                                : "bg-slate-950 border-slate-700 text-slate-300 hover:border-slate-500"
                            }`}
                          >
                            <input
                              type="checkbox"
                              readOnly
                              checked={checked}
                              className="pointer-events-none"
                            />
                            <span>{doc.originalFilename}</span>
                            <span className="text-[10px] text-slate-400">
                              ({(doc.sizeBytes / 1024).toFixed(0)} KB)
                            </span>
                          </button>
                        );
                      })}
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </div>
      </div>

      {/* Channel Tabs */}
      <div className="flex flex-wrap gap-2 border-b border-slate-800 pb-3">
        <button onClick={() => setTab("email")} className={`inline-flex items-center gap-2 px-4 py-2 rounded-xl text-xs font-semibold ${tab === "email" ? "bg-cyan-500/20 text-cyan-300 border border-cyan-500/40" : "bg-slate-900 text-slate-400 border border-slate-800"}`}>
          <Mail className="w-4 h-4" /> Email Application
        </button>
        <button onClick={() => setTab("whatsapp")} className={`inline-flex items-center gap-2 px-4 py-2 rounded-xl text-xs font-semibold ${tab === "whatsapp" ? "bg-emerald-500/20 text-emerald-300 border border-emerald-500/40" : "bg-slate-900 text-slate-400 border border-slate-800"}`}>
          <MessageCircle className="w-4 h-4" /> WhatsApp Handoff
        </button>
        <button onClick={() => setTab("automation")} className={`inline-flex items-center gap-2 px-4 py-2 rounded-xl text-xs font-semibold ${tab === "automation" ? "bg-violet-500/20 text-violet-300 border border-violet-500/40" : "bg-slate-900 text-slate-400 border border-slate-800"}`}>
          <Globe className="w-4 h-4" /> Career Sites &amp; Google Forms (Playwright)
        </button>
      </div>

      {message && <div className="p-3.5 rounded-xl bg-emerald-950/60 border border-emerald-700/60 text-emerald-200 text-sm">{message}</div>}
      {error && <div className="p-3.5 rounded-xl bg-rose-950/60 border border-rose-700/60 text-rose-200 text-sm">{error}</div>}

      {/* === TAB 1: EMAIL === */}
      {tab === "email" && (
        <div className="space-y-4">
          <div className="p-5 rounded-2xl bg-slate-900 border border-slate-800 space-y-3">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <h3 className="font-semibold text-white text-sm">Connected Sender Email Accounts (FR-045, BR-003)</h3>
              <div className="flex flex-wrap gap-2 items-center">
                <button onClick={handleConnectGmail} className="px-3 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-xs font-semibold text-cyan-300">
                  Connect Gmail (OAuth2)
                </button>
                <button onClick={() => setShowSmtpForm(!showSmtpForm)} className="inline-flex items-center gap-1 px-3 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-xs font-semibold text-slate-200">
                  <Plus className="w-3.5 h-3.5" /> Connect SMTP Account
                </button>
                <JsonInputPanel
                  title="Connect SMTP Account(s) via JSON"
                  buttonLabel="SMTP JSON"
                  applyLabel="Connect SMTP JSON"
                  sampleJson={[
                    {
                      emailAddress: "your-email@gmail.com",
                      displayName: "Java Role Gmail",
                      smtpHost: "smtp.gmail.com",
                      smtpPort: 587,
                      smtpPassword: "your-16-char-app-password",
                    },
                  ]}
                  onApply={async (parsed) => {
                    const items = Array.isArray(parsed) ? parsed : [parsed];
                    for (const item of items) {
                      await apiRequest("/api/email/accounts/smtp", { method: "POST", body: JSON.stringify(item) });
                    }
                    setMessage(`Connected ${items.length} SMTP account(s) via JSON (encrypted with AES-256-GCM).`);
                    await loadBase();
                  }}
                />
              </div>
            </div>

            {showSmtpForm && (
              <form onSubmit={handleConnectSmtp} className="p-4 rounded-xl bg-slate-950 border border-slate-700 grid grid-cols-1 sm:grid-cols-3 gap-2.5">
                <input required type="email" placeholder="Sender Email *" value={smtpForm.emailAddress} onChange={(e) => setSmtpForm({ ...smtpForm, emailAddress: e.target.value })} className="px-3 py-2 rounded-lg bg-slate-900 border border-slate-700 text-xs" />
                <input required placeholder="SMTP Host (e.g. smtp.gmail.com)" value={smtpForm.smtpHost} onChange={(e) => setSmtpForm({ ...smtpForm, smtpHost: e.target.value })} className="px-3 py-2 rounded-lg bg-slate-900 border border-slate-700 text-xs" />
                <input required type="number" placeholder="Port (587)" value={smtpForm.smtpPort} onChange={(e) => setSmtpForm({ ...smtpForm, smtpPort: Number(e.target.value) })} className="px-3 py-2 rounded-lg bg-slate-900 border border-slate-700 text-xs" />
                <input required type="password" placeholder="SMTP App Password (AES-256 encrypted)" value={smtpForm.smtpPassword} onChange={(e) => setSmtpForm({ ...smtpForm, smtpPassword: e.target.value })} className="sm:col-span-2 px-3 py-2 rounded-lg bg-slate-900 border border-slate-700 text-xs" />
                <button type="submit" className="px-3 py-2 rounded-lg bg-cyan-600 text-white text-xs font-semibold">Save Account</button>
              </form>
            )}

            <div className="flex flex-wrap gap-2">
              {emailAccounts.length === 0 ? (
                <p className="text-xs text-slate-400">No sender accounts connected yet. You can still draft emails and connect an account before sending.</p>
              ) : (
                emailAccounts.map((acc) => (
                  <div key={acc.id} className={`flex items-center gap-2 px-3 py-2 rounded-xl border text-xs ${senderAccountId === acc.id ? "bg-cyan-950/40 border-cyan-500 text-cyan-200" : "bg-slate-950 border-slate-800 text-slate-300"}`}>
                    <button onClick={() => setSenderAccountId(acc.id)} className="font-semibold">
                      {acc.emailAddress} ({acc.provider})
                    </button>
                    {acc.provider === "SMTP" && (
                      <button
                        type="button"
                        onClick={async () => {
                          const next = acc.replyWatchEnabled === false;
                          await apiRequest(`/api/email/accounts/${acc.id}/reply-watch?enabled=${next}`, { method: "PATCH" });
                          setMessage(`Employer reply watcher ${next ? "enabled" : "paused"} for ${acc.emailAddress}.`);
                          await loadBase();
                        }}
                        className={`px-2 py-0.5 rounded-full text-[10px] font-semibold border transition ${
                          acc.replyWatchEnabled !== false
                            ? "bg-emerald-500/20 text-emerald-300 border-emerald-700/50"
                            : "bg-slate-800 text-slate-400 border-slate-700"
                        }`}
                        title="Toggle automatic inbox monitoring for employer replies"
                      >
                        {acc.replyWatchEnabled !== false ? "Replies: ON" : "Replies: OFF"}
                      </button>
                    )}
                    <button
                      onClick={async () => { await apiRequest(`/api/email/accounts/${acc.id}`, { method: "DELETE" }); await loadBase(); }}
                      className="text-slate-500 hover:text-rose-400"
                      title="Disconnect"
                    >
                      <Trash2 className="w-3.5 h-3.5" />
                    </button>
                  </div>
                ))
              )}
            </div>
          </div>

          <div className="p-5 rounded-2xl bg-slate-900 border border-slate-800 space-y-4">
            <div className="flex flex-wrap items-center justify-between gap-3">
              <div className="flex-1 min-w-[220px]">
                <label className="block text-xs text-slate-400 mb-1">Recipient HR Email</label>
                <input type="email" value={toEmail} onChange={(e) => setToEmail(e.target.value)} placeholder="hr@company.com" className="w-full px-3.5 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm" />
              </div>
              <button onClick={handleGenerateEmailDraft} disabled={busy} className="mt-5 inline-flex items-center gap-2 px-5 py-2.5 rounded-xl bg-gradient-to-r from-cyan-500 to-blue-600 text-white text-sm font-semibold disabled:opacity-50">
                <Sparkles className="w-4 h-4" /> {busy ? "Drafting..." : "Generate Tailored Email Draft"}
              </button>
            </div>

            {emailApp && (
              <div className="space-y-4 pt-4 border-t border-slate-800">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div className="flex flex-wrap items-center gap-2">
                    <StatusBadge value={emailApp.status} />
                    <StatusBadge value={emailApp.channelState} />
                  </div>
                  <Link to={`/applications/${emailApp.id}`} className="text-xs text-cyan-400 hover:underline">View Record</Link>
                </div>

                {/* Files Attached to Outgoing Email */}
                <div className="p-3.5 rounded-xl bg-slate-950 border border-slate-800 space-y-2">
                  <p className="text-xs font-semibold text-slate-200 inline-flex items-center gap-1.5">
                    <Paperclip className="w-3.5 h-3.5 text-cyan-400" />
                    Files Automatically Attached to This Email ({effectiveEmailAttachments.length})
                  </p>
                  <div className="flex flex-wrap gap-2">
                    {effectiveEmailAttachments.map((att) => (
                      <div
                        key={att.id + (att.variantId || "")}
                        className="inline-flex items-center gap-2 px-3 py-1.5 rounded-lg bg-slate-900 border border-slate-700 text-xs"
                      >
                        <FileText className={`w-3.5 h-3.5 ${att.primary ? "text-cyan-400" : "text-emerald-400"}`} />
                        <span className="font-medium text-white">{att.filename}</span>
                        <span className="px-1.5 py-0.5 rounded bg-slate-800 text-[10px] font-semibold text-slate-300">
                          {CATEGORY_LABELS[att.documentType] || att.documentType}
                        </span>
                      </div>
                    ))}
                  </div>
                </div>

                <div>
                  <label className="block text-xs text-slate-400 mb-1">Subject (Editable)</label>
                  <input value={emailSubject} onChange={(e) => setEmailSubject(e.target.value)} className="w-full px-3.5 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm" />
                </div>
                <div>
                  <label className="block text-xs text-slate-400 mb-1">Email Body (Editable)</label>
                  <textarea rows={8} value={emailBody} onChange={(e) => setEmailBody(e.target.value)} className="w-full px-3.5 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm font-mono" />
                </div>

                <div className="p-4 rounded-xl bg-amber-950/30 border border-amber-700/50 space-y-3">
                  <label className="flex items-start gap-2.5 text-xs text-amber-200 cursor-pointer">
                    <input type="checkbox" checked={emailConfirmed} onChange={(e) => setEmailConfirmed(e.target.checked)} className="mt-0.5" />
                    <span>
                      I have reviewed the recipient (<strong>{toEmail || "unset"}</strong>), sender account, subject, body, and{" "}
                      <strong>{effectiveEmailAttachments.length} attached file(s)</strong> (
                      {effectiveEmailAttachments.map((a) => a.filename).join(", ")}), and I explicitly authorize Jarvis to send this email now (FR-049 / AC-007).
                    </span>
                  </label>
                  <button
                    onClick={handleSendEmail}
                    disabled={busy || !emailConfirmed || emailApp.status === "SUBMITTED"}
                    className="inline-flex items-center gap-2 px-5 py-2.5 rounded-xl bg-emerald-600 hover:bg-emerald-500 text-white text-sm font-semibold disabled:opacity-40"
                  >
                    <Send className="w-4 h-4" /> Confirm &amp; Send Email
                  </button>
                </div>
              </div>
            )}
          </div>
        </div>
      )}

      {/* === TAB 2: WHATSAPP (CLEAN UI, NO LONG URL) === */}
      {tab === "whatsapp" && (
        <div className="p-5 rounded-2xl bg-slate-900 border border-slate-800 space-y-5">
          <div className="flex flex-wrap items-end justify-between gap-3">
            <div className="flex-1 min-w-[220px]">
              <label className="block text-xs text-slate-400 mb-1">HR WhatsApp Mobile (with country code)</label>
              <input
                value={hrMobile}
                onChange={(e) => setHrMobile(e.target.value)}
                placeholder="+91 98765 43210"
                className="w-full px-3.5 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm"
              />
            </div>
            <button
              onClick={handleGenerateWhatsApp}
              disabled={busy}
              className="inline-flex items-center gap-2 px-5 py-2.5 rounded-xl bg-emerald-600 hover:bg-emerald-500 text-white text-sm font-semibold disabled:opacity-50"
            >
              <Sparkles className="w-4 h-4" /> {busy ? "Drafting..." : "Generate WhatsApp Message"}
            </button>
          </div>

          {waApp && (
            <div className="space-y-4 pt-4 border-t border-slate-800">
              {/* Clean Status Header */}
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div className="flex items-center gap-2">
                  <StatusBadge value={waApp.status} />
                  <StatusBadge value={waApp.channelState} />
                </div>
                <Link to={`/applications/${waApp.id}`} className="text-xs text-cyan-400 hover:underline">
                  View Record
                </Link>
              </div>

              {/* Message Box */}
              <div className="space-y-1.5">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <label className="text-xs font-medium text-slate-400">Personalized WhatsApp Message (Editable)</label>
                  <div className="flex items-center gap-1.5">
                    {hrMobile && (
                      <button
                        type="button"
                        onClick={() => {
                          navigator.clipboard?.writeText(normalizeWhatsAppDigits(hrMobile));
                          setMessage("HR WhatsApp number copied!");
                        }}
                        className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg bg-slate-800 hover:bg-slate-700 text-xs text-slate-300"
                      >
                        <Copy className="w-3.5 h-3.5" /> Copy Number
                      </button>
                    )}
                    <button
                      type="button"
                      onClick={() => {
                        navigator.clipboard?.writeText(waMessage);
                        setMessage("WhatsApp message copied to clipboard!");
                      }}
                      className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg bg-slate-800 hover:bg-slate-700 text-xs text-slate-300"
                    >
                      <Copy className="w-3.5 h-3.5" /> Copy Text
                    </button>
                  </div>
                </div>
                <textarea
                  rows={4}
                  value={waMessage}
                  onChange={(e) => setWaMessage(e.target.value)}
                  className="w-full px-3.5 py-2.5 rounded-xl bg-slate-950 border border-slate-700 text-sm leading-relaxed"
                />
              </div>

              {/* Selected Resume & Certificates Ready to Attach */}
              <div className="p-4 rounded-xl bg-slate-950 border border-slate-800 space-y-3">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <span className="inline-flex items-center gap-1.5 text-xs font-semibold text-white">
                    <Paperclip className="w-4 h-4 text-emerald-400" />
                    Selected Files to Attach ({effectiveWaAttachments.length})
                  </span>
                  {effectiveWaAttachments.length > 1 && (
                    <button
                      type="button"
                      onClick={() => downloadFilesSequentially(effectiveWaAttachments)}
                      className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-xs font-semibold text-emerald-300"
                    >
                      <Download className="w-3.5 h-3.5" /> Download All ({effectiveWaAttachments.length})
                    </button>
                  )}
                </div>

                <div className="flex flex-wrap gap-2">
                  {effectiveWaAttachments.map((att) => (
                    <button
                      type="button"
                      key={att.id + (att.variantId || "")}
                      onClick={() => downloadAuthorizedFile(att.downloadPath, att.filename)}
                      className="inline-flex items-center gap-2 px-3 py-1.5 rounded-lg bg-slate-900 hover:bg-slate-800 border border-slate-700 text-xs transition"
                      title="Click to download this file"
                    >
                      <Download className={`w-3.5 h-3.5 ${att.primary ? "text-cyan-400" : "text-emerald-400"}`} />
                      <span className="font-medium text-white">{att.filename}</span>
                      <span className="px-1.5 py-0.5 rounded bg-slate-800 text-[10px] font-semibold text-slate-300">
                        {CATEGORY_LABELS[att.documentType] || att.documentType}
                      </span>
                    </button>
                  ))}
                </div>

                <label className="flex items-center gap-2 text-xs text-slate-300 cursor-pointer pt-1">
                  <input
                    type="checkbox"
                    checked={autoDownloadOnWaOpen}
                    onChange={(e) => setAutoDownloadOnWaOpen(e.target.checked)}
                  />
                  Auto-download selected file(s) when opening WhatsApp (only needed if you created a renamed/compressed copy)
                </label>

                <div className="flex flex-wrap items-center gap-2 pt-2 border-t border-slate-800">
                  {(() => {
                    const { digits, waDesktop, waWeb } = buildLiveWhatsAppUrls(hrMobile, waMessage);
                    const validPhone = digits.length >= 10;
                    return (
                      <>
                        <a
                          href={validPhone ? waWeb : undefined}
                          target="jarvis_whatsapp_web"
                          onClick={(e) => {
                            if (!validPhone) {
                              e.preventDefault();
                              setError("Enter a valid 10+ digit HR WhatsApp mobile number first.");
                              return;
                            }
                            trackWhatsAppHandoffOpened();
                          }}
                          className="inline-flex items-center gap-2 px-4 py-2 rounded-xl bg-emerald-600 hover:bg-emerald-500 text-white text-xs font-semibold"
                          title="Opens in a named Jarvis WhatsApp Web tab"
                        >
                          <ExternalLink className="w-4 h-4" /> Step 1: Open WhatsApp Web
                        </a>
                        <a
                          href={validPhone ? waDesktop : undefined}
                          onClick={(e) => {
                            if (!validPhone) {
                              e.preventDefault();
                              setError("Enter a valid 10+ digit HR WhatsApp mobile number first.");
                              return;
                            }
                            trackWhatsAppHandoffOpened();
                          }}
                          className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-slate-800 hover:bg-slate-700 text-emerald-300 border border-slate-700 text-xs font-semibold"
                          title="Opens directly in WhatsApp Desktop app if installed"
                        >
                          <ExternalLink className="w-3.5 h-3.5" /> Desktop App
                        </a>
                      </>
                    );
                  })()}
                  <button
                    type="button"
                    onClick={() => handleConfirmWhatsApp(true)}
                    disabled={waApp.status === "SUBMITTED"}
                    className="inline-flex items-center gap-2 px-4 py-2 rounded-xl bg-cyan-600 hover:bg-cyan-500 text-white text-xs font-semibold disabled:opacity-40"
                  >
                    <CheckCircle2 className="w-4 h-4" /> Step 2: Mark Submitted
                  </button>
                  <button
                    type="button"
                    onClick={() => handleConfirmWhatsApp(false)}
                    className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-rose-950/60 hover:bg-rose-900/60 text-rose-200 text-xs font-semibold border border-rose-800/50"
                  >
                    Not Sent
                  </button>
                </div>

                <p className="text-[11px] text-slate-400">
                  Tip: Close any manually opened WhatsApp Web tab once and let <strong>Step 1: Open WhatsApp Web</strong> open it. Attach your Resume/Certificates via the paperclip in WhatsApp, press Send, then click <strong>Step 2: Mark Submitted</strong>.
                </p>
              </div>
            </div>
          )}
        </div>
      )}

      {/* === TAB 3: CAREER WEBSITES & GOOGLE FORMS (PLAYWRIGHT) === */}
      {tab === "automation" && (
        <div className="space-y-4">
          <div className="p-5 rounded-2xl bg-slate-900 border border-slate-800 space-y-3">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <h3 className="font-semibold text-white text-sm">Career Site / Google Form Inspector (Playwright)</h3>
              <div className="flex flex-wrap gap-2 text-xs">
                <button
                  type="button"
                  onClick={() => setTargetUrl("http://localhost:8080/demo-portal/career-form")}
                  className="px-2.5 py-1 rounded-lg bg-slate-800 hover:bg-slate-700 text-cyan-300"
                >
                  Load Local Demo Career Form
                </button>
                <button
                  type="button"
                  onClick={() => setTargetUrl("http://localhost:8080/demo-portal/captcha-demo")}
                  className="px-2.5 py-1 rounded-lg bg-slate-800 hover:bg-slate-700 text-amber-300"
                >
                  Test CAPTCHA Pause Demo
                </button>
              </div>
            </div>

            <div className="flex flex-col sm:flex-row gap-3">
              <input
                type="url"
                value={targetUrl}
                onChange={(e) => setTargetUrl(e.target.value)}
                placeholder="https://company.com/careers/apply or https://docs.google.com/forms/..."
                className="flex-1 px-3.5 py-2.5 rounded-xl bg-slate-950 border border-slate-700 text-sm"
              />
              <button onClick={handleInspectForm} disabled={busy} className="inline-flex items-center justify-center gap-2 px-5 py-2.5 rounded-xl bg-violet-600 hover:bg-violet-500 text-white text-sm font-semibold disabled:opacity-50">
                <Globe className="w-4 h-4" /> {busy ? "Inspecting..." : "Step 1: Inspect & Map Fields"}
              </button>
            </div>
          </div>

          {autoSession?.status === "PAUSED_MANUAL_INTERVENTION" && (
            <div className="p-5 rounded-2xl bg-rose-950/50 border border-rose-700 flex items-start gap-3">
              <ShieldAlert className="w-6 h-6 text-rose-400 shrink-0 mt-0.5" />
              <div className="space-y-1">
                <h4 className="font-bold text-rose-200 text-sm">Automation Paused for Manual Intervention ({autoSession.blockerType})</h4>
                <p className="text-xs text-rose-200/90">{autoSession.blockerMessage}</p>
                <a href={autoSession.targetUrl} target="_blank" rel="noreferrer" className="inline-flex items-center gap-1 text-xs text-cyan-300 underline pt-1">
                  Open Career URL Manually <ExternalLink className="w-3.5 h-3.5" />
                </a>
              </div>
            </div>
          )}

          {mappings.length > 0 && (
            <div className="p-5 rounded-2xl bg-slate-900 border border-slate-800 space-y-4">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <h4 className="font-semibold text-white text-sm">Step 2: Review Backend-Validated Field Mappings (FR-060)</h4>
                <div className="flex items-center gap-2">
                  <JsonInputPanel
                    title="Bulk Override Form Field Values via JSON"
                    buttonLabel="Fields JSON"
                    applyLabel="Apply Field Overrides"
                    sampleJson={Object.fromEntries(mappings.map((m) => [m.fieldId, m.proposedValue || ""]))}
                    onApply={(parsed) => {
                      const next = mappings.map((m) => {
                        if (Array.isArray(parsed)) {
                          const found = parsed.find((x: any) => x.fieldId === m.fieldId);
                          return found ? { ...m, proposedValue: found.value ?? found.proposedValue, needsUserInput: false } : m;
                        }
                        if (parsed && Object.prototype.hasOwnProperty.call(parsed, m.fieldId)) {
                          return { ...m, proposedValue: String(parsed[m.fieldId] ?? ""), needsUserInput: false };
                        }
                        return m;
                      });
                      setMappings(next);
                      setMessage("Applied JSON overrides to form field mappings.");
                    }}
                  />
                  <button onClick={handleFillAndPreview} disabled={busy} className="px-4 py-2 rounded-xl bg-cyan-600 hover:bg-cyan-500 text-white text-xs font-semibold disabled:opacity-50">
                    {busy ? "Filling..." : "Fill Form & Generate Preview"}
                  </button>
                </div>
              </div>
              <div className="space-y-2.5">
                {mappings.map((m, idx) => (
                  <div key={m.fieldId} className={`p-3 rounded-xl border grid grid-cols-1 md:grid-cols-12 gap-2 items-center text-xs ${m.needsUserInput ? "bg-amber-950/20 border-amber-700/50" : "bg-slate-950 border-slate-800"}`}>
                    <div className="md:col-span-4">
                      <p className="font-semibold text-white">
                        {m.label} {m.required && <span className="text-rose-400">*</span>}
                      </p>
                      <p className="text-[11px] text-slate-400">Type: {m.type} · Source: {m.sourceField}</p>
                    </div>
                    <div className="md:col-span-5">
                      {m.type === "file" ? (
                        <span className="text-emerald-300 font-medium">Will attach selected resume / application copy</span>
                      ) : (
                        <input
                          value={m.proposedValue || ""}
                          onChange={(e) => {
                            const next = [...mappings];
                            next[idx] = { ...next[idx], proposedValue: e.target.value, needsUserInput: false };
                            setMappings(next);
                          }}
                          placeholder="Enter value manually..."
                          className="w-full px-3 py-1.5 rounded-lg bg-slate-900 border border-slate-700 text-xs"
                        />
                      )}
                    </div>
                    <div className="md:col-span-3 text-[11px] text-slate-400">
                      {m.needsUserInput ? <span className="text-amber-300 inline-flex items-center gap-1"><AlertTriangle className="w-3.5 h-3.5" /> {m.validationNote}</span> : <span className="text-emerald-400">Validated</span>}
                    </div>
                  </div>
                ))}
              </div>
            </div>
          )}

          {/* Post-Fill Visual Preview & Approval Gate (FR-063, FR-064, AC-009) */}
          {fillResult && !fillResult.blocked && (
            <div className="p-5 rounded-2xl bg-slate-900 border border-amber-700/60 space-y-4">
              <div className="flex items-center justify-between">
                <div>
                  <h4 className="font-bold text-white">Step 3: Preview Filled Form &amp; Explicit Approval Gate (FR-063, FR-064)</h4>
                  <p className="text-xs text-slate-400">Attached file copy: <strong className="text-emerald-300">{fillResult.attachedFilename}</strong></p>
                </div>
                <StatusBadge value={autoSession?.status || "FILLED_AWAITING_APPROVAL"} />
              </div>

              {previewShotUrl && (
                <div className="rounded-xl overflow-hidden border border-slate-700 max-h-[420px] overflow-y-auto bg-slate-950">
                  <img src={previewShotUrl} alt="Filled Form Preview" className="w-full" />
                </div>
              )}

              <div className="p-4 rounded-xl bg-amber-950/30 border border-amber-700/50 space-y-3">
                <label className="flex items-start gap-2.5 text-xs text-amber-200 cursor-pointer">
                  <input type="checkbox" checked={submitApproved} onChange={(e) => setSubmitApproved(e.target.checked)} className="mt-0.5" />
                  <span>
                    I have visually verified the completed form fields and attached resume copy above, and I explicitly approve Jarvis clicking the final Submit button (BR-006 / AC-009).
                  </span>
                </label>
                <button
                  onClick={handleApproveAndSubmit}
                  disabled={busy || !submitApproved || autoSession?.status === "SUBMITTED"}
                  className="inline-flex items-center gap-2 px-5 py-2.5 rounded-xl bg-emerald-600 hover:bg-emerald-500 text-white text-sm font-semibold disabled:opacity-40"
                >
                  <CheckCircle2 className="w-4 h-4" /> {busy ? "Submitting..." : "Approve & Submit Application"}
                </button>
              </div>
            </div>
          )}

          {submitResult && submittedShotUrl && (
            <div className="p-5 rounded-2xl bg-slate-900 border border-emerald-700/60 space-y-3">
              <div className="flex items-center justify-between">
                <h4 className="font-bold text-emerald-300 text-sm">Post-Submission Evidence ({submitResult.status})</h4>
                {submitResult.application?.id && (
                  <Link to={`/applications/${submitResult.application.id}`} className="text-xs text-cyan-400 underline">
                    Open Tracked Application Record
                  </Link>
                )}
              </div>
              <img src={submittedShotUrl} alt="Post Submit Screenshot" className="w-full rounded-xl border border-slate-700" />
            </div>
          )}

          {inspectShotUrl && !previewShotUrl && (
            <div className="p-4 rounded-2xl bg-slate-900 border border-slate-800 space-y-2">
              <p className="text-xs font-semibold text-slate-300">Inspected Page Screenshot</p>
              <img src={inspectShotUrl} alt="Inspected Page" className="w-full max-h-[380px] object-contain rounded-xl border border-slate-800 bg-slate-950" />
            </div>
          )}
        </div>
      )}

      <ResumeBuilderModal
        isOpen={showResumeBuilder}
        onClose={() => setShowResumeBuilder(false)}
        resumeDoc={selectedResumeDoc}
        selectedJob={selectedJobRecord}
        profileId={profileId}
        includePortfolio={includePortfolio}
        onSaved={(variant) => {
          setTailoredVariant(variant);
          setMessage(
            `Custom JD-tailored resume "${variant.generatedFilename}" saved (${Math.max(1, Math.round(variant.sizeBytes / 1024))} KB) and selected for this application!`
          );
          loadBase().catch(() => {});
        }}
      />
    </div>
  );
};
