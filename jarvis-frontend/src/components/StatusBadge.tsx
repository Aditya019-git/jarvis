import React from "react";

const STATUS_STYLES: Record<string, string> = {
  DRAFT: "bg-slate-800 text-slate-300 border-slate-700",
  READY_FOR_REVIEW: "bg-amber-950/60 text-amber-300 border-amber-700/60",
  SUBMITTED: "bg-emerald-950/60 text-emerald-300 border-emerald-700/60",
  APPLIED: "bg-emerald-950/60 text-emerald-300 border-emerald-700/60",
  INTERVIEW: "bg-indigo-950/70 text-indigo-300 border-indigo-700/60",
  FAILED: "bg-rose-950/60 text-rose-300 border-rose-700/60",
  REJECTED: "bg-rose-950/50 text-rose-300 border-rose-800/50",
  WITHDRAWN: "bg-slate-800 text-slate-400 border-slate-700",
  ACTIVE: "bg-emerald-950/60 text-emerald-300 border-emerald-700/60",
  ARCHIVED: "bg-slate-800 text-slate-400 border-slate-700",
  OWNER: "bg-cyan-950/70 text-cyan-300 border-cyan-700/60",
  MEMBER: "bg-slate-800 text-slate-300 border-slate-700",
  FRESHER: "bg-sky-950/70 text-sky-300 border-sky-700/60",
  EXPERIENCED: "bg-violet-950/70 text-violet-300 border-violet-700/60",
  PAUSED_MANUAL_INTERVENTION: "bg-rose-950/70 text-rose-300 border-rose-700/60",
  WHATSAPP_CHAT_OPENED: "bg-amber-950/70 text-amber-300 border-amber-700/60",
  FORM_FILLED_AWAITING_APPROVAL: "bg-amber-950/70 text-amber-300 border-amber-700/60",
  API_CONFIRMED_SEND: "bg-emerald-950/70 text-emerald-300 border-emerald-700/60",
  CONFIRMED_APPLICATION: "bg-emerald-950/70 text-emerald-300 border-emerald-700/60",
  INFO_REQUESTED: "bg-amber-950/70 text-amber-300 border-amber-700/60",
  OFFER: "bg-emerald-500/20 text-emerald-300 border-emerald-700/60",
  ACKNOWLEDGED: "bg-sky-950/70 text-sky-300 border-sky-700/60",
  NEW_REPLY: "bg-cyan-500/20 text-cyan-300 border-cyan-500/40",
  TAILORED_READY: "bg-violet-500/20 text-violet-300 border-violet-700/60",
  USER_CLICKED_SEND: "bg-sky-950/70 text-sky-300 border-sky-700/60",
  SEND_FAILED: "bg-rose-950/70 text-rose-300 border-rose-700/60",
  ASSESSMENT: "bg-violet-500/20 text-violet-300 border-violet-700/60",
  RECRUITER_OUTREACH: "bg-cyan-500/20 text-cyan-300 border-cyan-500/40",
  SENDING: "bg-sky-950/70 text-sky-300 border-sky-700/60",
};

export const StatusBadge: React.FC<{ value: string; className?: string }> = ({ value, className = "" }) => {
  const style = STATUS_STYLES[value] || "bg-slate-800 text-slate-300 border-slate-700";
  return (
    <span className={`inline-flex items-center px-2.5 py-0.5 rounded-full text-xs font-medium border ${style} ${className}`}>
      {value.replace(/_/g, " ")}
    </span>
  );
};
