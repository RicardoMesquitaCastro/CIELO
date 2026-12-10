"""Check the Git index or a committed tree for sensitive material."""

import argparse
import hashlib
import os
from pathlib import PurePosixPath
import re
import subprocess
import sys


MAX_BLOB_BYTES = 16 * 1024 * 1024
OBJECT_ID = re.compile(rb"(?:[0-9a-f]{40}|[0-9a-f]{64})")
PRIVATE_DIRECTORIES = {
    "auditoria_exposicao", ".ssh", ".aws", ".gnupg", ".azure", ".kube",
    ".codex", ".agents", "private_reports", "internal_artifacts",
}
SENSITIVE_NAMES = {"id_rsa", "id_ed25519", "credentials.json", ".netrc", ".npmrc"}
PUBLIC_ENV_SUFFIXES = (".example", ".sample", ".template")
PRIVATE_EXTENSIONS = {".key", ".p12", ".pfx", ".jks", ".keystore"}

PATTERNS = {
    "private_key": r"-----BEGIN (?:[A-Z0-9 ]+ )?PRIVATE KEY(?: BLOCK)?-----",
    "provider_token": (
        r"\b(?:gh[pousr]_[a-z0-9]{30,}|github_pat_[a-z0-9_]{30,}"
        r"|glpat-[a-z0-9_-]{18,}|xox[baprs]-[a-z0-9-]{12,}"
        r"|sk-(?:proj-|ant-)?[a-z0-9_-]{20,}|(?:AKIA|ASIA)[A-Z0-9]{16}"
        r"|AIza[a-z0-9_-]{35}|npm_[a-z0-9]{30,}|hf_[a-z0-9]{25,}"
        r"|sk_live_[a-z0-9]{16,}|whsec_[a-z0-9]{20,}"
        r"|SG\.[a-z0-9_-]{18,}\.[a-z0-9_-]{25,})\b"
    ),
    "structured_token": r"\beyJ[a-z0-9_-]{8,}\.eyJ[a-z0-9_-]{8,}\.[a-z0-9_-]{16,}\b",
    "credentials_in_url": (
        r"\b(?:https?|ssh|postgres(?:ql)?|mysql|mongodb(?:\+srv)?|redis|amqps?)"
        r"://[^/\s:@]+:[^/\s@]+@"
    ),
    "authorization_literal": (
        r"\b(?:Bearer|Basic)\s+(?!example|placeholder|your[_-]|dummy|redacted)"
        r"[a-z0-9_+=./-]{18,}"
    ),
    "secret_in_query": (
        r"[?&](?:access_token|api_key|client_secret|password|passwd|signature|sig)"
        r"=[a-z0-9_=%+./-]{16,}"
    ),
    "personal_path": (
        r"\b[a-z]:[\\/]+(?:Users|Documents and Settings)[\\/]+[^\\/\s<>]+"
        r"|(?<![\w/:])/(?:Users|home)/[^/\s<>]+/"
    ),
    "personal_email": (
        r"\b[a-z0-9_.+%-]+@(?:gmail\.com|outlook\.com|hotmail\.com|yahoo\.com"
        r"|icloud\.com|protonmail\.com|proton\.me)\b"
    ),
    "internal_host": (
        r"\b(?:https?|ssh|wss?|postgresql|mysql|redis)://"
        r"(?:[a-z0-9-]+\.)+(?:internal|corp|lan)(?=[:/\"'\s]|$)"
    ),
    "private_material_marker": (
        r"(?m)^\s*(?:[#;]\s*)?(?:CLASSIFICATION|CLASSIFICA[CÇ][AÃ]O)"
        r"\s*[:=]\s*(?:CONFIDENTIAL|CONFIDENCIAL|RESTRICTED|RESTRITO)\b"
    ),
}
PATTERNS = {name: re.compile(pattern, re.IGNORECASE) for name, pattern in PATTERNS.items()}
ASSIGNMENT = re.compile(
    r"""(?<![\w.-])(?:[a-z0-9]+[_.-])*(?:api[_-]?key|client[_-]?secret|"""
    r"""secret[_-]?key|access[_-]?token|auth[_-]?token|refresh[_-]?token|"""
    r"""password|passwd|senha|token)["']?\s*[:=]\s*"""
    r"""(?:"(?P<double>[^"\r\n]+)"|'(?P<single>[^'\r\n]+)'|(?P<bare>[\w{}$<>%./+=:@!-]+)(?=$|[ \t;,)\]#]))""",
    re.IGNORECASE,
)
PLACEHOLDER = re.compile(
    r"^(?:<[^<>]+>|\$\{[^}]+}|%[^%]+%|"
    r"(?:example|placeholder|dummy|redacted|changeme|your|replace[_-]me|"
    r"synthetic|sintetico)(?:$|[-_]))",
    re.IGNORECASE,
)


class InspectionError(Exception):
    """A bounded, sanitized inspection failure."""


def path_findings(path):
    parts = PurePosixPath(path.decode("utf-8", errors="surrogateescape").lower()).parts
    name = parts[-1]
    if PRIVATE_DIRECTORIES.intersection(parts):
        yield "protected_directory"
    if name in SENSITIVE_NAMES or PurePosixPath(name).suffix in PRIVATE_EXTENSIONS:
        yield "sensitive_configuration_file"
    if (name == ".env" or name.startswith(".env.")) and not name.endswith(PUBLIC_ENV_SUFFIXES):
        yield "environment_file"


def location(path):
    return "ref-" + hashlib.sha256(path).hexdigest()[:16]


def content_findings(content):
    encoding = "utf-16" if content.startswith((b'\xff\xfe', b'\xfe\xff')) else "utf-8-sig"
    text = content.decode(encoding, errors="replace")
    for line_number, line in enumerate(text.splitlines(), 1):
        for category, matcher in PATTERNS.items():
            if matcher.search(line):
                yield category, line_number
        for match in ASSIGNMENT.finditer(line):
            value = match.group("double") or match.group("single") or match.group("bare")
            if len(value) >= 8 and not PLACEHOLDER.match(value):
                yield "possible_secret_assignment", line_number
                break


def local_git(args):
    env = os.environ.copy()
    env.update(GIT_OPTIONAL_LOCKS="0", GIT_NO_LAZY_FETCH="1",
               GIT_TERMINAL_PROMPT="0", GIT_ALLOW_PROTOCOL="")
    return ["git", *args], env


def git_output(*args):
    command, env = local_git(args)
    result = subprocess.run(command, env=env, stdout=subprocess.PIPE, stderr=subprocess.DEVNULL)
    if result.returncode:
        raise InspectionError("git_metadata_unavailable")
    return result.stdout


def entries(tree):
    if tree is None:
        data = git_output("ls-files", "--stage", "-z")
    else:
        tree_id = git_output("rev-parse", "--verify", "--end-of-options", tree + "^{tree}").strip()
        if not OBJECT_ID.fullmatch(tree_id):
            raise InspectionError("invalid_tree")
        data = git_output("ls-tree", "-r", "-z", tree_id.decode("ascii"))
    for record in data.split(b"\0"):
        if not record:
            continue
        header, path = record.split(b"\t", 1)
        if tree is None:
            mode, object_id, stage = header.split()
        else:
            mode, _, object_id = header.split()
            stage = b"0"
        yield mode, object_id, stage, path


def blob_findings(path, object_id, process):
    if not OBJECT_ID.fullmatch(object_id):
        raise InspectionError("invalid_object_id")
    process.stdin.write(object_id + b"\n")
    process.stdin.flush()
    header = process.stdout.readline().split()
    if len(header) != 3 or header[:2] != [object_id, b"blob"]:
        raise InspectionError("blob_unavailable")
    size = int(header[2])
    if size > MAX_BLOB_BYTES:
        raise InspectionError("oversized_blob_requires_manual_review")
    data = process.stdout.read(size)
    if len(data) != size or process.stdout.read(1) != b"\n":
        raise InspectionError("incomplete_blob")
    reported = set()
    for category, line in content_findings(data):
        if category not in reported:
            print(f"{category} {location(path)} line={line}")
            reported.add(category)
        if category not in {"personal_path", "personal_email", "internal_host", "private_material_marker"}:
            break
    return len(reported)


def inspect(tree):
    command, env = local_git(["cat-file", "--batch"])
    inspected = 0
    finding_count = 0
    process = subprocess.Popen(command, env=env, stdin=subprocess.PIPE,
                               stdout=subprocess.PIPE, stderr=subprocess.DEVNULL)
    try:
        for mode, object_id, stage, path in entries(tree):
            inspected += 1
            protected = list(path_findings(path))
            if protected:
                for category in protected:
                    print(f"{category} {location(path)}")
                finding_count += len(protected)
                continue
            if stage != b"0" or mode in {b"120000", b"160000"}:
                print(f"special_entry_requires_manual_review {location(path)}")
                finding_count += 1
                continue
            try:
                finding_count += blob_findings(path, object_id, process)
            except InspectionError as problem:
                print(f"{problem} {location(path)}")
                return 2
        print(f"entries={inspected} findings={finding_count}")
        return int(bool(finding_count))
    finally:
        process.stdin.close()
        process.stdout.close()
        process.wait()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--tree", metavar="REF", help="inspect a committed tree instead of the index")
    args = parser.parse_args()
    try:
        return inspect(args.tree)
    except (InspectionError, OSError, ValueError):
        print("inspection_incomplete")
        return 2


if __name__ == "__main__":
    sys.exit(main())
