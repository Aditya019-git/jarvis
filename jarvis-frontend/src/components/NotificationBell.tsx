import React, { useEffect, useRef, useState } from "react";
import { useNavigate } from "react-router-dom";
import { Bell, RefreshCw, CheckCheck, X, MailCheck, AlertCircle, Building2 } from "lucide-react";
import { apiRequest } from "../api/client";
import { UserNotificationRecord } from "../types";
import { StatusBadge } from "./StatusBadge";

interface NotificationResponse {
  unreadCount: number;
  notifications: UserNotificationRecord[];
  accounts: {
    id: string;
    emailAddress: string;
    provider: string;
    replyWatchEnabled: boolean;
    lastInboxSyncAt?: string;
    lastInboxSyncError?: string;
  }[];
}

export const NotificationBell: React.FC<{ variant?: "sidebar" | "compact" }> = ({ variant = "sidebar" }) => {
  const navigate = useNavigate();
  const [open, setOpen] = useState(false);
  const [expandedNotifId, setExpandedNotifId] = useState<string | null>(null);
  const [data, setData] = useState<NotificationResponse>({ unreadCount: 0, notifications: [], accounts: [] });
  const [syncing, setSyncing] = useState(false);
  const [syncMsg, setSyncMsg] = useState<string | null>(null);
  const [browserAlertPerm, setBrowserAlertPerm] = useState<NotificationPermission | "unsupported">(
    typeof window !== "undefined" && "Notification" in window ? Notification.permission : "unsupported"
  );
  const lastTopNotifId = useRef<string | null>(null);

  const loadNotifications = async (allowDesktopPopup = false) => {
    try {
      const res = await apiRequest<NotificationResponse>("/api/notifications");
      setData(res);
      const newestUnread = res.notifications.find((n) => !n.read);
      if (
        allowDesktopPopup &&
        newestUnread &&
        lastTopNotifId.current &&
        newestUnread.id !== lastTopNotifId.current &&
        typeof window !== "undefined" &&
        "Notification" in window &&
        Notification.permission === "granted"
      ) {
        new Notification(newestUnread.title, { body: newestUnread.message });
      }
      if (newestUnread) {
        lastTopNotifId.current = newestUnread.id;
      }
    } catch {
      // Silent background poll failure
    }
  };

  useEffect(() => {
    loadNotifications(false);
    const timer = window.setInterval(() => loadNotifications(true), 45000);
    return () => window.clearInterval(timer);
  }, []);

  const handleSyncNow = async () => {
    setSyncing(true);
    setSyncMsg(null);
    try {
      const res = await apiRequest<{
        checkedAccounts: number;
        newRepliesCount: number;
        externalAlertsCount?: number;
        accounts: any[];
      }>("/api/notifications/sync-replies", { method: "POST" });
      await loadNotifications(true);
      const firstErr = res.accounts?.find((a) => a.status === "ERROR")?.error;
      const extCount = res.externalAlertsCount || 0;
      if (firstErr) {
        setSyncMsg(firstErr);
      } else if (res.checkedAccounts === 0) {
        setSyncMsg("No SMTP email accounts with Reply Watch enabled.");
      } else if (res.newRepliesCount > 0 || extCount > 0) {
        setSyncMsg(
          `Found ${res.newRepliesCount} application reply(ies) & ${extCount} external company email alert(s)!`
        );
      } else {
        setSyncMsg(`Checked ${res.checkedAccounts} inbox(es) — no new company emails or replies yet.`);
      }
    } catch (err: any) {
      setSyncMsg(err.message);
    } finally {
      setSyncing(false);
    }
  };

  const handleOpenNotification = async (n: UserNotificationRecord) => {
    if (!n.read) {
      await apiRequest(`/api/notifications/${n.id}/read`, { method: "PATCH" }).catch(() => {});
      await loadNotifications(false);
    }
    if (n.applicationId) {
      setOpen(false);
      navigate(`/applications/${n.applicationId}`);
    } else {
      setExpandedNotifId(expandedNotifId === n.id ? null : n.id);
    }
  };

  const handleMarkAllRead = async () => {
    await apiRequest("/api/notifications/read-all", { method: "POST" }).catch(() => {});
    await loadNotifications(false);
  };

  const requestBrowserNotifications = async () => {
    if (typeof window === "undefined" || !("Notification" in window)) return;
    const perm = await Notification.requestPermission();
    setBrowserAlertPerm(perm);
  };

  const unread = data.unreadCount || 0;

  return (
    <div className="relative">
      {variant === "compact" ? (
        <button
          type="button"
          onClick={() => {
            setOpen(!open);
            if (!open) loadNotifications(false);
          }}
          className="relative p-2 rounded-lg text-slate-300 hover:bg-slate-800"
          aria-label="Inbox & Company Alerts"
          title="Inbox & Company Alerts"
        >
          <Bell className="w-4 h-4" />
          {unread > 0 && (
            <span className="absolute -top-0.5 -right-0.5 min-w-[16px] h-4 px-1 rounded-full bg-rose-600 text-white text-[10px] font-bold flex items-center justify-center">
              {unread > 9 ? "9+" : unread}
            </span>
          )}
        </button>
      ) : (
        <button
          type="button"
          onClick={() => {
            setOpen(!open);
            if (!open) loadNotifications(false);
          }}
          className="w-full flex items-center justify-between px-3.5 py-2.5 rounded-xl text-xs font-semibold text-slate-200 bg-slate-950/70 hover:bg-slate-800 border border-slate-800 transition"
        >
          <span className="inline-flex items-center gap-2">
            <Bell className={`w-4 h-4 ${unread > 0 ? "text-cyan-400" : "text-slate-400"}`} />
            Inbox &amp; Alerts
          </span>
          {unread > 0 ? (
            <span className="px-2 py-0.5 rounded-full bg-rose-600 text-white text-[10px] font-bold">
              {unread} new
            </span>
          ) : (
            <span className="text-[11px] text-slate-400">0 new</span>
          )}
        </button>
      )}

      {open && (
        <div
          className={`fixed sm:absolute z-50 w-[calc(100vw-2rem)] sm:w-[420px] rounded-2xl bg-slate-900 border border-slate-700 shadow-2xl overflow-hidden ${
            variant === "compact"
              ? "right-2 top-14 sm:right-0 sm:top-11"
              : "left-4 bottom-20 lg:left-64 lg:bottom-4"
          }`}
        >
          {/* Header */}
          <div className="px-4 py-3 border-b border-slate-800 flex items-center justify-between gap-2">
            <div className="flex items-center gap-2">
              <MailCheck className="w-4 h-4 text-cyan-400" />
              <h4 className="font-bold text-white text-sm">Employer Replies &amp; Company Alerts</h4>
            </div>
            <div className="flex items-center gap-1.5">
              {unread > 0 && (
                <button
                  type="button"
                  onClick={handleMarkAllRead}
                  className="inline-flex items-center gap-1 px-2 py-1 rounded-lg bg-slate-800 hover:bg-slate-700 text-[11px] text-slate-300"
                  title="Mark all read"
                >
                  <CheckCheck className="w-3.5 h-3.5" /> Read all
                </button>
              )}
              <button
                type="button"
                onClick={() => setOpen(false)}
                className="p-1 rounded-lg text-slate-400 hover:bg-slate-800"
              >
                <X className="w-4 h-4" />
              </button>
            </div>
          </div>

          {/* Action Bar */}
          <div className="px-4 py-2.5 bg-slate-950/60 border-b border-slate-800 space-y-2">
            <div className="flex items-center justify-between gap-2">
              <button
                type="button"
                onClick={handleSyncNow}
                disabled={syncing}
                className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-cyan-600 hover:bg-cyan-500 text-white text-xs font-semibold disabled:opacity-50"
              >
                <RefreshCw className={`w-3.5 h-3.5 ${syncing ? "animate-spin" : ""}`} />
                {syncing ? "Scanning Inbox..." : "Check Primary Inbox Now"}
              </button>
              {browserAlertPerm === "default" && (
                <button
                  type="button"
                  onClick={requestBrowserNotifications}
                  className="text-[11px] text-cyan-400 hover:underline"
                >
                  Enable desktop alerts
                </button>
              )}
              {browserAlertPerm === "granted" && (
                <span className="text-[11px] text-emerald-400">Desktop alerts ON</span>
              )}
            </div>
            {syncMsg && (
              <p className="text-[11px] text-slate-300 leading-snug">{syncMsg}</p>
            )}
            {data.accounts.some((a) => a.lastInboxSyncError) && (
              <div className="p-2 rounded-lg bg-amber-950/40 border border-amber-700/50 text-[11px] text-amber-200 flex items-start gap-1.5">
                <AlertCircle className="w-3.5 h-3.5 shrink-0 mt-0.5" />
                <span>{data.accounts.find((a) => a.lastInboxSyncError)?.lastInboxSyncError}</span>
              </div>
            )}
          </div>

          {/* Notification Items */}
          <div className="max-h-96 overflow-y-auto divide-y divide-slate-800">
            {data.notifications.length === 0 ? (
              <div className="p-6 text-center space-y-1">
                <p className="text-xs font-medium text-slate-300">No employer replies or company alerts yet.</p>
                <p className="text-[11px] text-slate-400">
                  Jarvis scans your connected Gmail primary inbox(es) for both tracked application replies and external company hiring emails.
                </p>
              </div>
            ) : (
              data.notifications.map((n) => {
                const isExternal = !n.applicationId && Boolean(n.externalMessageId || n.senderEmail);
                const expanded = expandedNotifId === n.id;
                return (
                  <button
                    type="button"
                    key={n.id}
                    onClick={() => handleOpenNotification(n)}
                    className={`w-full text-left px-4 py-3 transition space-y-1.5 ${
                      n.read ? "hover:bg-slate-800/30 opacity-80" : "bg-cyan-950/30 hover:bg-cyan-950/40"
                    }`}
                  >
                    <div className="flex flex-wrap items-center justify-between gap-1.5">
                      <div className="flex flex-wrap items-center gap-1.5">
                        <StatusBadge value={n.notificationType} />
                        {isExternal && (
                          <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-full text-[10px] font-semibold bg-violet-500/20 text-violet-300 border border-violet-700/60">
                            <Building2 className="w-3 h-3" /> External Mail
                          </span>
                        )}
                      </div>
                      <span className="text-[10px] text-slate-400">
                        {new Date(n.createdAt).toLocaleString()}
                      </span>
                    </div>
                    <p className="text-xs font-bold text-white leading-snug">{n.title}</p>
                    {n.senderEmail && (
                      <p className="text-[11px] text-cyan-300 truncate">From: {n.senderEmail}</p>
                    )}
                    <p className="text-[11px] text-slate-300 leading-relaxed">{n.message}</p>
                    {expanded && n.fullSnippet && (
                      <div className="mt-1.5 p-2.5 rounded-lg bg-slate-950 border border-slate-800 text-[11px] text-slate-300 whitespace-pre-wrap">
                        {n.fullSnippet}
                      </div>
                    )}
                  </button>
                );
              })
            )}
          </div>
        </div>
      )}
    </div>
  );
};
