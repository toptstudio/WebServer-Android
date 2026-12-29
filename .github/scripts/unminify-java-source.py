#!/usr/bin/env python3
"""Restore readable Java formatting with the repository-pinned google-java-format JAR."""
from __future__ import annotations
import argparse
import os
import shutil
import subprocess
import tempfile
from pathlib import Path


def collect_java_files(roots: list[Path]) -> list[Path]:
    paths: list[Path] = []
    seen: set[Path] = set()
    for root in roots:
        if not root.exists():
            raise FileNotFoundError(f"Java source root does not exist: {root}")
        candidates = [root] if root.is_file() else sorted(root.rglob("*.java"))
        for path in candidates:
            if path.is_file() and path.suffix == ".java":
                resolved = path.resolve()
                if resolved not in seen:
                    seen.add(resolved)
                    paths.append(path)
    if not paths:
        raise ValueError("No Java source files were found.")
    return paths


def run_formatter(java_command: str, formatter_jar: Path, staged_paths: list[Path]) -> None:
    command = [java_command, "-jar", str(formatter_jar), "--replace"]
    command.extend(str(path) for path in staged_paths)
    result = subprocess.run(command, capture_output=True, text=True, check=False)
    if result.returncode != 0:
        details = (result.stderr or result.stdout or "").strip()
        raise RuntimeError(
            "google-java-format failed during staged preflight"
            + (f": {details}" if details else f" (exit {result.returncode})")
        )


def publish_atomically(replacements: list[tuple[Path, bytes, bytes, int]]) -> None:
    staged: list[tuple[str, Path, bytes, int]] = []
    replaced: list[tuple[Path, bytes, int]] = []
    try:
        for path, original, formatted, mode in replacements:
            descriptor, temporary = tempfile.mkstemp(
                prefix=f".{path.name}.unminify.", dir=str(path.parent)
            )
            try:
                with os.fdopen(descriptor, "wb") as handle:
                    handle.write(formatted)
                    handle.flush()
                    os.fsync(handle.fileno())
                os.chmod(temporary, mode)
            except Exception:
                if os.path.exists(temporary):
                    os.unlink(temporary)
                raise
            staged.append((temporary, path, original, mode))
        for temporary, path, original, mode in staged:
            os.replace(temporary, path)
            replaced.append((path, original, mode))
    except Exception:
        for path, original, mode in reversed(replaced):
            descriptor, temporary = tempfile.mkstemp(
                prefix=f".{path.name}.restore.", dir=str(path.parent)
            )
            try:
                with os.fdopen(descriptor, "wb") as handle:
                    handle.write(original)
                    handle.flush()
                    os.fsync(handle.fileno())
                os.chmod(temporary, mode)
                os.replace(temporary, path)
            finally:
                if os.path.exists(temporary):
                    os.unlink(temporary)
        raise
    finally:
        for temporary, _, _, _ in staged:
            if os.path.exists(temporary):
                os.unlink(temporary)


def unminify_roots(
    roots: list[Path],
    formatter_jar: Path,
    *,
    write: bool = True,
    java_command: str = "java",
) -> tuple[int, int, int, int]:
    if not formatter_jar.is_file():
        raise FileNotFoundError(f"Formatter JAR does not exist: {formatter_jar}")
    if not (os.path.isabs(java_command) and Path(java_command).is_file()) and shutil.which(java_command) is None:
        raise FileNotFoundError(f"Java runtime was not found: {java_command}")
    paths = collect_java_files(roots)
    originals = {path: path.read_bytes() for path in paths}
    modes = {path: path.stat().st_mode & 0o7777 for path in paths}
    before_total = sum(len(value) for value in originals.values())

    with tempfile.TemporaryDirectory(prefix="java-unminify-preflight-") as temporary_root:
        stage_root = Path(temporary_root) / "stage"
        verify_root = Path(temporary_root) / "verify"
        stage_root.mkdir()
        verify_root.mkdir()
        staged_paths: list[Path] = []
        staged_by_original: dict[Path, Path] = {}
        for index, path in enumerate(paths):
            staged = stage_root / f"{index:06d}-{path.name}"
            staged.write_bytes(originals[path])
            staged_paths.append(staged)
            staged_by_original[path] = staged

        # Format staged copies first, so parse errors cannot partially edit the source tree.
        run_formatter(java_command, formatter_jar, staged_paths)
        first_outputs = {path: staged_by_original[path].read_bytes() for path in paths}
        if any(not value.strip() for value in first_outputs.values()):
            raise RuntimeError("Formatter produced an empty Java source file.")

        verify_paths: list[Path] = []
        verify_by_original: dict[Path, Path] = {}
        for index, path in enumerate(paths):
            verify = verify_root / f"{index:06d}-{path.name}"
            verify.write_bytes(first_outputs[path])
            verify_paths.append(verify)
            verify_by_original[path] = verify
        run_formatter(java_command, formatter_jar, verify_paths)
        for path in paths:
            if verify_by_original[path].read_bytes() != first_outputs[path]:
                raise RuntimeError(f"Formatter output is not idempotent for {path}.")

        changed = [
            (path, originals[path], first_outputs[path], modes[path])
            for path in paths if originals[path] != first_outputs[path]
        ]
        after_total = sum(len(first_outputs[path]) for path in paths)
        if write and changed:
            publish_atomically(changed)
    return len(paths), before_total, after_total, len(changed)


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("roots", nargs="+", type=Path)
    parser.add_argument("--formatter-jar", type=Path, required=True)
    parser.add_argument("--java", default="java", help="Java executable or absolute path.")
    parser.add_argument("--check", action="store_true", help="Check formatting without changing files.")
    args = parser.parse_args()
    files, before, after, changed = unminify_roots(
        args.roots, args.formatter_jar, write=not args.check, java_command=args.java
    )
    action = "would restore" if args.check else "restored"
    print(
        f"Readability formatting {action} for {changed}/{files} Java files "
        f"({before} -> {after} bytes)."
    )
    if args.check and changed:
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
