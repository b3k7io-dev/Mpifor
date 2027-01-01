package com.bekode.app.engine

import com.bekode.app.core.RenderPreset
import com.bekode.app.core.VideoProject
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * Generates real, ready-to-run cloud rendering templates:
 * 1. GitHub Actions workflow (.github/workflows/render-mpifor.yml)
 * 2. Google Colab notebook (render_mpifor.ipynb, valid nbformat v4 JSON)
 */
object CloudRenderTemplates {

    private val prettyJson = Json { prettyPrint = true }

    fun generateGitHubActionsWorkflow(
        project: VideoProject,
        preset: RenderPreset,
        withGraphics: Boolean,
    ): String {
        val safeName = project.name.replace(Regex("[\\r\\n\"':#]"), " ").trim().ifBlank { "Mpifor Project" }
        val defaultRes = "${preset.width}x${preset.height}"
        val defaultFps = preset.fps.toString()
        val defaultBitrate = "${(preset.bitrateBps / 1_000_000).coerceAtLeast(1)}M"
        val graphicsFlag = if (withGraphics) "true" else "false"

        return """
name: Render Mpifor Video ($safeName)

on:
  workflow_dispatch:
    inputs:
      resolution:
        description: "Output resolution (WIDTHxHEIGHT)"
        required: true
        default: "$defaultRes"
        type: choice
        options:
          - "1080x1920"
          - "720x1280"
          - "1920x1080"
          - "1280x720"
      fps:
        description: "Frames per second"
        required: true
        default: "$defaultFps"
        type: choice
        options:
          - "24"
          - "30"
          - "60"
      bitrate:
        description: "Video bitrate (e.g. 8M, 12M, 4M)"
        required: true
        default: "$defaultBitrate"
        type: string
      with_graphics:
        description: "Render HTML/CSS/GSAP overlay graphics"
        required: false
        default: $graphicsFlag
        type: boolean

permissions:
  contents: read

jobs:
  render:
    runs-on: ubuntu-latest
    timeout-minutes: 30
    steps:
      - name: Checkout repository
        uses: actions/checkout@v4

      - name: Setup Node.js
        uses: actions/setup-node@v4
        with:
          node-version: "22"

      - name: Install FFmpeg
        run: |
          sudo apt-get update
          sudo apt-get install -y --no-install-recommends ffmpeg

      - name: Install HyperFrames & Playwright Chromium
        run: |
          npm init -y > /dev/null 2>&1 || true
          npm install --no-save playwright @hyperframes/cli || npm install --no-save playwright
          npx playwright install --with-deps chromium

      - name: Render deterministic MP4
        env:
          RES: ${'$'}{{ inputs.resolution }}
          FPS: ${'$'}{{ inputs.fps }}
          BITRATE: ${'$'}{{ inputs.bitrate }}
          WITH_GRAPHICS: ${'$'}{{ inputs.with_graphics }}
        run: |
          WIDTH=${'$'}(echo "${'$'}RES" | cut -d'x' -f1)
          HEIGHT=${'$'}(echo "${'$'}RES" | cut -d'x' -f2)
          if npx --no-install hyperframes --help > /dev/null 2>&1; then
            npx --no-install hyperframes render \
              --input index.html \
              --output output.mp4 \
              --width "${'$'}WIDTH" \
              --height "${'$'}HEIGHT" \
              --fps "${'$'}FPS" \
              --bitrate "${'$'}BITRATE" || node render_mpifor.mjs "${'$'}WIDTH" "${'$'}HEIGHT" "${'$'}FPS" "${'$'}BITRATE" "${'$'}WITH_GRAPHICS"
          else
            node render_mpifor.mjs "${'$'}WIDTH" "${'$'}HEIGHT" "${'$'}FPS" "${'$'}BITRATE" "${'$'}WITH_GRAPHICS"
          fi

      - name: Upload rendered MP4 artifact
        uses: actions/upload-artifact@v4
        with:
          name: mpifor-output-mp4
          path: output.mp4
          if-no-files-found: error
          retention-days: 14
        """.trimIndent() + "\n"
    }

    /**
     * Deterministic headless Chromium + FFmpeg fallback script bundled alongside the workflow
     * and Colab notebook so rendering always succeeds even if the HyperFrames CLI flag syntax changes.
     */
    fun generateRenderScriptMjs(defaultDurationSec: Double): String {
        val fallbackDur = if (defaultDurationSec > 0.0) defaultDurationSec else 5.0
        return """
import fs from 'node:fs';
import path from 'node:path';
import http from 'node:http';
import { spawn } from 'node:child_process';
import { chromium } from 'playwright';

const width = parseInt(process.argv[2] || '1080', 10);
const height = parseInt(process.argv[3] || '1920', 10);
const fps = parseInt(process.argv[4] || '30', 10);
const bitrate = process.argv[5] || '8M';
const withGraphics = (process.argv[6] ?? 'true') !== 'false';

const projectMeta = fs.existsSync('mpifor.project.json')
  ? JSON.parse(fs.readFileSync('mpifor.project.json', 'utf8'))
  : {};
const entryHtml = fs.existsSync('index.html')
  ? 'index.html'
  : (fs.existsSync('compositions/index.html') ? 'compositions/index.html' : null);
if (!entryHtml) {
  throw new Error('No index.html or compositions/index.html found.');
}

const htmlText = fs.readFileSync(entryHtml, 'utf8');
const durMatch = htmlText.match(/data-duration=["']([0-9]+(?:\.[0-9]+)?)["']/);
const durationSec = Math.max(0.5, Number(durMatch?.[1] || projectMeta.durationSec || $fallbackDur));
const compMatch = htmlText.match(/data-composition-id=["']([^"']+)["']/);
const compId = compMatch?.[1] || 'main';
const totalFrames = Math.max(1, Math.round(durationSec * fps));

const mimeTypes = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'application/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.json': 'application/json; charset=utf-8',
  '.svg': 'image/svg+xml',
  '.png': 'image/png',
  '.jpg': 'image/jpeg',
  '.jpeg': 'image/jpeg',
  '.webp': 'image/webp',
  '.mp4': 'video/mp4',
  '.m4a': 'audio/mp4',
  '.wav': 'audio/wav',
  '.woff2': 'font/woff2',
  '.ttf': 'font/ttf',
};

const rootDir = path.resolve('.');
const server = http.createServer((req, res) => {
  const reqPath = decodeURIComponent((req.url || '/').split('?')[0]);
  const cleanRel = reqPath === '/' ? entryHtml : reqPath.replace(/^\/+/, '');
  const fullPath = path.resolve(rootDir, cleanRel);
  if (!fullPath.startsWith(rootDir + path.sep) && fullPath !== rootDir) {
    res.writeHead(403);
    res.end('Forbidden');
    return;
  }
  if (!fs.existsSync(fullPath) || fs.statSync(fullPath).isDirectory()) {
    res.writeHead(404);
    res.end('Not found');
    return;
  }
  const ext = path.extname(fullPath).toLowerCase();
  res.writeHead(200, { 'Content-Type': mimeTypes[ext] || 'application/octet-stream' });
  fs.createReadStream(fullPath).pipe(res);
});

await new Promise((resolve) => server.listen(0, '127.0.0.1', resolve));
const port = server.address().port;
const baseUrl = `http://127.0.0.1:${'$'}{port}/`;

const framesDir = path.resolve('.mpifor_frames');
fs.rmSync(framesDir, { recursive: true, force: true });
fs.mkdirSync(framesDir, { recursive: true });

const browser = await chromium.launch({ headless: true });
const page = await browser.newPage({ viewport: { width, height }, deviceScaleFactor: 1 });
await page.goto(baseUrl, { waitUntil: 'networkidle' });

for (let i = 0; i < totalFrames; i++) {
  const t = i / fps;
  if (withGraphics) {
    await page.evaluate(({ id, time }) => {
      const tl = window.__timelines && window.__timelines[id];
      if (tl && typeof tl.seek === 'function') tl.seek(time);
    }, { id: compId, time: t });
  }
  const framePath = path.join(framesDir, `frame_${'$'}{String(i).padStart(6, '0')}.png`);
  await page.screenshot({ path: framePath, omitBackground: false });
  if (i % Math.max(1, fps) === 0 || i === totalFrames - 1) {
    console.log(`Rendered frame ${'$'}{i + 1}/${'$'}{totalFrames}`);
  }
}

await browser.close();
server.close();

const ffmpegArgs = [
  '-y',
  '-framerate', String(fps),
  '-i', path.join(framesDir, 'frame_%06d.png'),
];

const sourceRel = projectMeta.sourceVideoRelativePath;
if (sourceRel && fs.existsSync(sourceRel)) {
  ffmpegArgs.push('-i', sourceRel, '-map', '0:v:0', '-map', '1:a:0?', '-shortest');
}

ffmpegArgs.push(
  '-c:v', 'libx264',
  '-pix_fmt', 'yuv420p',
  '-b:v', bitrate,
  '-movflags', '+faststart',
  'output.mp4',
);

await new Promise((resolve, reject) => {
  const proc = spawn('ffmpeg', ffmpegArgs, { stdio: 'inherit' });
  proc.on('exit', (code) => code === 0 ? resolve() : reject(new Error(`ffmpeg exited with ${'$'}{code}`)));
  proc.on('error', reject);
});

fs.rmSync(framesDir, { recursive: true, force: true });
console.log('Done -> output.mp4');
        """.trimIndent() + "\n"
    }

    /**
     * Generates a valid nbformat v4 Google Colab notebook JSON.
     */
    fun generateColabNotebookJson(
        project: VideoProject,
        preset: RenderPreset,
        withGraphics: Boolean,
    ): String {
        val bitrateM = "${(preset.bitrateBps / 1_000_000).coerceAtLeast(1)}M"
        val graphicsFlag = if (withGraphics) "true" else "false"
        val safeTitle = project.name.ifBlank { "Mpifor Project" }

        val mdIntro = """
# Mpifor Cloud Render — $safeTitle
Render your exported `.mpifor.zip` project using Node.js, HyperFrames / Playwright Chromium, and FFmpeg.

**Default preset:** `${preset.width}x${preset.height}` · `${preset.fps} fps` · `$bitrateM`
        """.trimIndent()

        val cell1Install = """
# 1. Install Node.js 22, FFmpeg, Playwright Chromium, and HyperFrames CLI
!apt-get update -qq && apt-get install -y -qq ffmpeg curl > /dev/null
!curl -fsSL https://deb.nodesource.com/setup_22.x | bash - > /dev/null
!apt-get install -y -qq nodejs > /dev/null
!node -v && npm -v && ffmpeg -version | head -n 1
!npm init -y > /dev/null 2>&1
!npm install --no-save playwright @hyperframes/cli || npm install --no-save playwright
!npx playwright install --with-deps chromium
        """.trimIndent()

        val cell2Upload = """
# 2. Upload <project>.mpifor.zip (or mount Google Drive) and extract safely
import os, zipfile
from pathlib import Path

USE_GOOGLE_DRIVE = False  # Set True if you prefer reading the zip from Google Drive
DRIVE_ZIP_PATH = "/content/drive/MyDrive/project.mpifor.zip"

if USE_GOOGLE_DRIVE:
    from google.colab import drive
    drive.mount('/content/drive')
    zip_path = DRIVE_ZIP_PATH
else:
    from google.colab import files
    uploaded = files.upload()
    zip_path = next(iter(uploaded.keys()))

work_dir = Path("/content/mpifor_project").resolve()
work_dir.mkdir(parents=True, exist_ok=True)

with zipfile.ZipFile(zip_path, 'r') as zf:
    for info in zf.infolist():
        target = (work_dir / info.filename).resolve()
        if not str(target).startswith(str(work_dir) + os.sep) and target != work_dir:
            raise ValueError(f"Blocked unsafe zip path: {info.filename}")
        if info.is_dir():
            target.mkdir(parents=True, exist_ok=True)
        else:
            target.parent.mkdir(parents=True, exist_ok=True)
            with zf.open(info, 'r') as src, open(target, 'wb') as dst:
                while True:
                    chunk = src.read(65536)
                    if not chunk:
                        break
                    dst.write(chunk)

%cd /content/mpifor_project
!ls -la
        """.trimIndent()

        val cell3Render = """
# 3. Render output.mp4 with your selected resolution, FPS, and bitrate
WIDTH = ${preset.width}
HEIGHT = ${preset.height}
FPS = ${preset.fps}
BITRATE = "$bitrateM"
WITH_GRAPHICS = "$graphicsFlag"

!if [ -f render_mpifor.mjs ]; then \
  node render_mpifor.mjs {WIDTH} {HEIGHT} {FPS} {BITRATE} {WITH_GRAPHICS}; \
else \
  npx --no-install hyperframes render --input index.html --output output.mp4 --width {WIDTH} --height {HEIGHT} --fps {FPS} --bitrate {BITRATE}; \
fi
!ls -lh output.mp4
        """.trimIndent()

        val cell4Download = """
# 4. Automatically download finished output.mp4
from google.colab import files
files.download("output.mp4")
        """.trimIndent()

        val notebook: JsonObject = buildJsonObject {
            put("nbformat", 4)
            put("nbformat_minor", 5)
            putJsonObject("metadata") {
                putJsonObject("colab") {
                    put("name", "render_mpifor.ipynb")
                    put("provenance", buildJsonArray {})
                }
                putJsonObject("kernelspec") {
                    put("display_name", "Python 3")
                    put("name", "python3")
                }
                putJsonObject("language_info") {
                    put("name", "python")
                }
            }
            putJsonArray("cells") {
                add(markdownCell(mdIntro))
                add(codeCell(cell1Install))
                add(codeCell(cell2Upload))
                add(codeCell(cell3Render))
                add(codeCell(cell4Download))
            }
        }
        return prettyJson.encodeToString(JsonObject.serializer(), notebook) + "\n"
    }

    private fun markdownCell(text: String): JsonObject = buildJsonObject {
        put("cell_type", "markdown")
        putJsonObject("metadata") {}
        putJsonArray("source") {
            toSourceLines(text).forEach { add(JsonPrimitive(it)) }
        }
    }

    private fun codeCell(code: String): JsonObject = buildJsonObject {
        put("cell_type", "code")
        put("execution_count", kotlinx.serialization.json.JsonNull)
        putJsonObject("metadata") {}
        putJsonArray("outputs") {}
        putJsonArray("source") {
            toSourceLines(code).forEach { add(JsonPrimitive(it)) }
        }
    }

    private fun toSourceLines(text: String): List<String> {
        val lines = text.split('\n')
        return lines.mapIndexed { idx, line -> if (idx < lines.lastIndex) "$line\n" else line }
    }
}
