#!/usr/bin/env python3
import argparse
import http.client
import json
import math
import os
import sys
from pathlib import Path
from urllib.error import HTTPError, URLError
from urllib.parse import urlencode, urlsplit
from urllib.request import Request, urlopen


KINDS = ("devices", "services", "properties", "actions", "instances", "instance")
DEFAULT_BASE_URL = "https://miot-spec.org"


def arguments():
    parser = argparse.ArgumentParser(description="查询公开 MIoT 规格。")
    parser.add_argument("--kind", choices=KINDS, required=True, help="规格目录、型号查询或设备实例")
    parser.add_argument("--model", help="instances 查询使用的完整产品型号")
    parser.add_argument("--urn", help="instance 查询使用的完整设备 URN")
    parser.add_argument("--output", type=Path, help="JSON 输出文件，默认写到标准输出")
    args = parser.parse_args()

    if args.kind == "instance":
        parts = args.urn.split(":") if args.urn else []
        if len(parts) < 5 or parts[:3] != ["urn", "miot-spec-v2", "device"] or not all(parts[:5]):
            parser.error("instance 需要通过 --urn 提供完整的 MIoT 设备 URN")
    elif args.urn is not None:
        parser.error("--urn 仅用于 instance")

    if args.kind == "instances":
        if not args.model or not args.model.strip():
            parser.error("instances 需要通过 --model 提供完整产品型号")
        args.model = args.model.strip()
    elif args.model is not None:
        parser.error("--model 仅用于 instances")

    return args


def endpoint(kind, urn):
    base_url = os.environ.get("MIWU_SPEC_BASE_URL", DEFAULT_BASE_URL).rstrip("/")
    base = urlsplit(base_url)
    has_credentials = base.username is not None or base.password is not None
    if base.scheme not in ("https", "http") or not base.hostname or has_credentials or base.query or base.fragment:
        raise ValueError("MIWU_SPEC_BASE_URL 必须为不含凭证、查询参数或片段的 HTTP(S) 地址")
    if kind == "instance":
        return f"{base_url}/miot-spec-v2/instance?{urlencode({'type': urn})}"
    if kind == "instances":
        return f"{base_url}/miot-spec-v2/instances?status=all"
    return f"{base_url}/miot-spec-v2/spec/{kind}"


def fetch(kind, urn, model):
    try:
        timeout = float(os.environ.get("MIWU_SPEC_TIMEOUT_SECS", "20"))
    except ValueError:
        raise ValueError("MIWU_SPEC_TIMEOUT_SECS 必须为正数") from None
    if not math.isfinite(timeout) or timeout <= 0:
        raise ValueError("MIWU_SPEC_TIMEOUT_SECS 必须为正数")

    request = Request(endpoint(kind, urn), headers={"Accept": "application/json"}, method="GET")
    with urlopen(request, timeout=timeout) as response:
        try:
            data = json.load(response)
        except ValueError:
            raise ValueError("服务返回的内容不是有效 JSON") from None

    key = {"instance": "services", "instances": "instances"}.get(kind, "types")
    if not isinstance(data, dict) or not isinstance(data.get(key), list):
        raise ValueError(f"规格响应缺少 {key} 列表")
    if kind == "instances":
        matches = [item for item in data[key] if isinstance(item, dict) and item.get("model") == model]
        if not matches:
            raise ValueError(f"规格目录中没有型号 {model}")
        return {key: matches}
    return data


def main():
    args = arguments()
    try:
        data = fetch(args.kind, args.urn, args.model)
        text = json.dumps(data, ensure_ascii=False, indent=2, allow_nan=False) + "\n"
        if args.output is None:
            sys.stdout.write(text)
        else:
            args.output.write_text(text, encoding="utf-8")
    except HTTPError as error:
        print(f"规格查询失败：HTTP {error.code}", file=sys.stderr)
        return 1
    except (URLError, OSError, ValueError, http.client.HTTPException) as error:
        print(f"规格查询失败：{error}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
