import express, { Request, Response, NextFunction } from "express";
import { chromium, Browser, BrowserContext, Page } from "playwright";
import crypto from "crypto";
import fs from "fs";
import os from "os";
import path from "path";

const PORT = Number(process.env.PORT || process.env.WORKER_PORT || 8090);
const WORKER_SECRET = process.env.JARVIS_WORKER_SECRET || "jarvis-internal-worker-secret-change-me";
const SESSION_TTL_MS = 15 * 60 * 1000;

interface DetectedField {
  fieldId: string;
  selector: string;
  label: string;
  name: string;
  type: string;
  required: boolean;
  options?: string[];
  isGoogleForm?: boolean;
}

interface WorkerSession {
  id: string;
  url: string;
  context: BrowserContext;
  page: Page;
  fields: DetectedField[];
  tempDir: string;
  createdAt: number;
  lastTouchedAt: number;
}

const sessions = new Map<string, WorkerSession>();
let sharedBrowser: Browser | null = null;

async function getBrowser(): Promise<Browser> {
  if (sharedBrowser && sharedBrowser.isConnected()) {
    return sharedBrowser;
  }
  sharedBrowser = await chromium.launch({
    headless: true,
    args: ["--no-sandbox", "--disable-setuid-sandbox"],
  });
  return sharedBrowser;
}

async function cleanupSession(sessionId: string) {
  const s = sessions.get(sessionId);
  if (!s) return;
  sessions.delete(sessionId);
  try {
    await s.context.close();
  } catch {
    // ignore
  }
  try {
    fs.rmSync(s.tempDir, { recursive: true, force: true });
  } catch {
    // ignore
  }
}

setInterval(() => {
  const now = Date.now();
  for (const [id, s] of sessions.entries()) {
    if (now - s.lastTouchedAt > SESSION_TTL_MS) {
      cleanupSession(id);
    }
  }
}, 60_000).unref();

/**
 * FR-065 & FR-066: Detect CAPTCHA, OTP, anti-bot checks, and login walls and immediately pause.
 * Jarvis NEVER attempts to solve or bypass website protections.
 */
async function detectBlockers(page: Page): Promise<{ blocked: boolean; blockerType?: string; blockerMessage?: string }> {
  return page.evaluate(() => {
    const bodyText = (document.body?.innerText || "").toLowerCase();

    // CAPTCHA / Turnstile / Anti-bot detection
    if (
      document.querySelector('iframe[src*="recaptcha"], .g-recaptcha, [data-sitekey]') ||
      bodyText.includes("i'm not a robot") ||
      bodyText.includes("verify you are human")
    ) {
      return {
        blocked: true,
        blockerType: "CAPTCHA_DETECTED",
        blockerMessage: "CAPTCHA / human verification detected. Jarvis paused automation — please complete manually (FR-065/FR-066).",
      };
    }

    if (
      document.querySelector('iframe[src*="hcaptcha"], .h-captcha, iframe[src*="turnstile"], #cf-challenge-running') ||
      bodyText.includes("checking your browser") ||
      bodyText.includes("just a moment...")
    ) {
      return {
        blocked: true,
        blockerType: "ANTIBOT_CHALLENGE",
        blockerMessage: "Anti-bot / security challenge detected. Jarvis paused automation — please complete manually.",
      };
    }

    // OTP / 2FA detection
    if (
      document.querySelector('input[autocomplete="one-time-code"], input[name*="otp" i], input[id*="otp" i]') ||
      bodyText.includes("enter the otp") ||
      bodyText.includes("one-time password") ||
      bodyText.includes("verification code sent")
    ) {
      return {
        blocked: true,
        blockerType: "OTP_VERIFICATION_REQUIRED",
        blockerMessage: "OTP / verification code required by website. Jarvis paused automation for manual intervention.",
      };
    }

    // Login wall detection (password field present without a typical application resume/file/cover form)
    const hasPassword = Boolean(document.querySelector('input[type="password"]'));
    const hasFileOrTextarea = Boolean(document.querySelector('input[type="file"], textarea'));
    if (hasPassword && !hasFileOrTextarea) {
      return {
        blocked: true,
        blockerType: "LOGIN_REQUIRED",
        blockerMessage: "Website requires account login before accessing the application form. Please sign in and apply manually.",
      };
    }

    return { blocked: false };
  });
}

/**
 * FR-059: Inspect standard HTML career forms and Google Forms controls.
 */
async function inspectFormFields(page: Page): Promise<DetectedField[]> {
  return page.evaluate(() => {
    const fields: DetectedField[] = [];
    let counter = 0;

    const getLabelText = (el: HTMLElement): string => {
      const aria = el.getAttribute("aria-label");
      if (aria && aria.trim()) return aria.trim();
      const id = el.getAttribute("id");
      if (id) {
        const lbl = document.querySelector(`label[for="${CSS.escape(id)}"]`);
        if (lbl && lbl.textContent?.trim()) return lbl.textContent.trim();
      }
      const parentLabel = el.closest("label");
      if (parentLabel && parentLabel.textContent?.trim()) return parentLabel.textContent.trim();
      const placeholder = el.getAttribute("placeholder");
      if (placeholder && placeholder.trim()) return placeholder.trim();
      const name = el.getAttribute("name");
      if (name && name.trim()) return name.trim();
      return `Field ${counter + 1}`;
    };

    // 1. Check Google Forms listitem containers first
    const googleItems = Array.from(document.querySelectorAll('div[role="listitem"]'));
    if (googleItems.length > 0 && (location.hostname.includes("docs.google.com") || document.querySelector("form[action*='formResponse']"))) {
      googleItems.forEach((item, idx) => {
        const heading = item.querySelector('[role="heading"], .M7eMe')?.textContent?.trim() || `Question ${idx + 1}`;
        const required = heading.includes("*") || Boolean(item.querySelector('[aria-label*="Required" i]'));

        const textInput = item.querySelector('input[type="text"], input[type="email"], input[type="url"], input[type="number"], input[type="date"], textarea') as HTMLElement | null;
        if (textInput) {
          const fid = `gfield_${++counter}`;
          textInput.setAttribute("data-jarvis-field", fid);
          const tag = textInput.tagName.toLowerCase();
          fields.push({
            fieldId: fid,
            selector: `[data-jarvis-field="${fid}"]`,
            label: heading.replace(/\*\s*$/, "").trim(),
            name: fid,
            type: tag === "textarea" ? "textarea" : ((textInput as HTMLInputElement).type || "text"),
            required,
            isGoogleForm: true,
          });
          return;
        }

        const radios = Array.from(item.querySelectorAll('[role="radio"]'));
        if (radios.length > 0) {
          const fid = `gfield_${++counter}`;
          item.setAttribute("data-jarvis-field", fid);
          fields.push({
            fieldId: fid,
            selector: `[data-jarvis-field="${fid}"]`,
            label: heading.replace(/\*\s*$/, "").trim(),
            name: fid,
            type: "radio",
            required,
            options: radios.map((r) => r.getAttribute("data-value") || r.getAttribute("aria-label") || r.textContent?.trim() || "").filter(Boolean),
            isGoogleForm: true,
          });
        }
      });
      if (fields.length > 0) return fields;
    }

    // 2. Standard HTML form elements
    const elements = Array.from(document.querySelectorAll("input, textarea, select")) as HTMLElement[];
    for (const el of elements) {
      const tag = el.tagName.toLowerCase();
      const inputType = tag === "input" ? ((el as HTMLInputElement).type || "text").toLowerCase() : tag;
      if (["hidden", "submit", "button", "reset", "image", "password"].includes(inputType)) {
        continue;
      }
      const style = window.getComputedStyle(el);
      if (style.display === "none" || style.visibility === "hidden") {
        continue;
      }

      const fid = `field_${++counter}`;
      el.setAttribute("data-jarvis-field", fid);

      let options: string[] | undefined;
      if (tag === "select") {
        options = Array.from((el as HTMLSelectElement).options)
          .map((o) => o.text.trim())
          .filter(Boolean);
      }

      fields.push({
        fieldId: fid,
        selector: `[data-jarvis-field="${fid}"]`,
        label: getLabelText(el),
        name: el.getAttribute("name") || el.getAttribute("id") || fid,
        type: inputType,
        required: (el as HTMLInputElement).required || el.getAttribute("aria-required") === "true",
        options,
        isGoogleForm: false,
      });
    }

    return fields;
  });
}

const app = express();
app.use(express.json({ limit: "25mb" }));

app.get("/health", (_req: Request, res: Response) => {
  res.json({ status: "ok", service: "jarvis-worker", activeSessions: sessions.size });
});

// Shared-secret guard for all worker execution endpoints
app.use("/worker", (req: Request, res: Response, next: NextFunction) => {
  const secret = req.header("X-Worker-Secret");
  if (secret !== WORKER_SECRET) {
    res.status(401).json({ error: "Unauthorized worker call" });
    return;
  }
  next();
});

app.post("/worker/inspect", async (req: Request, res: Response) => {
  const { url } = req.body as { url?: string };
  if (!url || (!url.startsWith("http://") && !url.startsWith("https://"))) {
    res.status(400).json({ error: "Valid http/https url is required" });
    return;
  }

  const sessionId = crypto.randomUUID();
  const tempDir = fs.mkdtempSync(path.join(os.tmpdir(), "jarvis-pw-"));

  try {
    const browser = await getBrowser();
    const context = await browser.newContext({ viewport: { width: 1280, height: 900 } });
    const page = await context.newPage();

    await page.goto(url, { waitUntil: "domcontentloaded", timeout: 25_000 });
    await page.waitForTimeout(600);

    const pageTitle = await page.title();
    const blocker = await detectBlockers(page);
    const screenshotBuf = await page.screenshot({ fullPage: true });
    const screenshotBase64 = screenshotBuf.toString("base64");

    if (blocker.blocked) {
      await context.close();
      fs.rmSync(tempDir, { recursive: true, force: true });
      res.json({
        sessionId,
        pageTitle,
        blocked: true,
        blockerType: blocker.blockerType,
        blockerMessage: blocker.blockerMessage,
        fields: [],
        screenshotBase64,
      });
      return;
    }

    const fields = await inspectFormFields(page);
    sessions.set(sessionId, {
      id: sessionId,
      url,
      context,
      page,
      fields,
      tempDir,
      createdAt: Date.now(),
      lastTouchedAt: Date.now(),
    });

    res.json({
      sessionId,
      pageTitle,
      blocked: false,
      fields,
      screenshotBase64,
    });
  } catch (err: unknown) {
    fs.rmSync(tempDir, { recursive: true, force: true });
    const message = err instanceof Error ? err.message : String(err);
    res.status(500).json({ error: "Failed to inspect target URL: " + message });
  }
});

app.post("/worker/fill", async (req: Request, res: Response) => {
  const { sessionId, values, fileUpload } = req.body as {
    sessionId?: string;
    values?: Array<{ fieldId: string; value?: string | null }>;
    fileUpload?: { filename: string; mimeType: string; contentBase64: string };
  };

  if (!sessionId || !sessions.has(sessionId)) {
    res.status(404).json({ error: "Browser session expired or not found. Please re-inspect the URL." });
    return;
  }

  const session = sessions.get(sessionId)!;
  session.lastTouchedAt = Date.now();
  const { page } = session;

  try {
    const blockerBefore = await detectBlockers(page);
    if (blockerBefore.blocked) {
      const shot = (await page.screenshot({ fullPage: true })).toString("base64");
      res.json({ ...blockerBefore, screenshotBase64: shot });
      return;
    }

    // Stage exact application-specific file copy in session temp dir (preserves exact filename!)
    let stagedFilePath: string | null = null;
    if (fileUpload?.contentBase64 && fileUpload?.filename) {
      const safeName = path.basename(fileUpload.filename);
      stagedFilePath = path.join(session.tempDir, safeName);
      fs.writeFileSync(stagedFilePath, Buffer.from(fileUpload.contentBase64, "base64"));
    }

    const fieldMap = new Map(session.fields.map((f) => [f.fieldId, f]));
    const filledSummary: Array<{ fieldId: string; label: string; status: string; valuePreview: string }> = [];
    const unsupportedControls: Array<{ fieldId: string; label: string; reason: string }> = [];

    for (const item of values || []) {
      const field = fieldMap.get(item.fieldId);
      if (!field) continue;
      const val = item.value ?? "";

      try {
        const loc = page.locator(field.selector).first();
        if (field.type === "file") {
          if (stagedFilePath) {
            await loc.setInputFiles(stagedFilePath);
            filledSummary.push({
              fieldId: field.fieldId,
              label: field.label,
              status: "FILE_ATTACHED",
              valuePreview: fileUpload?.filename || path.basename(stagedFilePath),
            });
          } else {
            unsupportedControls.push({ fieldId: field.fieldId, label: field.label, reason: "No file copy provided" });
          }
        } else if (field.type === "select") {
          if (val) {
            await loc.selectOption({ label: val }).catch(async () => {
              await loc.selectOption(val);
            });
            filledSummary.push({ fieldId: field.fieldId, label: field.label, status: "FILLED", valuePreview: val });
          }
        } else if (field.type === "checkbox") {
          const check = ["true", "yes", "1", "on"].includes(val.toLowerCase());
          if (check) await loc.check();
          else await loc.uncheck();
          filledSummary.push({ fieldId: field.fieldId, label: field.label, status: "FILLED", valuePreview: String(check) });
        } else if (field.type === "radio" && field.isGoogleForm) {
          if (val) {
            const radio = loc.locator(`[role="radio"][data-value="${val}"], [role="radio"][aria-label="${val}"]`).first();
            if ((await radio.count()) > 0) {
              await radio.click();
              filledSummary.push({ fieldId: field.fieldId, label: field.label, status: "FILLED", valuePreview: val });
            } else {
              unsupportedControls.push({ fieldId: field.fieldId, label: field.label, reason: "Radio option not matched: " + val });
            }
          }
        } else if (["text", "email", "tel", "url", "number", "date", "textarea", "search"].includes(field.type)) {
          if (val) {
            await loc.fill(val);
            filledSummary.push({ fieldId: field.fieldId, label: field.label, status: "FILLED", valuePreview: val });
          }
        } else {
          unsupportedControls.push({
            fieldId: field.fieldId,
            label: field.label,
            reason: `Control type '${field.type}' requires manual completion`,
          });
        }
      } catch (fieldErr: unknown) {
        unsupportedControls.push({
          fieldId: field.fieldId,
          label: field.label,
          reason: fieldErr instanceof Error ? fieldErr.message : "Could not interact with control",
        });
      }
    }

    await page.waitForTimeout(300);
    const previewShot = (await page.screenshot({ fullPage: true })).toString("base64");

    res.json({
      sessionId,
      blocked: false,
      filledSummary,
      unsupportedControls,
      screenshotBase64: previewShot,
    });
  } catch (err: unknown) {
    const message = err instanceof Error ? err.message : String(err);
    res.status(500).json({ error: "Failed during form fill: " + message });
  }
});

/**
 * FR-064, BR-006, AC-009: Final submission requires explicitUserApproval === true.
 */
app.post("/worker/submit", async (req: Request, res: Response) => {
  const { sessionId, explicitUserApproval } = req.body as {
    sessionId?: string;
    explicitUserApproval?: boolean;
  };

  if (explicitUserApproval !== true) {
    res.status(400).json({ error: "Final submission refused: explicitUserApproval must be true (BR-006)." });
    return;
  }
  if (!sessionId || !sessions.has(sessionId)) {
    res.status(404).json({ error: "Browser session expired or not found." });
    return;
  }

  const session = sessions.get(sessionId)!;
  const { page } = session;

  try {
    const blockerBefore = await detectBlockers(page);
    if (blockerBefore.blocked) {
      const shot = (await page.screenshot({ fullPage: true })).toString("base64");
      res.json({ submitted: false, ...blockerBefore, screenshotBase64: shot });
      return;
    }

    // Locate submit control
    const submitSelectors = [
      'button[type="submit"]',
      'input[type="submit"]',
      'div[role="button"]:has-text("Submit")',
      'button:has-text("Submit Application")',
      'button:has-text("Submit")',
      'button:has-text("Apply")',
    ];

    let clicked = false;
    for (const sel of submitSelectors) {
      const loc = page.locator(sel).first();
      if ((await loc.count()) > 0 && (await loc.isVisible())) {
        await loc.click();
        clicked = true;
        break;
      }
    }

    if (!clicked) {
      const shot = (await page.screenshot({ fullPage: true })).toString("base64");
      res.json({
        submitted: false,
        blocked: false,
        message: "Could not locate a visible Submit button on the page. Please submit manually.",
        screenshotBase64: shot,
      });
      return;
    }

    await page.waitForTimeout(1000);

    const blockerAfter = await detectBlockers(page);
    const shot = (await page.screenshot({ fullPage: true })).toString("base64");

    if (blockerAfter.blocked) {
      res.json({
        submitted: false,
        ...blockerAfter,
        screenshotBase64: shot,
      });
      return;
    }

    // Inspect page text for confirmation or validation failure (truthful state — AC-014)
    const outcome = await page.evaluate(() => {
      const invalidCount = document.querySelectorAll(":invalid").length;
      const text = document.body?.innerText || "";
      const refMatch = text.match(/\b([A-Z]{2,}-[A-Z0-9-]{4,})\b/);
      const looksConfirmed =
        /submitted|thank you|application received|response has been recorded|confirmation/i.test(text);
      return {
        invalidCount,
        looksConfirmed,
        confirmationReference: refMatch ? refMatch[1] : null,
        snippet: text.slice(0, 300),
      };
    });

    if (outcome.invalidCount > 0 && !outcome.looksConfirmed) {
      res.json({
        submitted: false,
        blocked: false,
        message: `Form validation prevented submission (${outcome.invalidCount} invalid/missing required field(s)).`,
        screenshotBase64: shot,
      });
      return;
    }

    await cleanupSession(sessionId);

    res.json({
      submitted: outcome.looksConfirmed,
      blocked: false,
      confirmationReference: outcome.confirmationReference || (outcome.looksConfirmed ? "CONFIRMED-" + Date.now() : null),
      message: outcome.looksConfirmed
        ? "Application submitted and confirmation detected on page."
        : "Submit button was clicked, but no clear confirmation message was detected — please verify on the portal.",
      screenshotBase64: shot,
    });
  } catch (err: unknown) {
    const message = err instanceof Error ? err.message : String(err);
    res.status(500).json({ submitted: false, error: "Submission error: " + message });
  }
});

app.post("/worker/close", async (req: Request, res: Response) => {
  const { sessionId } = req.body as { sessionId?: string };
  if (sessionId) await cleanupSession(sessionId);
  res.json({ status: "closed" });
});

/**
 * Render self-contained tailored resume HTML into a crisp, ATS-readable A4 PDF using Playwright Chromium.
 * Security: JavaScript execution is disabled and all outbound network requests are aborted.
 */
app.post("/worker/render-pdf", async (req: Request, res: Response) => {
  const { html, format } = req.body as { html?: string; format?: "A4" | "Letter" };
  if (!html || !html.trim()) {
    res.status(400).json({ error: "HTML content is required to render PDF" });
    return;
  }

  let context: BrowserContext | null = null;
  try {
    const browser = await getBrowser();
    context = await browser.newContext({
      javaScriptEnabled: false,
      viewport: { width: 794, height: 1123 },
    });
    const page = await context.newPage();

    // Block all external network fetches (SSRF & privacy guard)
    await page.route("**/*", (route) => {
      const url = route.request().url();
      if (url.startsWith("data:") || url.startsWith("about:")) {
        route.continue();
      } else {
        route.abort();
      }
    });

    await page.setContent(html, { waitUntil: "load", timeout: 15_000 });
    const pdfBuffer = await page.pdf({
      format: format === "Letter" ? "Letter" : "A4",
      printBackground: true,
      preferCSSPageSize: true,
      margin: { top: "10mm", right: "10mm", bottom: "10mm", left: "10mm" },
    });

    res.json({
      pdfBase64: pdfBuffer.toString("base64"),
      sizeBytes: pdfBuffer.length,
    });
  } catch (err: unknown) {
    const message = err instanceof Error ? err.message : String(err);
    res.status(500).json({ error: "Failed to render PDF: " + message });
  } finally {
    if (context) {
      try {
        await context.close();
      } catch {
        // ignore
      }
    }
  }
});

app.listen(PORT, () => {
  console.log(`[jarvis-worker] Playwright automation service listening on http://localhost:${PORT}`);
});
