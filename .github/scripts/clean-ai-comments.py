#!/usr/bin/env python3
"""Find and remove high-confidence AI editing narration using language lexers."""
import argparse
import re
from pathlib import Path

from pygments import lex
from pygments.lexers import get_lexer_for_filename
from pygments.token import Comment

EXTENSIONS = {
    ".java", ".js", ".mjs", ".cjs", ".ts", ".tsx", ".jsx", ".css",
    ".html", ".htm", ".xml", ".py", ".sh", ".bash", ".jsonc",
    ".yml", ".yaml",
}

PROTECTED = re.compile(
    r"(?:SPDX-|copyright|all rights reserved|@license|@preserve|"
    r"\bTODO\b|\bFIXME\b|\bHACK\b|\bXXX\b|\bBUG\b|"
    r"\bSECURITY\b|\bWARNING\b|codeql|eslint|stylelint|prettier|"
    r"sourceMappingURL|istanbul|c8 ignore|noinspection|"
    r"@ts-(?:ignore|expect-error)|\bnoqa\b|type:\s*ignore|"
    r"region\b|endregion\b|pragma\b|@formatter\b)",
    re.IGNORECASE,
)
EXPLICIT_USER_EXAMPLE = re.compile(
    r"^malformed\s+basic\s+credentials\s+are\s+still\s+failed\s+authentication\s+attempts[.!]?$",
    re.IGNORECASE,
)
STATUS_ONLY = re.compile(
    r"^(?:added\s+it|done\s+it|updated\s+this|fixed\s+this\s+section|"
    r"changes?\s+made\s+by\s+(?:ai|chatgpt|copilot)|added\s+this\s+function|"
    r"updated\s+by\s+(?:ai|chatgpt|copilot)|changes?\s+completed|"
    r"task\s+completed|implementation\s+completed|work\s+completed)[.!]?$",
    re.IGNORECASE,
)
ACTION_VERBS = (
    r"added|updated|modified|changed|fixed|implemented|created|refactored|"
    r"optimized|improved|enhanced|removed|replaced|adjusted|corrected|"
    r"completed|finished|introduced|integrated|configured|reworked|rewrote|"
    r"revised|simplified|cleaned\s+up|converted|migrated"
)
NARRATION = [
    re.compile(r"^(?:i|we)\s+(?:have\s+)?(?:" + ACTION_VERBS + r")\b", re.I),
    re.compile(
        r"^(?:note\s*:\s*)?(?:" + ACTION_VERBS + r")\s+(?:(?:this|the|these|new|a|an)\s+){0,2}"
        r"(?:it|function|method|section|block|logic|code|implementation|"
        r"handler|class|helper|style|styles|feature|change|changes|update|updates|"
        r"comment|comments|condition|flow|branch|validation|check|support)\b",
        re.I,
    ),
    re.compile(
        r"^(?:here(?:'s|\s+is)|as\s+requested|for\s+completeness|"
        r"in\s+this\s+(?:update|change|implementation)|"
        r"the\s+following\s+(?:code|logic|implementation|section|method|function))\b",
        re.I,
    ),
    re.compile(
        r"^(?:this|the)\s+(?:new\s+)?(?:change|update|implementation|section|block|"
        r"code)\b.*\b(?:" + ACTION_VERBS + r")\b",
        re.I,
    ),
    re.compile(
        r"^(?:new|updated|added|modified|improved|enhanced)\s+"
        r"(?:[a-z0-9_-]+\s+){0,4}(?:helper|function|method|class|logic|handler|"
        r"block|section|code|style|rule|feature)\b",
        re.I,
    ),
]
REPEATED_WORD = re.compile(r"\b([a-z][a-z0-9_-]{2,})\s+\1\b", re.I)
MARKUP_ESCAPE = re.compile(r"\\([*#])")
MARKUP_ARTIFACT = re.compile(r"\*(?:\s*\*)+\s*#+\s*(?:\*\s*)+")


def normalize_comment(raw: str) -> str:
    text = raw.strip()
    for start, end in (("//", ""), ("#", ""), ("/*", "*/"), ("<!--", "-->")):
        if text.startswith(start):
            text = text[len(start):]
            if end and text.endswith(end):
                text = text[:-len(end)]
            break
    lines = []
    for line in text.splitlines():
        line = re.sub(r"^\s*\*\s?", "", line).strip()
        if line:
            lines.append(line)
    return re.sub(r"\s+", " ", " ".join(lines)).strip()


def ai_comment_reason(raw: str, token_type) -> str:
    if "Hashbang" in str(token_type) or "Preproc" in str(token_type) or "Special" in str(token_type):
        return ""
    body = normalize_comment(raw)
    if not body:
        return ""
    artifact_body = MARKUP_ESCAPE.sub(r"\1", body)
    if MARKUP_ARTIFACT.search(artifact_body) and not PROTECTED.search(body):
        return "decorative comment marker artifact"
    if PROTECTED.search(body):
        return ""
    if EXPLICIT_USER_EXAMPLE.fullmatch(body):
        return "explicitly identified AI narration example"
    if STATUS_ONLY.fullmatch(body):
        return "generic editing-status narration"
    if re.search(r"\b(?:ai-generated|generated\s+by\s+ai|chatgpt|copilot\s+added|"
                 r"as\s+an\s+ai|language\s+model)\b", body, re.I):
        return "AI authorship or assistant narration"
    for pattern in NARRATION:
        if pattern.search(body):
            return "implementation/editing narration"
    if REPEATED_WORD.search(body):
        return "duplicated-word comment artifact"
    return ""


def clean_source(source: str, filename: str):
    lexer = get_lexer_for_filename(filename, stripnl=False, ensurenl=False)
    edits = []
    offset = 0
    removed = []
    for token_type, value in lex(source, lexer):
        end = offset + len(value)
        if token_type in Comment:
            reason = ai_comment_reason(value, token_type)
            if reason:
                line = source.count("\n", 0, offset) + 1
                start = offset
                line_start = source.rfind("\n", 0, offset) + 1
                if not source[line_start:offset].strip():
                    start = line_start
                else:
                    while start > line_start and source[start - 1] in " \t":
                        start -= 1
                replacement = re.sub(r"[^\r\n]", "", source[start:end])
                edits.append((start, end, replacement))
                removed.append((line, reason, normalize_comment(value)[:180]))
        offset = end

    for start, end, replacement in reversed(edits):
        source = source[:start] + replacement + source[end:]
    return source, removed


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("roots", nargs="+", type=Path)
    parser.add_argument("--report", required=True, type=Path)
    args = parser.parse_args()
    removed = []
    scanned = 0

    for root in args.roots:
        if not root.exists():
            continue
        paths = [root] if root.is_file() else root.rglob("*")
        for path in paths:
            if not path.is_file() or path.suffix.lower() not in EXTENSIONS:
                continue
            try:
                source = path.read_text(encoding="utf-8")
                cleaned, findings = clean_source(source, path.name)
            except (OSError, UnicodeDecodeError, LookupError, ValueError):
                continue
            scanned += 1
            if findings:
                path.write_text(cleaned, encoding="utf-8")
                for line, reason, excerpt in findings:
                    removed.append(f"{path}:{line} | {reason} | {excerpt}")

    args.report.parent.mkdir(parents=True, exist_ok=True)
    details = "\n".join("- " + item for item in removed) if removed else "- No high-confidence AI narration found."
    args.report.write_text(
        "# AI comment detection and cleanup\n\n"
        + f"Files scanned: {scanned}\n\nRemoved: "
        + str(len(removed))
        + "\n\n"
        + details
        + "\n",
        encoding="utf-8",
    )
    print(f"Scanned {scanned} source files; removed {len(removed)} high-confidence AI narration comment(s).")


if __name__ == "__main__":
    main()
