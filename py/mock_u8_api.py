#!/usr/bin/env python3
"""模拟用友 U8 API 服务（零依赖，使用 Python 标准库 http.server）。

支持接口（前缀 /U8_API/，默认端口 3040）：
  - POST /U8_API/UAP_Rdrecord10_input     产成品入库
  - POST /U8_API/UAP_Rdrecord01_input     采购入库
  - POST /U8_API/UAP_AdjustPVouch_input   移库 / 货位调整

启动方式：
  python py/mock_u8_api.py
"""

from datetime import datetime
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import json
from urllib.parse import urlparse

HOST = "0.0.0.0"
PORT = 3040
PREFIX = "/U8_API"

ROUTES = {
    f"{PREFIX}/UAP_Rdrecord10_input": "产成品入库",
    f"{PREFIX}/UAP_Rdrecord01_input": "采购入库",
    f"{PREFIX}/UAP_AdjustPVouch_input": "移库/货位调整",
}


class MockU8Handler(BaseHTTPRequestHandler):
    def do_POST(self) -> None:
        path = urlparse(self.path).path.rstrip("/")
        route_name = ROUTES.get(path)

        content_length = int(self.headers.get("Content-Length", "0") or 0)
        raw_body = self.rfile.read(content_length).decode("utf-8", errors="replace") if content_length > 0 else ""

        now = datetime.now().strftime("%Y-%m-%d %H:%M:%S")
        print("=" * 72, flush=True)
        print(f"[{now}] POST {self.path} ({route_name or '未知接口'})", flush=True)

        if raw_body:
            try:
                parsed = json.loads(raw_body)
                print(json.dumps(parsed, ensure_ascii=False, indent=2), flush=True)
            except json.JSONDecodeError:
                print(raw_body, flush=True)
        else:
            print("<empty body>", flush=True)

        if route_name is None:
            self._send_json(
                404,
                {
                    "Code": 0,
                    "ReturnMessage": f"未找到模拟接口: {path}",
                    "Data": [],
                },
            )
            return

        self._send_json(
            200,
            {
                "Code": 1,
                "ReturnMessage": f"{route_name}执行成功",
                "Data": [],
            },
        )

    def _send_json(self, status_code: int, payload: dict) -> None:
        body = json.dumps(payload, ensure_ascii=False).encode("utf-8")
        self.send_response(status_code)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def log_message(self, format: str, *args) -> None:
        # 已在 do_POST 中打印完整日志，抑制默认访问日志重复输出
        return


def main() -> None:
    server = ThreadingHTTPServer((HOST, PORT), MockU8Handler)
    print(f"模拟 U8 API 已启动: http://{HOST}:{PORT}{PREFIX}/", flush=True)
    for path, name in ROUTES.items():
        print(f"  POST http://127.0.0.1:{PORT}{path}  ->  {name}", flush=True)
    print("按 Ctrl+C 停止服务。\n", flush=True)
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        print("\n服务已停止。", flush=True)
        server.server_close()


if __name__ == "__main__":
    main()
