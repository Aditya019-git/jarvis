import React, { useState } from "react";
import { Code2, Upload, Copy, Check, Sparkles, X } from "lucide-react";

interface JsonInputPanelProps {
  title?: string;
  sampleJson: object | object[];
  onApply: (parsed: any) => void | Promise<void>;
  applyLabel?: string;
  buttonLabel?: string;
}

export const JsonInputPanel: React.FC<JsonInputPanelProps> = ({
  title = "JSON Input",
  sampleJson,
  onApply,
  applyLabel = "Apply JSON",
  buttonLabel = "JSON Input",
}) => {
  const [open, setOpen] = useState(false);
  const [text, setText] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [copied, setCopied] = useState(false);
  const [busy, setBusy] = useState(false);

  const sampleText = JSON.stringify(sampleJson, null, 2);

  const handleOpen = () => {
    if (!text.trim()) {
      setText(sampleText);
    }
    setError(null);
    setOpen(true);
  };

  const handleCopySample = async () => {
    try {
      await navigator.clipboard.writeText(sampleText);
      setCopied(true);
      setTimeout(() => setCopied(false), 1800);
    } catch {
      setText(sampleText);
    }
  };

  const handleFileUpload = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const reader = new FileReader();
    reader.onload = () => {
      setText(String(reader.result || ""));
      setError(null);
    };
    reader.readAsText(file);
  };

  const handleFormat = () => {
    try {
      const parsed = JSON.parse(text);
      setText(JSON.stringify(parsed, null, 2));
      setError(null);
    } catch (err: any) {
      setError("Invalid JSON: " + err.message);
    }
  };

  const handleApply = async () => {
    setError(null);
    let parsed: any;
    try {
      parsed = JSON.parse(text);
    } catch (err: any) {
      setError("Invalid JSON syntax: " + err.message);
      return;
    }
    setBusy(true);
    try {
      await onApply(parsed);
      setOpen(false);
    } catch (err: any) {
      setError(err?.message || "Failed to apply JSON data");
    } finally {
      setBusy(false);
    }
  };

  if (!open) {
    return (
      <button
        type="button"
        onClick={handleOpen}
        className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-slate-800 hover:bg-slate-700 text-xs font-semibold text-cyan-300 border border-slate-700 transition"
      >
        <Code2 className="w-3.5 h-3.5" /> {buttonLabel}
      </button>
    );
  }

  return (
    <div className="p-4 rounded-2xl bg-slate-950 border border-cyan-500/40 space-y-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-2 text-xs font-semibold text-cyan-300">
          <Code2 className="w-4 h-4" /> {title}
        </div>
        <div className="flex flex-wrap items-center gap-1.5">
          <button
            type="button"
            onClick={() => {
              setText(sampleText);
              setError(null);
            }}
            className="px-2.5 py-1 rounded-lg bg-slate-800 hover:bg-slate-700 text-[11px] font-medium text-slate-300"
          >
            Load Template
          </button>
          <button
            type="button"
            onClick={handleCopySample}
            className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg bg-slate-800 hover:bg-slate-700 text-[11px] font-medium text-slate-300"
          >
            {copied ? <Check className="w-3 h-3 text-emerald-400" /> : <Copy className="w-3 h-3" />}
            {copied ? "Copied" : "Copy Sample"}
          </button>
          <label className="cursor-pointer inline-flex items-center gap-1 px-2.5 py-1 rounded-lg bg-slate-800 hover:bg-slate-700 text-[11px] font-medium text-slate-300">
            <Upload className="w-3 h-3" /> Upload .json
            <input type="file" accept=".json,application/json" onChange={handleFileUpload} className="hidden" />
          </label>
          <button
            type="button"
            onClick={handleFormat}
            className="px-2.5 py-1 rounded-lg bg-slate-800 hover:bg-slate-700 text-[11px] font-medium text-slate-300"
          >
            Format
          </button>
          <button
            type="button"
            onClick={() => setOpen(false)}
            className="p-1 rounded-lg text-slate-400 hover:text-white hover:bg-slate-800"
            aria-label="Close JSON panel"
          >
            <X className="w-4 h-4" />
          </button>
        </div>
      </div>

      <textarea
        rows={10}
        value={text}
        onChange={(e) => setText(e.target.value)}
        spellCheck={false}
        placeholder="Paste valid JSON here..."
        className="w-full p-3 rounded-xl bg-slate-900 border border-slate-700 text-xs font-mono focus:outline-none focus:border-cyan-500"
      />

      {error && (
        <div className="p-2.5 rounded-lg bg-rose-950/60 border border-rose-700/60 text-rose-200 text-xs">
          {error}
        </div>
      )}

      <div className="flex justify-end gap-2">
        <button
          type="button"
          onClick={() => setOpen(false)}
          className="px-3.5 py-1.5 rounded-xl bg-slate-800 hover:bg-slate-700 text-xs font-medium text-slate-300"
        >
          Cancel
        </button>
        <button
          type="button"
          disabled={busy}
          onClick={handleApply}
          className="inline-flex items-center gap-1.5 px-4 py-1.5 rounded-xl bg-cyan-600 hover:bg-cyan-500 text-white text-xs font-semibold disabled:opacity-50"
        >
          <Sparkles className="w-3.5 h-3.5" /> {busy ? "Applying..." : applyLabel}
        </button>
      </div>
    </div>
  );
};
