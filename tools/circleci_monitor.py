#!/usr/bin/env python3
"""Autonomous CircleCI API v2/v1.1 monitor, failure diagnoser, and artifact fetcher for SK_Player.

Security rules:
- Reads token ONLY from CIRCLE_TOKEN env var or ~/.config/circleci/token (must be chmod 600).
- Never prints, logs, or writes the token to stdout, stderr, or disk.
- Never sends Circle-Token to third-party artifact storage URLs (only to circleci.com).
- Free-tier read-only monitoring/artifact retrieval only (no paid services, releases, or merges).
"""

from __future__ import annotations

import argparse
import json
import os
import stat
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path
from typing import Any

DEFAULT_SLUG = "gh/InDevBase/SK_Player"
TERMINAL_WORKFLOW_STATUSES = {"success", "failed", "error", "canceled", "unauthorized", "failing"}
FINAL_WORKFLOW_STATUSES = {"success", "failed", "error", "canceled", "unauthorized"}
DEFAULT_CONFIG_DIR = Path(os.environ.get("XDG_CONFIG_HOME", str(Path.home() / ".config"))) / "circleci"
DEFAULT_TOKEN_FILE = DEFAULT_CONFIG_DIR / "token"
DEFAULT_SLUG_FILE = DEFAULT_CONFIG_DIR / "project_slug"


class CircleCIError(RuntimeError):
    """Raised when CircleCI API access or local credential validation fails."""


def redact_secret(text: str, token: str | None) -> str:
    """Removes any accidental occurrence of the API token from error messages."""
    if not token:
        return text
    return text.replace(token, "[REDACTED]")


def load_token(token_file: Path = DEFAULT_TOKEN_FILE) -> str:
    """Loads the CircleCI Personal API Token from env or a 0600 file outside Git."""
    env_tok = os.environ.get("CIRCLE_TOKEN", "").strip()
    if env_tok:
        return env_tok
    if not token_file.exists():
        raise CircleCIError(
            f"CircleCI token not configured. Save your Personal API Token to {token_file} "
            f"(chmod 600 {token_file}) or export CIRCLE_TOKEN."
        )
    mode = stat.S_IMODE(token_file.stat().st_mode)
    if mode & 0o077:
        raise CircleCIError(
            f"Refusing to read {token_file}: permissions are {oct(mode)} (must be 0o600). "
            f"Run: chmod 600 {token_file}"
        )
    token = token_file.read_text(encoding="utf-8").strip()
    if not token:
        raise CircleCIError(f"{token_file} is empty.")
    return token


def load_project_slug(cli_slug: str | None, slug_file: Path = DEFAULT_SLUG_FILE) -> str:
    """Resolves project slug from CLI, env, optional outside-Git config file, or default."""
    if cli_slug:
        return cli_slug.strip().strip("/")
    env_slug = os.environ.get("CIRCLE_PROJECT_SLUG", "").strip()
    if env_slug:
        return env_slug.strip("/")
    if slug_file.exists():
        saved = slug_file.read_text(encoding="utf-8").strip()
        if saved:
            return saved.strip("/")
    return DEFAULT_SLUG


def should_send_auth_header(url: str) -> bool:
    """Only send Circle-Token to official circleci.com hosts, never to signed S3 storage URLs."""
    parsed = urllib.parse.urlparse(url)
    host = (parsed.hostname or "").lower()
    return parsed.scheme == "https" and (host == "circleci.com" or host.endswith(".circleci.com"))


class CircleCIClient:
    def __init__(self, token: str, slug: str) -> None:
        self._token = token
        self.slug = slug

    def _request_bytes(self, url: str, accept_json: bool = True, timeout: int = 30) -> bytes:
        headers = {"User-Agent": "SKPlayer-CircleCI-Monitor/1.0"}
        if accept_json:
            headers["Accept"] = "application/json"
        if should_send_auth_header(url):
            headers["Circle-Token"] = self._token
        req = urllib.request.Request(url, headers=headers, method="GET")
        try:
            with urllib.request.urlopen(req, timeout=timeout) as resp:
                return resp.read()
        except urllib.error.HTTPError as exc:
            body = ""
            try:
                body = exc.read().decode("utf-8", errors="replace")[:300]
            except Exception:
                pass
            msg = f"HTTP {exc.code} for {urllib.parse.urlparse(url).path}: {body}"
            raise CircleCIError(redact_secret(msg, self._token)) from None
        except urllib.error.URLError as exc:
            msg = f"Network error for {urllib.parse.urlparse(url).netloc}: {exc.reason}"
            raise CircleCIError(redact_secret(msg, self._token)) from None

    def get_json(self, url: str) -> Any:
        raw = self._request_bytes(url, accept_json=True)
        return json.loads(raw.decode("utf-8"))

    def download_file(self, url: str, dest: Path) -> int:
        dest.parent.mkdir(parents=True, exist_ok=True)
        data = self._request_bytes(url, accept_json=False, timeout=120)
        dest.write_bytes(data)
        return len(data)

    def me(self) -> dict[str, Any]:
        return self.get_json("https://circleci.com/api/v2/me")

    def pipelines(self, branch: str | None = None) -> list[dict[str, Any]]:
        q = f"?branch={urllib.parse.quote(branch)}" if branch else ""
        url = f"https://circleci.com/api/v2/project/{self.slug}/pipeline{q}"
        return self.get_json(url).get("items", [])

    def pipeline_workflows(self, pipeline_id: str) -> list[dict[str, Any]]:
        url = f"https://circleci.com/api/v2/pipeline/{pipeline_id}/workflow"
        return self.get_json(url).get("items", [])

    def workflow_jobs(self, workflow_id: str) -> list[dict[str, Any]]:
        url = f"https://circleci.com/api/v2/workflow/{workflow_id}/job"
        return self.get_json(url).get("items", [])

    def job_artifacts(self, job_number: int) -> list[dict[str, Any]]:
        url = f"https://circleci.com/api/v2/project/{self.slug}/{job_number}/artifacts"
        return self.get_json(url).get("items", [])

    def job_tests(self, job_number: int) -> list[dict[str, Any]]:
        url = f"https://circleci.com/api/v2/project/{self.slug}/{job_number}/tests"
        return self.get_json(url).get("items", [])

    def job_details_v1(self, job_number: int) -> dict[str, Any]:
        """Fetches step-level output URLs via CircleCI v1.1 API (supports gh/ and circleci/ slugs)."""
        url = f"https://circleci.com/api/v1.1/project/{self.slug}/{job_number}"
        return self.get_json(url)


def select_pipeline(
    pipelines: list[dict[str, Any]],
    sha: str | None = None,
) -> dict[str, Any] | None:
    if not pipelines:
        return None
    if not sha:
        return pipelines[0]
    target = sha.strip().lower()
    for p in pipelines:
        rev = ((p.get("vcs") or {}).get("revision") or "").lower()
        if rev.startswith(target) or target.startswith(rev and rev[:7] or "___"):
            return p
    return None


def extract_failed_steps(job_v1: dict[str, Any]) -> list[dict[str, Any]]:
    failed: list[dict[str, Any]] = []
    for step in job_v1.get("steps", []):
        for action in step.get("actions", []):
            status = (action.get("status") or "").lower()
            exit_code = action.get("exit_code")
            if status in {"failed", "timedout", "infrastructure_fail"} or (
                isinstance(exit_code, int) and exit_code != 0
            ):
                failed.append(
                    {
                        "step": step.get("name", "unknown"),
                        "status": status,
                        "exit_code": exit_code,
                        "output_url": action.get("output_url"),
                    }
                )
    return failed


def fetch_step_log_text(client: CircleCIClient, output_url: str) -> str:
    """CircleCI v1.1 output_url returns a JSON array of {message, time, type} chunks."""
    raw = client._request_bytes(output_url, accept_json=True, timeout=60)
    try:
        chunks = json.loads(raw.decode("utf-8", errors="replace"))
        if isinstance(chunks, list):
            return "".join(str(c.get("message", "")) for c in chunks if isinstance(c, dict))
    except Exception:
        pass
    return raw.decode("utf-8", errors="replace")


def diagnose_job(
    client: CircleCIClient,
    job_number: int,
    out_dir: Path,
    tail_lines: int = 60,
) -> dict[str, Any]:
    out_dir.mkdir(parents=True, exist_ok=True)
    result: dict[str, Any] = {"job_number": job_number, "failed_steps": [], "failed_tests": []}
    try:
        details = client.job_details_v1(job_number)
        failed = extract_failed_steps(details)
        for idx, item in enumerate(failed, start=1):
            log_file = out_dir / f"job-{job_number}-failed-step-{idx}.log"
            tail_text = ""
            if item.get("output_url"):
                text = fetch_step_log_text(client, item["output_url"])
                log_file.write_text(text, encoding="utf-8")
                lines = text.splitlines()
                tail_text = "\n".join(lines[-tail_lines:])
            result["failed_steps"].append(
                {
                    "step": item["step"],
                    "status": item["status"],
                    "exit_code": item["exit_code"],
                    "log_file": str(log_file) if item.get("output_url") else None,
                    "tail": tail_text,
                }
            )
    except CircleCIError as exc:
        result["step_log_error"] = str(exc)

    try:
        tests = client.job_tests(job_number)
        failed_tests = [
            {
                "classname": t.get("classname"),
                "name": t.get("name"),
                "result": t.get("result"),
                "message": (t.get("message") or "")[:400],
            }
            for t in tests
            if (t.get("result") or "").lower() not in {"success", "skipped"}
        ]
        result["test_total"] = len(tests)
        result["failed_tests"] = failed_tests
    except CircleCIError:
        pass
    return result


def download_job_artifacts(
    client: CircleCIClient,
    job_number: int,
    out_dir: Path,
    download_apks: bool = False,
) -> list[dict[str, Any]]:
    items = client.job_artifacts(job_number)
    downloaded: list[dict[str, Any]] = []
    for item in items:
        rel_path = (item.get("path") or "").lstrip("/")
        url = item.get("url")
        if not rel_path or not url:
            continue
        is_apk = rel_path.lower().endswith(".apk")
        if is_apk and not download_apks:
            downloaded.append({"path": rel_path, "skipped_apk": True, "url": url})
            continue
        safe_rel = Path(*[p for p in Path(rel_path).parts if p not in ("", ".", "..")])
        dest = out_dir / f"job-{job_number}" / safe_rel
        size = client.download_file(url, dest)
        downloaded.append({"path": rel_path, "local_path": str(dest), "bytes": size})
    return downloaded


def cmd_check(client: CircleCIClient) -> int:
    me = client.me()
    login = me.get("login") or me.get("name") or "authenticated-user"
    print(f"CircleCI auth OK: user={login}")
    pipes = client.pipelines()
    print(f"Project access OK: slug={client.slug} recent_pipelines={len(pipes)}")
    if pipes:
        p = pipes[0]
        rev = ((p.get("vcs") or {}).get("revision") or "")[:10]
        branch = (p.get("vcs") or {}).get("branch") or "-"
        print(f"Latest pipeline: #{p.get('number')} branch={branch} sha={rev} state={p.get('state')}")
    return 0


def cmd_status(client: CircleCIClient, branch: str | None, sha: str | None) -> int:
    pipes = client.pipelines(branch=branch)
    pipe = select_pipeline(pipes, sha=sha)
    if not pipe:
        print(f"No pipeline found for slug={client.slug} branch={branch} sha={sha}")
        return 2
    rev = ((pipe.get("vcs") or {}).get("revision") or "")[:12]
    print(f"Pipeline #{pipe.get('number')} id={pipe.get('id')} branch={(pipe.get('vcs') or {}).get('branch')} sha={rev} state={pipe.get('state')}")
    for err in pipe.get("errors") or []:
        print(f"  PIPELINE ERROR ({err.get('type')}): {err.get('message')}")
    for wf in client.pipeline_workflows(pipe["id"]):
        print(f"  Workflow {wf.get('name')} ({wf.get('id')}): {wf.get('status')}")
        for job in client.workflow_jobs(wf["id"]):
            print(
                f"    Job #{job.get('job_number')} {job.get('name')}: {job.get('status')} "
                f"(started={job.get('started_at')}, stopped={job.get('stopped_at')})"
            )
    return 0


def cmd_watch(
    client: CircleCIClient,
    branch: str | None,
    sha: str | None,
    interval: int,
    timeout: int,
    out_dir: Path,
    download_apks: bool,
) -> int:
    deadline = time.monotonic() + timeout
    pipe: dict[str, Any] | None = None
    while time.monotonic() < deadline:
        pipes = client.pipelines(branch=branch)
        pipe = select_pipeline(pipes, sha=sha)
        if pipe:
            break
        time.sleep(min(interval, 15))
    if not pipe:
        print(f"Timed out waiting for pipeline (branch={branch} sha={sha})", file=sys.stderr)
        return 2

    pipe_id = pipe["id"]
    pipe_num = pipe.get("number")
    rev = ((pipe.get("vcs") or {}).get("revision") or "")[:12]
    print(f"Watching Pipeline #{pipe_num} (sha={rev}, id={pipe_id}, state={pipe.get('state')})")
    if (pipe.get("state") or "").lower() == "errored" or (pipe.get("errors") or []):
        for err in pipe.get("errors") or []:
            print(f"PIPELINE ERROR ({err.get('type')}): {err.get('message')}", file=sys.stderr)
        return 1

    workflows: list[dict[str, Any]] = []
    while time.monotonic() < deadline:
        workflows = client.pipeline_workflows(pipe_id)
        if workflows and all((w.get("status") or "").lower() in FINAL_WORKFLOW_STATUSES for w in workflows):
            break
        statuses = ", ".join(f"{w.get('name')}={w.get('status')}" for w in workflows) or "pending"
        print(f"  [{time.strftime('%H:%M:%S')}] {statuses}", flush=True)
        time.sleep(interval)

    out_dir.mkdir(parents=True, exist_ok=True)
    summary: dict[str, Any] = {
        "slug": client.slug,
        "pipeline_number": pipe_num,
        "pipeline_id": pipe_id,
        "sha": (pipe.get("vcs") or {}).get("revision"),
        "branch": (pipe.get("vcs") or {}).get("branch"),
        "workflows": [],
    }
    overall_ok = bool(workflows)

    for wf in workflows:
        wf_status = (wf.get("status") or "").lower()
        if wf_status != "success":
            overall_ok = False
        wf_entry: dict[str, Any] = {
            "id": wf.get("id"),
            "name": wf.get("name"),
            "status": wf_status,
            "jobs": [],
        }
        for job in client.workflow_jobs(wf["id"]):
            jnum = job.get("job_number")
            jstatus = (job.get("status") or "").lower()
            jentry: dict[str, Any] = {
                "name": job.get("name"),
                "job_number": jnum,
                "status": jstatus,
                "artifacts": [],
                "diagnosis": None,
            }
            if isinstance(jnum, int):
                jentry["artifacts"] = download_job_artifacts(
                    client, jnum, out_dir / "artifacts", download_apks=download_apks
                )
                if jstatus != "success":
                    jentry["diagnosis"] = diagnose_job(client, jnum, out_dir / "failed-logs")
            wf_entry["jobs"].append(jentry)
        summary["workflows"].append(wf_entry)

    summary_path = out_dir / "circleci-summary.json"
    summary_path.write_text(json.dumps(summary, indent=2), encoding="utf-8")
    print(f"Summary written to: {summary_path}")

    for wf in summary["workflows"]:
        print(f"Workflow {wf['name']}: {wf['status'].upper()}")
        for job in wf["jobs"]:
            art_count = sum(1 for a in job["artifacts"] if "local_path" in a)
            print(f"  Job #{job['job_number']} {job['name']}: {job['status'].upper()} (downloaded_artifacts={art_count})")
            diag = job.get("diagnosis")
            if diag and diag.get("failed_steps"):
                for fs in diag["failed_steps"]:
                    print(f"    FAILED STEP: {fs['step']} (status={fs['status']} exit={fs['exit_code']})")
                    if fs.get("log_file"):
                        print(f"    Log saved: {fs['log_file']}")
                    if fs.get("tail"):
                        print("    --- tail ---")
                        for ln in fs["tail"].splitlines()[-20:]:
                            print(f"      {ln}")

    return 0 if overall_ok else 1


def build_parser() -> argparse.ArgumentParser:
    p = argparse.ArgumentParser(description="Autonomous CircleCI monitor & diagnostics for SK_Player")
    p.add_argument("--slug", default=None, help=f"CircleCI project slug (default: {DEFAULT_SLUG})")
    sub = p.add_subparsers(dest="command", required=True)

    sub.add_parser("check", help="Verify CircleCI token auth and project access")

    st = sub.add_parser("status", help="Show latest pipeline & job statuses")
    st.add_argument("--branch", default="reconcile/4.2-ta-fixes")
    st.add_argument("--sha", default=None)

    wa = sub.add_parser("watch", help="Watch pipeline to completion, diagnose failures, and fetch artifacts")
    wa.add_argument("--branch", default="reconcile/4.2-ta-fixes")
    wa.add_argument("--sha", default=None)
    wa.add_argument("--interval", type=int, default=20)
    wa.add_argument("--timeout", type=int, default=2400)
    wa.add_argument("--out", type=Path, default=Path(".circleci-artifacts/latest"))
    wa.add_argument("--download-apks", action="store_true")

    dg = sub.add_parser("diagnose", help="Fetch failed step logs & test failures for a specific job number")
    dg.add_argument("job_number", type=int)
    dg.add_argument("--out", type=Path, default=Path(".circleci-artifacts/diagnosis"))

    ar = sub.add_parser("artifacts", help="Download artifacts (screenshots, reports, logcat) for a job")
    ar.add_argument("job_number", type=int)
    ar.add_argument("--out", type=Path, default=Path(".circleci-artifacts/artifacts"))
    ar.add_argument("--download-apks", action="store_true")
    return p


def main(argv: list[str] | None = None) -> int:
    args = build_parser().parse_args(argv)
    try:
        token = load_token()
        slug = load_project_slug(args.slug)
        client = CircleCIClient(token=token, slug=slug)
        if args.command == "check":
            return cmd_check(client)
        if args.command == "status":
            return cmd_status(client, branch=args.branch, sha=args.sha)
        if args.command == "watch":
            return cmd_watch(
                client,
                branch=args.branch,
                sha=args.sha,
                interval=args.interval,
                timeout=args.timeout,
                out_dir=args.out,
                download_apks=args.download_apks,
            )
        if args.command == "diagnose":
            diag = diagnose_job(client, args.job_number, args.out)
            print(json.dumps(diag, indent=2))
            return 0
        if args.command == "artifacts":
            dl = download_job_artifacts(client, args.job_number, args.out, download_apks=args.download_apks)
            print(json.dumps(dl, indent=2))
            return 0
    except CircleCIError as exc:
        print(f"ERROR: {exc}", file=sys.stderr)
        return 2
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
