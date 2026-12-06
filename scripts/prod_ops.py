#!/usr/bin/env python3
"""AssetManager 生产机运维脚本：拉取代码、重建容器并验收。

配置读取仓库根目录 .env 的 SSH_HOST / SSH_PORT / SSH_USER / SSH_PASSWORD；
生产目录默认 /opt/asset-manager，可用环境变量 PROD_DIR 覆盖。

用法：
    python scripts/prod_ops.py pull
    python scripts/prod_ops.py deploy
    python scripts/prod_ops.py verify
    python scripts/prod_ops.py deploy --no-pull

依赖：pip install -r scripts/requirements-ops.txt
"""

import argparse
import json
import os
import re
import sys
import time
import urllib.request
from pathlib import Path

import paramiko

sys.stdout.reconfigure(encoding="utf-8", errors="replace")

ROOT = Path(__file__).resolve().parents[1]
ENV_PATH = ROOT / ".env"
PROD_DIR = os.environ.get("PROD_DIR", "/opt/asset-manager")
REMOTE_SCRIPT = "/tmp/asset_deploy.sh"
REMOTE_LOG = "/tmp/asset_deploy.log"
REMOTE_PID = "/tmp/asset_deploy.pid"


def load_env(path):
    values = {}
    with open(path, "r", encoding="utf-8") as fh:
        for line in fh:
            line = line.strip()
            if not line or line.startswith("#") or "=" not in line:
                continue
            key, value = line.split("=", 1)
            values[key.strip()] = value.strip().strip('"').strip("'")
    return values


def connect(env):
    client = paramiko.SSHClient()
    client.set_missing_host_key_policy(paramiko.AutoAddPolicy())
    client.connect(
        hostname=env["SSH_HOST"],
        port=int(env.get("SSH_PORT", "22")),
        username=env["SSH_USER"],
        password=env["SSH_PASSWORD"],
        timeout=15,
        auth_timeout=15,
        look_for_keys=False,
        allow_agent=False,
    )
    transport = client.get_transport()
    if transport:
        transport.set_keepalive(15)
    return client


def run_remote(client, command, timeout=120):
    stdin, stdout, stderr = client.exec_command(command, timeout=timeout)
    rc = stdout.channel.recv_exit_status()
    out = stdout.read().decode("utf-8", errors="replace")
    err = stderr.read().decode("utf-8", errors="replace")
    return rc, out, err


def print_result(out, err=None):
    if out:
        print(out.rstrip())
    if err:
        print("STDERR:")
        print(err.rstrip())


def cmd_pull(client):
    command = (
        f"cd {PROD_DIR} && "
        "echo '--- BEFORE ---' && git status --short --branch && git rev-parse HEAD && "
        "echo '--- PULL ---' && git pull --ff-only origin master && "
        "echo '--- AFTER ---' && git status --short --branch && git log -1 --oneline --decorate"
    )
    rc, out, err = run_remote(client, command, timeout=300)
    print_result(out, err)
    print(f"PULL EXIT={rc}")
    return rc


def build_remote(client):
    script = f"""#!/bin/bash
cd {PROD_DIR} || exit 1
export ASSET_VERSION=$(cat VERSION)
echo "[$(date '+%F %T')] START git=$(git rev-parse --short HEAD) version=$ASSET_VERSION"
docker compose up -d --build
rc=$?
echo "[$(date '+%F %T')] DONE rc=$rc"
exit $rc
"""
    sftp = client.open_sftp()
    try:
        with sftp.open(REMOTE_SCRIPT, "w") as fh:
            fh.write(script)
        sftp.chmod(REMOTE_SCRIPT, 0o755)
    finally:
        sftp.close()

    start = (
        f"rm -f {REMOTE_LOG} {REMOTE_PID}; "
        f"nohup bash {REMOTE_SCRIPT} > {REMOTE_LOG} 2>&1 & echo $! > {REMOTE_PID}; "
        "sleep 1; "
        f"echo PID=$(cat {REMOTE_PID}); tail -n 5 {REMOTE_LOG}"
    )
    rc, out, err = run_remote(client, start, timeout=30)
    print_result(out, err)
    if rc != 0:
        return rc

    build_rc = None
    for i in range(1, 61):
        time.sleep(5)
        _, log, _ = run_remote(client, f"cat {REMOTE_LOG} 2>/dev/null || true", timeout=30)
        match = re.search(r"DONE rc=(\d+)", log)
        if match:
            build_rc = int(match.group(1))
            print(f"poll {i}: build finished rc={build_rc}")
            break
        _, state, _ = run_remote(
            client,
            f'pid=$(cat {REMOTE_PID} 2>/dev/null || echo 0); if kill -0 "$pid" 2>/dev/null; then echo RUNNING; else echo STOPPED; fi',
            timeout=20,
        )
        print(f"poll {i}: {state.strip()}")

    _, final_log, _ = run_remote(client, f"cat {REMOTE_LOG} 2>/dev/null || true", timeout=30)
    print("--- DEPLOY LOG ---")
    print_result(final_log)
    return 0 if build_rc == 0 else 1


def verify_remote(client):
    command = (
        f"cd {PROD_DIR} && "
        "echo '--- VERSION ---' && git rev-parse --short HEAD && cat VERSION && "
        "echo '--- COMPOSE ---' && docker compose ps && "
        "echo '--- PORTS ---' && (ss -ltnp | grep -E ':(80|9100|9200|9300)[[:space:]]' || true) && "
        "echo '--- FRONTEND ---' && curl -sS -o /dev/null -w 'login_http=%{http_code}\\n' http://127.0.0.1:9100/login"
    )
    rc, out, err = run_remote(client, command, timeout=120)
    print("--- REMOTE VERIFY ---")
    print_result(out, err)
    print(f"REMOTE VERIFY EXIT={rc}")
    return rc


def verify_api(env):
    host = env["SSH_HOST"]
    port = env.get("BACKEND_HOST_PORT", "9200")
    base = f"http://{host}:{port}/api/v1"

    def request_json(path, method="GET", payload=None, token=None):
        data = json.dumps(payload).encode("utf-8") if payload is not None else None
        headers = {"Content-Type": "application/json"}
        if token:
            headers["Authorization"] = f"Bearer {token}"
        req = urllib.request.Request(base + path, data=data, headers=headers, method=method)
        with urllib.request.urlopen(req, timeout=20) as resp:
            return json.loads(resp.read().decode("utf-8"))

    for attempt in range(1, 7):
        try:
            login = request_json("/auth/login", "POST", {
                "username": "admin",
                "password": env["ASSET_ADMIN_PASSWORD"],
            })
            version = request_json("/system/version", token=login["data"]["token"])
            print("--- API VERIFY ---")
            print(f"login={login.get('code')} version={version.get('code')} data={version.get('data')}")
            return 0 if login.get("code") == 0 and version.get("code") == 0 else 1
        except Exception as exc:
            if attempt == 6:
                print(f"API VERIFY FAILED: {exc}")
                return 1
            print(f"API VERIFY attempt {attempt} failed, retrying in 5s: {exc}")
            time.sleep(5)
    return 1


def main():
    parser = argparse.ArgumentParser(description="AssetManager 生产机拉取/部署/验收")
    parser.add_argument("command", nargs="?", default="deploy", choices=["pull", "deploy", "verify"])
    parser.add_argument("--no-pull", action="store_true", help="deploy 时跳过 git pull")
    args = parser.parse_args()

    env = load_env(ENV_PATH)
    print(f"host={env['SSH_HOST']} user={env['SSH_USER']} path={PROD_DIR} command={args.command}")

    client = connect(env)
    try:
        if args.command == "pull":
            return cmd_pull(client)
        if args.command == "verify":
            rc = verify_remote(client)
            return rc if rc != 0 else verify_api(env)
        if not args.no_pull:
            rc = cmd_pull(client)
            if rc != 0:
                return rc
        rc = build_remote(client)
        if rc != 0:
            return rc
        rc = verify_remote(client)
        if rc != 0:
            return rc
        return verify_api(env)
    finally:
        client.close()


if __name__ == "__main__":
    sys.exit(main())
