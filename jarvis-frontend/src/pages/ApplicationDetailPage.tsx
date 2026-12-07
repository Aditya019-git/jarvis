import React, { useEffect, useState } from "react";
import { useParams, Link } from "react-router-dom";
import {
  ArrowLeft,
  Download,
  ExternalLink,
  Check,
  FileCheck2,
  MailOpen,
  Sparkles,
  Send,
  ChevronDown,
  ChevronUp,
  RefreshCw,
} from "lucide-react";
import { apiRequest, downloadAuthorizedFile } from "../api/client";
import { ApplicationRecord, ApplicationReplyRecord, ConnectedEmailAccount } from "../types";
import { StatusBadge } from "../components/StatusBadge";

export const ApplicationDetailPage: React.FC = () => {
  const { id } = useParams();
  const [detail, setDetail] = useState<{
    application: ApplicationRecord;
    submissions: any[];
    documents: any[];
    replies?: ApplicationReplyRecord[];
  } | null>(null);
  const [emailAccounts, setEmailAccounts] = useState<ConnectedEmailAccount[]>([]);
  const [status, setStatus] = useState("");
  const [notes, setNotes] = useState("");
  const [followUpAt, setFollowUpAt] = useState("");
  const [message, setMessage] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  // Reply viewer & AI Reply Composer state
  const [expandedReplyId, setExpandedReplyId] = useState<string | null>(null);
  const [syncingReplies, setSyncingReplies] = useState(false);
  const [activeDraftReplyId, setActiveDraftReplyId] = useState<string | null>(null);
  const [replyInstruction, setReplyInstruction] = useState("");
  const [replySenderId, setReplySenderId] = useState("");
  const [replyToEmail, setReplyToEmail] = useState("");
  const [replySubject, setReplySubject] = useState("");
  const [replyBody, setReplyBody] = useState("");
  const [replyConfirmed, setReplyConfirmed] = useState(false);
  const [replyBusy, setReplyBusy] = useState(false);
  const [retryingEmail, setRetryingEmail] = useState(false);

  const load = async () => {
    const [res, accs] = await Promise.all([
      apiRequest<any>(`/api/applications/${id}`),
      apiRequest<ConnectedEmailAccount[]>("/api/email/accounts").catch(() => []),
    ]);
    setDetail(res);
    setEmailAccounts(accs);
    setStatus(res.application.status);
    setNotes(res.application.notes || "");
    setFollowUpAt(res.application.followUpAt || "");
  };

  useEffect(() => {
    if (id) load().catch((e) => setError(e.message));
  }, [id]);

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    await apiRequest(`/api/applications/${id}`, {
      method: "PATCH",
      body: JSON.stringify({ status, notes, followUpAt: followUpAt || null }),
    });
    setMessage("Application metadata updated.");
    await load();
  };

  const handleCheckReplies = async () => {
    setSyncingReplies(true);
    setError(null);
    setMessage(null);
    try {
      const res = await apiRequest<{ checkedAccounts: number; newRepliesCount: number; accounts: any[] }>(
        "/api/notifications/sync-replies",
        { method: "POST" }
      );
      const firstErr = res.accounts?.find((a) => a.status === "ERROR")?.error;
      if (firstErr) setError(firstErr);
      else if (res.newRepliesCount > 0) setMessage(`Found ${res.newRepliesCount} new employer reply(ies)!`);
      else setMessage(`Checked ${res.checkedAccounts} inbox(es) — no new replies yet.`);
      await load();
    } catch (err: any) {
      setError(err.message);
    } finally {
      setSyncingReplies(false);
    }
  };

  const handleMarkReplyRead = async (replyId: string) => {
    await apiRequest(`/api/notifications/replies/${replyId}/read`, { method: "PATCH" }).catch(() => {});
    await load();
  };

  const handleDraftAiReply = async (reply: ApplicationReplyRecord, customInstruction = "") => {
    if (!id) return;
    setReplyBusy(true);
    setError(null);
    setMessage(null);
    setReplyConfirmed(false);
    try {
      const res = await apiRequest<any>(
        `/api/notifications/applications/${id}/replies/${reply.id}/draft-reply`,
        {
          method: "POST",
          body: JSON.stringify({ userInstruction: customInstruction || null }),
        }
      );
      setActiveDraftReplyId(reply.id);
      setReplyToEmail(res.toEmail || reply.fromEmail);
      setReplySenderId(res.senderEmailAccountId || emailAccounts[0]?.id || "");
      setReplySubject(res.subject || `Re: ${reply.subject || ""}`);
      setReplyBody(res.body || "");
      setMessage(`AI reply drafted (${res.aiProvider}). Review and edit carefully before confirming Send.`);
    } catch (err: any) {
      setError(err.message);
    } finally {
      setReplyBusy(false);
    }
  };

  const handleSendReply = async (replyId: string) => {
    if (!id || !replyConfirmed) {
      setError("Please check the explicit Send confirmation box first.");
      return;
    }
    setReplyBusy(true);
    setError(null);
    setMessage(null);
    try {
      const res = await apiRequest<any>(
        `/api/notifications/applications/${id}/replies/${replyId}/send-reply`,
        {
          method: "POST",
          body: JSON.stringify({
            explicitUserConfirmation: true,
            senderEmailAccountId: replySenderId,
            toEmail: replyToEmail,
            subject: replySubject,
            body: replyBody,
          }),
        }
      );
      if (res.status === "SENT") {
        setMessage(`Threaded reply sent to ${replyToEmail}! Ref: ${res.confirmationReference}`);
        setActiveDraftReplyId(null);
        setReplyInstruction("");
        setReplyConfirmed(false);
        await load();
      } else {
        setError(`Reply send failed: ${res.error}`);
      }
    } catch (err: any) {
      setError(err.message);
    } finally {
      setReplyBusy(false);
    }
  };

  const handleRetryFailedEmail = async () => {
    if (!detail) return;
    const targetApp = detail.application;
    setRetryingEmail(true);
    setError(null);
    setMessage(null);
    try {
      const res = await apiRequest<any>(`/api/email/applications/${targetApp.id}/send`, {
        method: "POST",
        body: JSON.stringify({
          explicitUserConfirmation: true,
          senderEmailAccountId: targetApp.senderEmailAccountId,
          toEmail: targetApp.hrEmail,
          subject: targetApp.draftSubject,
          body: targetApp.draftMessage,
        }),
      });
      setMessage(
        res.message ||
          "Email re-queued and marked as APPLIED — delivering in the background. Refresh in a few seconds to confirm."
      );
      await load();
    } catch (err: any) {
      setError(err.message);
    } finally {
      setRetryingEmail(false);
    }
  };

  if (!detail) return <div className="p-8 text-slate-400">Loading application detail...</div>;
  const app = detail.application;
  const replies = detail.replies || [];

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <Link to="/applications" className="inline-flex items-center gap-1.5 text-xs text-cyan-400 hover:underline mb-2">
            <ArrowLeft className="w-3.5 h-3.5" /> Back to Applications
          </Link>
          <h2 className="text-2xl font-bold text-white">{app.jobTitle} @ {app.companyName}</h2>
          <p className="text-xs text-slate-400 mt-0.5">Application ID: {app.id}</p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          {app.hasUnreadReply && <StatusBadge value="NEW_REPLY" />}
          <StatusBadge value={app.channelState} />
          <StatusBadge value={app.status} />
        </div>
      </div>

      {message && <div className="p-3 rounded-xl bg-emerald-950/60 border border-emerald-700/60 text-emerald-200 text-sm">{message}</div>}
      {error && <div className="p-3 rounded-xl bg-rose-950/60 border border-rose-700/60 text-rose-200 text-sm">{error}</div>}

      {app.applicationMethod === "EMAIL" && app.status === "APPLIED" && app.channelState === "USER_CLICKED_SEND" && (
        <div className="p-4 rounded-xl bg-sky-950/40 border border-sky-700/60 flex flex-wrap items-center justify-between gap-3">
          <div className="text-xs text-sky-200 space-y-0.5">
            <p className="font-semibold text-white">Email marked APPLIED — delivering in background</p>
            <p>Jarvis is uploading your attachments via your email provider. Once confirmed, status updates automatically to SUBMITTED.</p>
          </div>
          <button
            type="button"
            onClick={() => load()}
            className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-sky-600 hover:bg-sky-500 text-white text-xs font-semibold"
          >
            <RefreshCw className="w-3.5 h-3.5" /> Refresh Status
          </button>
        </div>
      )}

      {app.applicationMethod === "EMAIL" && app.status === "FAILED" && (
        <div className="p-4 rounded-xl bg-rose-950/50 border border-rose-700/70 flex flex-wrap items-center justify-between gap-3">
          <div className="text-xs text-rose-200 space-y-1 max-w-2xl">
            <p className="font-semibold text-white">Background Email Delivery Failed</p>
            <p className="break-words">{app.notes || detail.submissions?.[0]?.errorMessage || "Delivery error occurred while contacting your mail provider."}</p>
          </div>
          <button
            type="button"
            disabled={retryingEmail}
            onClick={handleRetryFailedEmail}
            className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-lg bg-rose-600 hover:bg-rose-500 text-white text-xs font-semibold disabled:opacity-50"
          >
            <Send className="w-3.5 h-3.5" /> {retryingEmail ? "Re-queuing..." : "Retry Send Email"}
          </button>
        </div>
      )}

      {/* Employer Email Replies Timeline & AI Reply Composer */}
      <div className="p-5 rounded-2xl bg-slate-900 border border-cyan-700/60 space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div className="flex items-center gap-2">
            <MailOpen className="w-5 h-5 text-cyan-400" />
            <div>
              <h3 className="font-semibold text-white text-sm">Employer Email Replies ({replies.length})</h3>
              <p className="text-xs text-slate-400">
                Jarvis monitors your connected inbox(es) for HR replies to this application and classifies interviews, questions, offers, and updates.
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={handleCheckReplies}
            disabled={syncingReplies}
            className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-slate-800 hover:bg-slate-700 text-cyan-300 text-xs font-semibold disabled:opacity-50"
          >
            <RefreshCw className={`w-3.5 h-3.5 ${syncingReplies ? "animate-spin" : ""}`} />
            {syncingReplies ? "Checking..." : "Check Replies Now"}
          </button>
        </div>

        {replies.length === 0 ? (
          <p className="text-xs text-slate-400">
            No employer replies matched for this application yet. When HR replies to your email, Jarvis will automatically detect it, notify you, and show it here.
          </p>
        ) : (
          <div className="space-y-3">
            {replies.map((r) => {
              const expanded = expandedReplyId === r.id;
              const isDraftingThis = activeDraftReplyId === r.id;
              return (
                <div
                  key={r.id}
                  className={`p-4 rounded-xl border space-y-3 ${
                    r.read ? "bg-slate-950 border-slate-800" : "bg-cyan-950/30 border-cyan-500/40"
                  }`}
                >
                  <div className="flex flex-wrap items-start justify-between gap-2">
                    <div className="space-y-1">
                      <div className="flex flex-wrap items-center gap-2">
                        <StatusBadge value={r.classification} />
                        {!r.read && <StatusBadge value="NEW_REPLY" />}
                        <span className="text-xs font-bold text-white">
                          {r.fromName ? `${r.fromName} <${r.fromEmail}>` : r.fromEmail}
                        </span>
                      </div>
                      <p className="text-xs font-semibold text-slate-200">{r.subject || "(No subject)"}</p>
                      <p className="text-[11px] text-slate-400">
                        Received: {new Date(r.receivedAt).toLocaleString()}
                      </p>
                    </div>

                    <div className="flex flex-wrap items-center gap-1.5">
                      {!r.read && (
                        <button
                          type="button"
                          onClick={() => handleMarkReplyRead(r.id)}
                          className="px-2.5 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-[11px] font-semibold text-slate-200"
                        >
                          Mark Read
                        </button>
                      )}
                      <button
                        type="button"
                        disabled={replyBusy}
                        onClick={() => handleDraftAiReply(r, "")}
                        className="inline-flex items-center gap-1 px-3 py-1.5 rounded-lg bg-violet-600 hover:bg-violet-500 text-white text-xs font-semibold disabled:opacity-50"
                      >
                        <Sparkles className="w-3.5 h-3.5" /> Draft AI Reply
                      </button>
                      <button
                        type="button"
                        onClick={() => setExpandedReplyId(expanded ? null : r.id)}
                        className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-xs text-slate-300"
                      >
                        {expanded ? <ChevronUp className="w-3.5 h-3.5" /> : <ChevronDown className="w-3.5 h-3.5" />}
                        {expanded ? "Hide Email" : "Full Email"}
                      </button>
                    </div>
                  </div>

                  {r.aiSummary && (
                    <div className="p-3 rounded-lg bg-slate-900 border border-slate-800 text-xs text-slate-200 space-y-1">
                      <p><strong className="text-cyan-300">AI Summary:</strong> {r.aiSummary}</p>
                      {r.actionItems && (
                        <p className="text-amber-300"><strong>Action Needed:</strong> {r.actionItems}</p>
                      )}
                    </div>
                  )}

                  {expanded && (
                    <pre className="p-3 rounded-lg bg-slate-900 border border-slate-800 text-xs text-slate-300 whitespace-pre-wrap font-sans max-h-72 overflow-y-auto">
                      {r.fullBody || r.bodySnippet || "(Empty body)"}
                    </pre>
                  )}

                  {/* Inline AI Follow-Up Reply Composer */}
                  {isDraftingThis && (
                    <div className="p-4 rounded-xl bg-slate-900 border border-violet-700/60 space-y-3">
                      <div className="flex flex-wrap items-center justify-between gap-2">
                        <h4 className="text-xs font-bold text-white">Reply to {replyToEmail}</h4>
                        <button
                          type="button"
                          onClick={() => setActiveDraftReplyId(null)}
                          className="text-xs text-slate-400 hover:text-white"
                        >
                          Close Composer
                        </button>
                      </div>

                      <div className="flex flex-col sm:flex-row gap-2">
                        <input
                          value={replyInstruction}
                          onChange={(e) => setReplyInstruction(e.target.value)}
                          placeholder="Optional instruction for AI (e.g. Confirm I am available tomorrow at 3 PM)"
                          className="flex-1 px-3 py-2 rounded-lg bg-slate-950 border border-slate-700 text-xs"
                        />
                        <button
                          type="button"
                          disabled={replyBusy}
                          onClick={() => handleDraftAiReply(r, replyInstruction)}
                          className="inline-flex items-center justify-center gap-1 px-3 py-2 rounded-lg bg-violet-600 hover:bg-violet-500 text-white text-xs font-semibold disabled:opacity-50"
                        >
                          <Sparkles className="w-3.5 h-3.5" /> Regenerate
                        </button>
                      </div>

                      <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5 text-xs">
                        <div>
                          <label className="block text-slate-400 mb-1">Send From Account</label>
                          <select
                            value={replySenderId}
                            onChange={(e) => setReplySenderId(e.target.value)}
                            className="w-full px-3 py-2 rounded-lg bg-slate-950 border border-slate-700"
                          >
                            <option value="">-- Select Sender Email --</option>
                            {emailAccounts.map((acc) => (
                              <option key={acc.id} value={acc.id}>
                                {acc.emailAddress} ({acc.provider})
                              </option>
                            ))}
                          </select>
                        </div>
                        <div>
                          <label className="block text-slate-400 mb-1">To</label>
                          <input
                            type="email"
                            value={replyToEmail}
                            onChange={(e) => setReplyToEmail(e.target.value)}
                            className="w-full px-3 py-2 rounded-lg bg-slate-950 border border-slate-700"
                          />
                        </div>
                      </div>

                      <div className="text-xs">
                        <label className="block text-slate-400 mb-1">Subject</label>
                        <input
                          value={replySubject}
                          onChange={(e) => setReplySubject(e.target.value)}
                          className="w-full px-3 py-2 rounded-lg bg-slate-950 border border-slate-700"
                        />
                      </div>

                      <div className="text-xs">
                        <label className="block text-slate-400 mb-1">Reply Body (Editable)</label>
                        <textarea
                          rows={6}
                          value={replyBody}
                          onChange={(e) => setReplyBody(e.target.value)}
                          className="w-full px-3 py-2 rounded-lg bg-slate-950 border border-slate-700 font-mono"
                        />
                      </div>

                      <div className="p-3 rounded-lg bg-amber-950/30 border border-amber-700/50 space-y-2.5">
                        <label className="flex items-start gap-2 text-xs text-amber-200 cursor-pointer">
                          <input
                            type="checkbox"
                            checked={replyConfirmed}
                            onChange={(e) => setReplyConfirmed(e.target.checked)}
                            className="mt-0.5"
                          />
                          <span>
                            I have reviewed this reply to <strong>{replyToEmail}</strong> and explicitly authorize Jarvis to send it now.
                          </span>
                        </label>
                        <button
                          type="button"
                          disabled={replyBusy || !replyConfirmed || !replySenderId}
                          onClick={() => handleSendReply(r.id)}
                          className="inline-flex items-center gap-1.5 px-4 py-2 rounded-lg bg-emerald-600 hover:bg-emerald-500 text-white text-xs font-semibold disabled:opacity-40"
                        >
                          <Send className="w-3.5 h-3.5" /> {replyBusy ? "Sending..." : "Confirm & Send Reply"}
                        </button>
                      </div>
                    </div>
                  )}
                </div>
              );
            })}
          </div>
        )}
      </div>

      {/* Appendix A Complete Metadata Grid */}
      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        <div className="lg:col-span-2 p-5 rounded-2xl bg-slate-900 border border-slate-800 space-y-4">
          <h3 className="font-semibold text-white text-sm">Traceable Application Record (Appendix A, AC-010)</h3>
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 text-xs">
            <div><span className="text-slate-400">Method:</span> <strong className="text-cyan-300">{app.applicationMethod}</strong></div>
            <div><span className="text-slate-400">Applied At:</span> <strong className="text-white">{app.appliedAt ? new Date(app.appliedAt).toLocaleString() : "Not yet submitted"}</strong></div>
            <div><span className="text-slate-400">Selected Profile:</span> <strong className="text-white">{app.profileNameSnapshot || "—"}</strong></div>
            <div><span className="text-slate-400">Submitted File:</span> <strong className="text-emerald-300">{app.submittedFilename || "—"}</strong></div>
            <div><span className="text-slate-400">Sender Account:</span> <strong className="text-white">{app.senderEmailSnapshot || "—"}</strong></div>
            <div><span className="text-slate-400">Confirmation Ref:</span> <strong className="text-emerald-300 break-all">{app.confirmationReference || "—"}</strong></div>
            <div><span className="text-slate-400">HR Name:</span> <strong className="text-white">{app.hrName || "—"}</strong></div>
            <div><span className="text-slate-400">HR Mobile:</span> <strong className="text-white">{app.hrMobile || "—"}</strong></div>
            <div><span className="text-slate-400">HR Email:</span> <strong className="text-white">{app.hrEmail || "—"}</strong></div>
            <div><span className="text-slate-400">Source Type:</span> <strong className="text-white">{app.sourceType || "—"}</strong></div>
            {app.sourceUrl && (
              <div className="sm:col-span-2">
                <span className="text-slate-400">Source URL: </span>
                <a href={app.sourceUrl} target="_blank" rel="noreferrer" className="text-cyan-400 inline-flex items-center gap-1 underline break-all">
                  {app.sourceUrl} <ExternalLink className="w-3 h-3" />
                </a>
              </div>
            )}
            {app.careerUrl && (
              <div className="sm:col-span-2">
                <span className="text-slate-400">Career / Form URL: </span>
                <a href={app.careerUrl} target="_blank" rel="noreferrer" className="text-cyan-400 inline-flex items-center gap-1 underline break-all">
                  {app.careerUrl} <ExternalLink className="w-3 h-3" />
                </a>
              </div>
            )}
          </div>

          {app.draftMessage && (
            <div className="pt-3 border-t border-slate-800 space-y-1">
              <p className="text-xs font-semibold text-slate-300">Message / Draft Snapshot</p>
              {app.draftSubject && <p className="text-xs text-cyan-300">Subject: {app.draftSubject}</p>}
              <pre className="p-3 rounded-xl bg-slate-950 border border-slate-800 text-xs text-slate-300 whitespace-pre-wrap font-sans">
                {app.draftMessage}
              </pre>
            </div>
          )}
        </div>

        {/* Editable Notes & Status (FR-075) */}
        <form onSubmit={handleSave} className="p-5 rounded-2xl bg-slate-900 border border-slate-800 space-y-4">
          <h3 className="font-semibold text-white text-sm">Update Status &amp; Follow-up</h3>
          <div>
            <label className="block text-xs text-slate-400 mb-1">Application Status</label>
            <select value={status} onChange={(e) => setStatus(e.target.value)} className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm">
              {["DRAFT", "READY_FOR_REVIEW", "SUBMITTED", "APPLIED", "FAILED", "INTERVIEW", "REJECTED", "WITHDRAWN"].map((s) => (
                <option key={s} value={s}>{s}</option>
              ))}
            </select>
          </div>
          <div>
            <label className="block text-xs text-slate-400 mb-1">Follow-up Date</label>
            <input type="date" value={followUpAt} onChange={(e) => setFollowUpAt(e.target.value)} className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm" />
          </div>
          <div>
            <label className="block text-xs text-slate-400 mb-1">Private Notes</label>
            <textarea rows={5} value={notes} onChange={(e) => setNotes(e.target.value)} placeholder="Interview rounds, feedback, recruiter notes..." className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm" />
          </div>
          <button type="submit" className="w-full inline-flex items-center justify-center gap-1.5 py-2.5 rounded-xl bg-cyan-600 hover:bg-cyan-500 text-white text-sm font-semibold">
            <Check className="w-4 h-4" /> Save Updates
          </button>
        </form>
      </div>

      {/* Exact Submitted Document Traceability (AC-011) */}
      <div className="p-5 rounded-2xl bg-slate-900 border border-slate-800 space-y-3">
        <div className="flex items-center gap-2">
          <FileCheck2 className="w-5 h-5 text-emerald-400" />
          <h3 className="font-semibold text-white text-sm">Submitted Document Audit Trail (AC-011)</h3>
        </div>
        {detail.documents.length === 0 ? (
          <p className="text-xs text-slate-400">No confirmed document submission recorded yet.</p>
        ) : (
          detail.documents.map((d) => (
            <div key={d.id} className="p-3.5 rounded-xl bg-slate-950 border border-slate-800 flex flex-wrap items-center justify-between gap-3 text-xs">
              <div>
                <p className="font-semibold text-white">Submitted File: {d.submittedFilename}</p>
                <p className="text-slate-400">Original Source: {d.originalFilename} · {(d.submittedSizeBytes / 1024).toFixed(1)} KB · SHA-256: {d.checksumSha256.slice(0, 16)}…</p>
              </div>
              <div className="flex gap-2">
                {d.variantDocumentId && (
                  <button onClick={() => downloadAuthorizedFile(`/api/documents/variants/${d.variantDocumentId}/download`, d.submittedFilename)} className="inline-flex items-center gap-1 px-3 py-1.5 rounded-lg bg-emerald-950/60 text-emerald-300 border border-emerald-700/50">
                    <Download className="w-3.5 h-3.5" /> Submitted Copy
                  </button>
                )}
                <button onClick={() => downloadAuthorizedFile(`/api/documents/${d.sourceDocumentId}/download`, d.originalFilename)} className="inline-flex items-center gap-1 px-3 py-1.5 rounded-lg bg-slate-800 text-cyan-300">
                  <Download className="w-3.5 h-3.5" /> Original Source
                </button>
              </div>
            </div>
          ))
        )}
      </div>

      {/* Submission Attempts Log */}
      <div className="p-5 rounded-2xl bg-slate-900 border border-slate-800 space-y-3">
        <h3 className="font-semibold text-white text-sm">Submission Events ({detail.submissions.length})</h3>
        {detail.submissions.length === 0 ? (
          <p className="text-xs text-slate-400">No delivery attempts recorded yet.</p>
        ) : (
          detail.submissions.map((s) => (
            <div key={s.id} className="p-3.5 rounded-xl bg-slate-950 border border-slate-800 text-xs flex flex-wrap justify-between gap-2">
              <div>
                <p className="font-semibold text-white">{s.channel} → {s.recipient || "—"}</p>
                <p className="text-slate-400">Attempted: {new Date(s.attemptedAt).toLocaleString()} {s.confirmationReference ? `· Ref: ${s.confirmationReference}` : ""}</p>
                {s.errorMessage && <p className="text-rose-300 mt-1">Error: {s.errorMessage}</p>}
              </div>
              <StatusBadge value={s.resultStatus} />
            </div>
          ))
        )}
      </div>
    </div>
  );
};
