#!/usr/bin/env python3
"""Concurrent HTTP burst tester for nginx rate limiting (5 req/s, burst=4 nodelay -> 5x 200, rest 429 JSON)."""

import argparse
import concurrent.futures
import json
import sys
import time
import urllib.error
import urllib.request
from collections import Counter


def login(base_url: str, username: str, password: str) -> str:
    url = f"{base_url.rstrip('/')}/api/auth/login"
    payload = json.dumps({"username": username, "password": password}).encode("utf-8")
    req = urllib.request.Request(
        url,
        data=payload,
        headers={"Content-Type": "application/json"},
        method="POST",
    )
    with urllib.request.urlopen(req, timeout=10) as resp:
        data = json.loads(resp.read().decode("utf-8"))
        return data["accessToken"]


def send_request(url: str, token: str) -> tuple[int, str]:
    req = urllib.request.Request(
        url,
        headers={"Authorization": f"Bearer {token}"},
        method="GET",
    )
    try:
        with urllib.request.urlopen(req, timeout=10) as resp:
            return resp.status, resp.read().decode("utf-8")
    except urllib.error.HTTPError as err:
        return err.code, err.read().decode("utf-8")
    except Exception as exc:
        return -1, str(exc)


def main() -> int:
    parser = argparse.ArgumentParser(description="Send concurrent requests to test nginx 429 rate limiting.")
    parser.add_argument("--base-url", default="http://localhost:8080", help="Base URL (nginx default: http://localhost:8080)")
    parser.add_argument("--path", default="/api/tasks/1", help="Protected endpoint path to hit")
    parser.add_argument("--requests", type=int, default=25, help="Total number of requests to send")
    parser.add_argument("--concurrency", type=int, default=25, help="Max concurrent threads")
    parser.add_argument("--username", default="alice@example.com", help="Login username")
    parser.add_argument("--password", default="password123", help="Login password")
    parser.add_argument("--token", default="", help="Optional pre-fetched Bearer JWT (skips login)")
    args = parser.parse_args()

    token = args.token
    if not token:
        print(f"Logging in as {args.username} at {args.base_url}/api/auth/login ...")
        token = login(args.base_url, args.username, args.password)
        # Wait for nginx's 5r/s bucket to refill after /api/auth/login consumes a slot
        time.sleep(1.1)

    target_url = f"{args.base_url.rstrip('/')}{args.path}"
    print(f"Sending {args.requests} requests (concurrency={args.concurrency}) to {target_url} ...")

    counts: Counter[int] = Counter()
    sample_429 = None

    with concurrent.futures.ThreadPoolExecutor(max_workers=args.concurrency) as pool:
        futures = [pool.submit(send_request, target_url, token) for _ in range(args.requests)]
        for idx, future in enumerate(concurrent.futures.as_completed(futures), start=1):
            status, body = future.result()
            counts[status] += 1
            if status == 429 and sample_429 is None:
                sample_429 = body
            print(f"  [{idx:02d}] HTTP {status}" + (f" -> {body}" if status == 429 else ""))

    print("\nSummary:")
    for status, count in sorted(counts.items()):
        print(f"  HTTP {status}: {count}")
    if sample_429 is not None:
        print(f"Sample 429 body: {sample_429}")
        return 0
    print("WARNING: No 429 responses observed. Increase --requests or check nginx limit_req.")
    return 1


if __name__ == "__main__":
    sys.exit(main())
