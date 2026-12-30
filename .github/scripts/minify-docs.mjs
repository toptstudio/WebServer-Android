#!/usr/bin/env node
import { cp, mkdir, readFile, readdir, rm, writeFile } from "node:fs/promises";
import { createRequire } from "node:module";
import path from "node:path";
import { pathToFileURL } from "node:url";

const [sourceArgument, outputArgument] = process.argv.slice(2);
if (!sourceArgument || !outputArgument) {
  throw new Error("Usage: minify-docs.mjs <source-docs-dir> <output-dir>");
}

const sourceRoot = path.resolve(sourceArgument);
const outputRoot = path.resolve(outputArgument);
if (sourceRoot === outputRoot || outputRoot.startsWith(sourceRoot + path.sep)) {
  throw new Error("Output directory must be separate from and outside the source directory.");
}

const nodeModules = process.env.DOCS_MINIFIER_NODE_MODULES;
if (!nodeModules) {
  throw new Error("DOCS_MINIFIER_NODE_MODULES must point to the installed minifier packages.");
}

const require = createRequire(import.meta.url);
async function loadPackage(name) {
  const resolved = require.resolve(name, { paths: [nodeModules] });
  const imported = await import(pathToFileURL(resolved).href);
  return imported.default ?? imported;
}

const htmlApi = await loadPackage("@minify-html/node");
const terser = await loadPackage("terser");
const postcss = await loadPackage("postcss");
const cssnano = await loadPackage("cssnano");

if (typeof htmlApi.minify !== "function" ||
    typeof terser.minify !== "function" ||
    typeof postcss !== "function" ||
    typeof cssnano !== "function") {
  throw new Error("A required minifier package did not expose its expected API.");
}

await rm(outputRoot, { recursive: true, force: true });
await mkdir(path.dirname(outputRoot), { recursive: true });
await cp(sourceRoot, outputRoot, { recursive: true, force: true });

async function collectFiles(directory) {
  const entries = await readdir(directory, { withFileTypes: true });
  const files = [];

  for (const entry of entries) {
    const absolute = path.join(directory, entry.name);
    if (entry.isDirectory()) {
      files.push(...await collectFiles(absolute));
    } else if (entry.isFile() && /\\.(?:html|css|js)$/i.test(entry.name)) {
      files.push(absolute);
    }
  }

  return files;
}

function report(relativePath, before, after) {
  const saved = before - after;
  const percentage = before ? ((saved / before) * 100).toFixed(1) : "0.0";
  const change = saved >= 0 ? "saved" : "added";
  console.log(
    "[minify] " + relativePath + ": " + before.toLocaleString("en-US") +
    " -> " + after.toLocaleString("en-US") + " bytes (" +
    Math.abs(saved).toLocaleString("en-US") + " " + change + ", " + percentage + "%)"
  );
}

const files = await collectFiles(outputRoot);
const cssProcessor = postcss([
  cssnano({
    preset: ["default", { discardComments: { removeAll: false } }],
  }),
]);

if (!files.length) {
  throw new Error("No HTML, CSS, or JavaScript files were found in the documentation site.");
}

for (const filePath of files) {
  const relativePath = path.relative(outputRoot, filePath).split(path.sep).join("/");
  const source = await readFile(filePath, "utf8");
  let output;

  if (/\\.html$/i.test(filePath)) {
    const minified = htmlApi.minify(Buffer.from(source, "utf8"), {
      minify_css: true,
      minify_js: true,
      keep_comments: true,
      keep_closing_tags: true,
      keep_html_and_head_opening_tags: true,
    });
    output = Buffer.from(minified).toString("utf8");
  } else if (/\\.css$/i.test(filePath)) {
    const result = await cssProcessor.process(source, {
      from: filePath,
      map: false,
    });
    output = result.css;
  } else {
    const isModule = relativePath === "assets/js/app.js";
    const result = await terser.minify(source, {
      ecma: 2022,
      module: isModule,
      toplevel: true,
      compress: { passes: 2 },
      mangle: true,
      format: { comments: "some", ascii_only: false },
    });

    if (!result.code) {
      throw new Error("Terser returned empty output for " + relativePath);
    }
    output = result.code;
  }

  if (!output || !output.trim()) {
    throw new Error("Minification produced an empty file: " + relativePath);
  }

  await writeFile(filePath, output, "utf8");
  report(relativePath, Buffer.byteLength(source), Buffer.byteLength(output));
}

console.log("[minify] Finished " + files.length + " HTML/CSS/JS files in " + outputRoot);
