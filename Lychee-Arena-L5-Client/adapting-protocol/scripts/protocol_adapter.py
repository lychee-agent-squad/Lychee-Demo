#!/usr/bin/env python3
"""
Analyze protocol documents and generate client-adaptation helpers.

The script is intentionally protocol-agnostic. It reads Markdown/text specs,
extracts message examples, tables, framing clues, enum-like tokens, and error
codes, then emits an adaptation report or small codec scaffolds.
"""

from __future__ import annotations

import argparse
import json
import re
import shutil
import sys
import tempfile
from dataclasses import dataclass, field
from pathlib import Path
from typing import Any, Dict, Iterable, List, Optional, Sequence, Tuple


DEFAULT_PREFIX_WIDTH = 5


@dataclass
class CodeBlock:
    language: str
    body: str
    start_line: int


@dataclass
class Table:
    headers: List[str]
    rows: List[List[str]]
    start_line: int


@dataclass
class ProtocolSummary:
    source: str
    title: str = ""
    headings: List[str] = field(default_factory=list)
    transports: List[str] = field(default_factory=list)
    framing: Dict[str, Any] = field(default_factory=dict)
    messages: Dict[str, Dict[str, Any]] = field(default_factory=dict)
    action_values: List[str] = field(default_factory=list)
    error_codes: List[str] = field(default_factory=list)
    enum_values: List[str] = field(default_factory=list)
    important_rules: List[str] = field(default_factory=list)
    json_example_count: int = 0
    tables_count: int = 0


def read_text(path: Path) -> str:
    data = path.read_bytes()
    for encoding in ("utf-8-sig", "utf-8", "gb18030"):
        try:
            return data.decode(encoding)
        except UnicodeDecodeError:
            continue
    return data.decode("utf-8", errors="replace")


def write_text(path: Path, text: str) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(text, encoding="utf-8", newline="\n")


def compact_ws(text: str) -> str:
    return re.sub(r"\s+", " ", text.strip())


def strip_md(text: str) -> str:
    text = text.strip()
    text = re.sub(r"`([^`]+)`", r"\1", text)
    text = re.sub(r"\*\*([^*]+)\*\*", r"\1", text)
    text = re.sub(r"\[([^\]]+)\]\([^)]+\)", r"\1", text)
    return compact_ws(text)


def extract_headings(markdown: str) -> List[Tuple[int, str, int]]:
    headings: List[Tuple[int, str, int]] = []
    for line_no, line in enumerate(markdown.splitlines(), start=1):
        match = re.match(r"^(#{1,6})\s+(.+?)\s*$", line)
        if match:
            headings.append((len(match.group(1)), strip_md(match.group(2)), line_no))
    return headings


def extract_code_blocks(markdown: str) -> List[CodeBlock]:
    blocks: List[CodeBlock] = []
    lines = markdown.splitlines()
    in_block = False
    fence = ""
    language = ""
    body: List[str] = []
    start_line = 0
    for index, line in enumerate(lines, start=1):
        start = re.match(r"^(```+|~~~+)\s*([A-Za-z0-9_-]*)\s*$", line)
        if not in_block and start:
            in_block = True
            fence = start.group(1)
            language = start.group(2).lower()
            body = []
            start_line = index
            continue
        if in_block and line.startswith(fence):
            blocks.append(CodeBlock(language=language, body="\n".join(body), start_line=start_line))
            in_block = False
            fence = ""
            language = ""
            body = []
            continue
        if in_block:
            body.append(line)
    return blocks


def parse_json_examples(blocks: Sequence[CodeBlock]) -> List[Dict[str, Any]]:
    examples: List[Dict[str, Any]] = []
    for block in blocks:
        if block.language not in ("json", "javascript", "js", ""):
            continue
        body = block.body.strip()
        if not body.startswith(("{", "[")):
            continue
        try:
            value = json.loads(body)
        except json.JSONDecodeError:
            continue
        examples.append({"line": block.start_line, "value": value})
    return examples


def split_table_row(line: str) -> List[str]:
    line = line.strip()
    if line.startswith("|"):
        line = line[1:]
    if line.endswith("|"):
        line = line[:-1]
    return [strip_md(cell) for cell in line.split("|")]


def is_separator_row(line: str) -> bool:
    cells = split_table_row(line)
    return bool(cells) and all(re.fullmatch(r":?-{3,}:?", cell.strip()) for cell in cells if cell.strip())


def extract_tables(markdown: str) -> List[Table]:
    tables: List[Table] = []
    lines = markdown.splitlines()
    i = 0
    while i < len(lines) - 1:
        if "|" not in lines[i] or "|" not in lines[i + 1] or not is_separator_row(lines[i + 1]):
            i += 1
            continue
        headers = split_table_row(lines[i])
        rows: List[List[str]] = []
        start_line = i + 1
        i += 2
        while i < len(lines) and "|" in lines[i] and lines[i].strip():
            row = split_table_row(lines[i])
            if len(row) < len(headers):
                row.extend([""] * (len(headers) - len(row)))
            rows.append(row[: len(headers)])
            i += 1
        tables.append(Table(headers=headers, rows=rows, start_line=start_line))
    return tables


def flatten_json_keys(value: Any, prefix: str = "") -> List[str]:
    keys: List[str] = []
    if isinstance(value, dict):
        for key, child in value.items():
            full = f"{prefix}.{key}" if prefix else str(key)
            keys.append(full)
            keys.extend(flatten_json_keys(child, full))
    elif isinstance(value, list) and value:
        keys.extend(flatten_json_keys(value[0], prefix + "[]" if prefix else "[]"))
    return keys


def unique_sorted(values: Iterable[str]) -> List[str]:
    return sorted({v for v in values if v})


def detect_transport(markdown: str) -> List[str]:
    checks = [
        ("TCP", r"\bTCP\b|socket|Socket|长连接"),
        ("WebSocket", r"WebSocket|websocket"),
        ("HTTP", r"\bHTTP\b|REST|GET|POST|PUT|DELETE"),
        ("UDP", r"\bUDP\b"),
        ("JSON", r"\bJSON\b"),
        ("UTF-8", r"UTF-8|utf-8"),
        ("binary", r"binary|二进制"),
    ]
    found = []
    for label, pattern in checks:
        if re.search(pattern, markdown, re.IGNORECASE):
            found.append(label)
    return found


def detect_framing(markdown: str) -> Dict[str, Any]:
    framing: Dict[str, Any] = {}
    if re.search(r"length\s*prefix|长度前缀|长度.*前缀|消息体.*长度", markdown, re.IGNORECASE):
        framing["style"] = "length-prefix"
    elif re.search(r"delimiter|分隔符|换行|newline", markdown, re.IGNORECASE):
        framing["style"] = "delimiter"
    elif re.search(r"HTTP|WebSocket", markdown, re.IGNORECASE):
        framing["style"] = "container-protocol"
    else:
        framing["style"] = "unknown"

    width_match = re.search(r"(?<!\d)(\d{1,2})\s*(?:位|digit|digits|byte|bytes).{0,18}(?:长度|length|prefix|前缀)", markdown, re.IGNORECASE)
    if width_match:
        framing["prefix_width"] = int(width_match.group(1))
    elif framing["style"] == "length-prefix":
        framing["prefix_width"] = DEFAULT_PREFIX_WIDTH

    max_match = re.search(r"(?:max|最大|上限).{0,24}?(\d{3,})", markdown, re.IGNORECASE)
    if max_match:
        framing["max_body_bytes"] = int(max_match.group(1))
    elif framing.get("prefix_width"):
        framing["max_body_bytes"] = int("9" * int(framing["prefix_width"]))

    if re.search(r"UTF-8|utf-8", markdown):
        framing["encoding"] = "utf-8"
    if re.search(r"字节|bytes?", markdown, re.IGNORECASE):
        framing["length_unit"] = "bytes"
    return framing


def extract_enum_tokens(markdown: str) -> List[str]:
    tokens = re.findall(r"`([A-Z][A-Z0-9_]{1,})`", markdown)
    tokens.extend(re.findall(r"\b[A-Z][A-Z0-9_]{2,}\b", markdown))
    ignored = {"JSON", "UTF", "TCP", "UDP", "HTTP", "REST", "ASCII", "ID"}
    return unique_sorted(token for token in tokens if token not in ignored)


def extract_important_rules(markdown: str, limit: int = 28) -> List[str]:
    rules = []
    patterns = ("must", "required", "shall", "forbidden", "do not", "不得", "必须", "必传", "禁止", "不应", "不能", "需要")
    for line in markdown.splitlines():
        clean = strip_md(line)
        if not clean or len(clean) < 8:
            continue
        lowered = clean.lower()
        if any(pattern in lowered or pattern in clean for pattern in patterns):
            rules.append(clean)
        if len(rules) >= limit:
            break
    return rules


def extract_error_codes(markdown: str, tables: Sequence[Table], enum_values: Sequence[str]) -> List[str]:
    codes = set()
    for table in tables:
        headers = " ".join(table.headers).lower()
        if "error" in headers or "错误" in headers or "异常" in headers:
            for row in table.rows:
                for cell in row[:2]:
                    for token in re.findall(r"\b[A-Z][A-Z0-9_]{2,}\b", cell):
                        codes.add(token)
    for heading_level, heading, line_no in extract_headings(markdown):
        if "error" in heading.lower() or "错误" in heading:
            lines = markdown.splitlines()[line_no - 1 : line_no + 120]
            for token in re.findall(r"\b[A-Z][A-Z0-9_]{2,}\b", "\n".join(lines)):
                codes.add(token)
    for value in enum_values:
        if any(piece in value for piece in ("ERROR", "INVALID", "REJECTED", "MISMATCH", "MISSING", "FORBIDDEN", "NOT_", "TOO_", "DUPLICATE")):
            codes.add(value)
    return sorted(codes)


def infer_messages(json_examples: Sequence[Dict[str, Any]]) -> Dict[str, Dict[str, Any]]:
    messages: Dict[str, Dict[str, Any]] = {}
    for example in json_examples:
        value = example["value"]
        if not isinstance(value, dict):
            continue
        name = value.get("msg_name") or value.get("type") or value.get("event") or value.get("command")
        if not isinstance(name, str):
            continue
        payload = value.get("msg_data")
        if payload is None:
            payload = value.get("data", value.get("payload", {}))
        entry = messages.setdefault(name, {"examples": [], "payload_keys": []})
        entry["examples"].append(example["line"])
        entry["payload_keys"] = unique_sorted(entry["payload_keys"] + flatten_json_keys(payload))
    return messages


def looks_like_protocol_value(value: str) -> bool:
    if not value or len(value) > 48:
        return False
    common_placeholders = {
        "action",
        "accepted",
        "actionResults",
        "errorCode",
        "events",
        "matchId",
        "message",
        "msg_data",
        "payload",
        "playerId",
        "playerName",
        "result",
        "round",
        "rulesVersion",
        "start",
        "startedRound",
        "missingActionRounds",
        "illegalActionCount",
        "Count",
        "Point",
        "Results",
        "Rounds",
        "Server",
        "JSON",
    }
    if value in common_placeholders:
        return False
    if re.fullmatch(r"[A-Z][A-Z0-9_]{2,}", value):
        return True
    if re.fullmatch(r"[a-z][a-z0-9_-]{2,}", value):
        return True
    return False


def infer_action_values(json_examples: Sequence[Dict[str, Any]], markdown: str, tables: Sequence[Table]) -> List[str]:
    values = set()

    def walk(value: Any) -> None:
        if isinstance(value, dict):
            for key, child in value.items():
                if key.lower() in ("action", "actiontype", "cmd", "command") and isinstance(child, str):
                    if looks_like_protocol_value(child):
                        values.add(child)
                walk(child)
        elif isinstance(value, list):
            for item in value:
                walk(item)

    for example in json_examples:
        walk(example["value"])

    for level, heading, line_no in extract_headings(markdown):
        for token in re.findall(r"[（(]([A-Z][A-Z0-9_]{2,})[）)]", heading):
            values.add(token)

    for table in tables:
        action_columns = [
            index for index, header in enumerate(table.headers)
            if re.search(r"action|command|cmd|动作|命令", header, re.IGNORECASE)
        ]
        for row in table.rows:
            for index in action_columns:
                if index < len(row):
                    for token in re.findall(r"\b[A-Z][A-Z0-9_]{2,}\b", row[index]):
                        if looks_like_protocol_value(token):
                            values.add(token)
    return sorted(values)


def analyze_protocol(path: Path) -> ProtocolSummary:
    markdown = read_text(path)
    headings = extract_headings(markdown)
    blocks = extract_code_blocks(markdown)
    json_examples = parse_json_examples(blocks)
    tables = extract_tables(markdown)
    enum_values = extract_enum_tokens(markdown)

    summary = ProtocolSummary(source=str(path))
    summary.title = headings[0][1] if headings else path.stem
    summary.headings = [heading for _, heading, _ in headings[:80]]
    summary.transports = detect_transport(markdown)
    summary.framing = detect_framing(markdown)
    summary.messages = infer_messages(json_examples)
    summary.action_values = infer_action_values(json_examples, markdown, tables)
    summary.enum_values = enum_values
    summary.error_codes = extract_error_codes(markdown, tables, enum_values)
    summary.important_rules = extract_important_rules(markdown)
    summary.json_example_count = len(json_examples)
    summary.tables_count = len(tables)
    return summary


def render_report(summary: ProtocolSummary) -> str:
    lines = [
        f"# Protocol Adaptation Report: {summary.title}",
        "",
        f"Source: `{summary.source}`",
        "",
        "## Transport And Framing",
        "",
        f"- Transport clues: {', '.join(summary.transports) if summary.transports else 'not detected'}",
        f"- Framing style: `{summary.framing.get('style', 'unknown')}`",
    ]
    if "prefix_width" in summary.framing:
        lines.append(f"- Length prefix width: `{summary.framing['prefix_width']}`")
    if "encoding" in summary.framing:
        lines.append(f"- Encoding: `{summary.framing['encoding']}`")
    if "max_body_bytes" in summary.framing:
        lines.append(f"- Max body bytes: `{summary.framing['max_body_bytes']}`")

    lines += ["", "## Message Inventory", ""]
    if summary.messages:
        lines.append("| Message | Example lines | Payload keys |")
        lines.append("|---|---:|---|")
        for name, meta in sorted(summary.messages.items()):
            keys = ", ".join(meta.get("payload_keys", [])[:30])
            if len(meta.get("payload_keys", [])) > 30:
                keys += ", ..."
            lines.append(f"| `{name}` | {', '.join(map(str, meta.get('examples', [])))} | {keys or '-'} |")
    else:
        lines.append("- No explicit message envelope examples detected.")

    lines += ["", "## Actions And Enums", ""]
    if summary.action_values:
        lines.append("- Action values: " + ", ".join(f"`{v}`" for v in summary.action_values))
    if summary.error_codes:
        lines.append("- Error codes: " + ", ".join(f"`{v}`" for v in summary.error_codes[:80]))
        if len(summary.error_codes) > 80:
            lines.append(f"- Error code list truncated in report: {len(summary.error_codes)} total.")
    if not summary.action_values and not summary.error_codes:
        lines.append("- No action or error enums detected.")

    lines += ["", "## Important Rules To Preserve", ""]
    if summary.important_rules:
        lines.extend(f"- {rule}" for rule in summary.important_rules)
    else:
        lines.append("- No mandatory/forbidden rule wording detected.")

    lines += [
        "",
        "## Client Adaptation Checklist",
        "",
        "- Implement a stream decoder that preserves leftover bytes between reads.",
        "- Compute frame lengths from encoded bytes, not character counts.",
        "- Keep unknown server fields instead of failing deserialization.",
        "- Cache match/session identifiers from the start/opening message and echo them in later requests when required.",
        "- Treat protocol-level errors and per-action business rejections as separate feedback paths.",
        "- Add tests for sticky packets, split packets, invalid length prefixes, duplicate/out-of-order actions, and unknown enum values.",
    ]
    return "\n".join(lines) + "\n"


def summary_to_json(summary: ProtocolSummary) -> str:
    return json.dumps(summary.__dict__, ensure_ascii=False, indent=2)


def json_body_for_message(name: str, data: Any) -> bytes:
    body = json.dumps({"msg_name": name, "msg_data": data}, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
    if len(body) > 99999:
        raise ValueError(f"JSON body is too large for 5-digit framing: {len(body)} bytes")
    return body


def frame_message(name: str, data: Any, prefix_width: int = DEFAULT_PREFIX_WIDTH) -> bytes:
    body = json_body_for_message(name, data)
    limit = int("9" * prefix_width)
    if len(body) > limit:
        raise ValueError(f"JSON body is too large for {prefix_width}-digit framing: {len(body)} bytes")
    return f"{len(body):0{prefix_width}d}".encode("ascii") + body


def decode_frames(chunks: Iterable[bytes], prefix_width: int = DEFAULT_PREFIX_WIDTH) -> List[Dict[str, Any]]:
    buffer = bytearray()
    frames: List[Dict[str, Any]] = []
    for chunk in chunks:
        buffer.extend(chunk)
        while len(buffer) >= prefix_width:
            prefix = bytes(buffer[:prefix_width])
            if not prefix.isdigit():
                raise ValueError(f"Invalid length prefix: {prefix!r}")
            body_len = int(prefix.decode("ascii"))
            if len(buffer) < prefix_width + body_len:
                break
            body = bytes(buffer[prefix_width : prefix_width + body_len])
            del buffer[: prefix_width + body_len]
            frames.append(json.loads(body.decode("utf-8")))
    return frames


def java_codec_source(package_name: str, prefix_width: int) -> str:
    package_line = f"package {package_name};\n\n" if package_name else ""
    return f"""{package_line}import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public final class ProtocolFrameCodec {{
    private static final int PREFIX_WIDTH = {prefix_width};
    private final StringBuilder buffer = new StringBuilder();

    public static String frame(String msgName, String msgDataJson) {{
        String body = "{{\\\"msg_name\\\":\\\"\" + escape(msgName) + \"\\\",\\\"msg_data\\\":\" + msgDataJson + \"}}\";
        int bodyBytes = body.getBytes(StandardCharsets.UTF_8).length;
        int limit = (int) Math.pow(10, PREFIX_WIDTH) - 1;
        if (bodyBytes > limit) {{
            throw new IllegalArgumentException(\"message body too large: \" + bodyBytes);
        }}
        return String.format(\"%0\" + PREFIX_WIDTH + \"d\", bodyBytes) + body;
    }}

    public List<String> feed(String chunk) {{
        buffer.append(chunk);
        List<String> bodies = new ArrayList<>();
        while (buffer.length() >= PREFIX_WIDTH) {{
            String prefix = buffer.substring(0, PREFIX_WIDTH);
            if (!prefix.matches(\"\\\\d{{\" + PREFIX_WIDTH + \"}}\")) {{
                throw new IllegalArgumentException(\"invalid length prefix: \" + prefix);
            }}
            int bodyBytes = Integer.parseInt(prefix);
            int endChar = findUtf8CharEnd(buffer, PREFIX_WIDTH, bodyBytes);
            if (endChar < 0) {{
                break;
            }}
            bodies.add(buffer.substring(PREFIX_WIDTH, endChar));
            buffer.delete(0, endChar);
        }}
        return bodies;
    }}

    private static int findUtf8CharEnd(StringBuilder value, int start, int byteCount) {{
        int bytes = 0;
        for (int i = start; i < value.length(); i++) {{
            bytes += String.valueOf(value.charAt(i)).getBytes(StandardCharsets.UTF_8).length;
            if (bytes == byteCount) {{
                return i + 1;
            }}
            if (bytes > byteCount) {{
                throw new IllegalArgumentException(\"body length splits a UTF-8 character\");
            }}
        }}
        return -1;
    }}

    private static String escape(String value) {{
        return value.replace(\"\\\\\", \"\\\\\\\\\").replace(\"\\\"\", \"\\\\\\\"\");
    }}
}}
"""


def python_codec_source(prefix_width: int) -> str:
    return f'''import json

PREFIX_WIDTH = {prefix_width}


def frame_message(msg_name, msg_data):
    body = json.dumps({{"msg_name": msg_name, "msg_data": msg_data}}, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
    limit = int("9" * PREFIX_WIDTH)
    if len(body) > limit:
        raise ValueError(f"message body too large: {{len(body)}}")
    return f"{{len(body):0{{PREFIX_WIDTH}}d}}".encode("ascii") + body


class LengthPrefixedJsonDecoder:
    def __init__(self, prefix_width=PREFIX_WIDTH):
        self.prefix_width = prefix_width
        self.buffer = bytearray()

    def feed(self, chunk):
        self.buffer.extend(chunk)
        frames = []
        while len(self.buffer) >= self.prefix_width:
            prefix = bytes(self.buffer[:self.prefix_width])
            if not prefix.isdigit():
                raise ValueError(f"invalid length prefix: {{prefix!r}}")
            body_len = int(prefix.decode("ascii"))
            frame_len = self.prefix_width + body_len
            if len(self.buffer) < frame_len:
                break
            body = bytes(self.buffer[self.prefix_width:frame_len])
            del self.buffer[:frame_len]
            frames.append(json.loads(body.decode("utf-8")))
        return frames
'''


def scaffold(protocol_path: Path, out_dir: Path, language: str, package_name: str) -> None:
    summary = analyze_protocol(protocol_path)
    prefix_width = int(summary.framing.get("prefix_width", DEFAULT_PREFIX_WIDTH))
    out_dir.mkdir(parents=True, exist_ok=True)
    write_text(out_dir / "protocol-adaptation-report.md", render_report(summary))
    write_text(out_dir / "protocol-summary.json", summary_to_json(summary))
    if language == "java":
        package_path = Path(*package_name.split(".")) if package_name else Path()
        write_text(out_dir / package_path / "ProtocolFrameCodec.java", java_codec_source(package_name, prefix_width))
    elif language == "python":
        write_text(out_dir / "protocol_codec.py", python_codec_source(prefix_width))
    else:
        raise ValueError(f"Unsupported language: {language}")


def command_analyze(args: argparse.Namespace) -> int:
    summary = analyze_protocol(Path(args.protocol))
    report = render_report(summary)
    if args.out:
        write_text(Path(args.out), report)
    else:
        sys.stdout.write(report)
    if args.summary_json:
        write_text(Path(args.summary_json), summary_to_json(summary))
    return 0


def command_frame(args: argparse.Namespace) -> int:
    data = json.loads(args.data)
    sys.stdout.buffer.write(frame_message(args.name, data, args.prefix_width))
    return 0


def command_decode(args: argparse.Namespace) -> int:
    raw = Path(args.input).read_bytes() if args.input else sys.stdin.buffer.read()
    frames = decode_frames([raw], args.prefix_width)
    for frame in frames:
        print(json.dumps(frame, ensure_ascii=False))
    return 0


def command_scaffold(args: argparse.Namespace) -> int:
    scaffold(Path(args.protocol), Path(args.out_dir), args.language, args.package)
    return 0


def command_self_test(args: argparse.Namespace) -> int:
    sample = "# Protocol\n\nTCP UTF-8 JSON 5 digit length prefix\n\n```json\n{\"msg_name\":\"ready\",\"msg_data\":{\"playerId\":1}}\n```\n\n| errorCode | meaning |\n|---|---|\n| INVALID_JSON | bad json |\n"
    temp = Path(tempfile.mkdtemp(prefix="protocol-adapter-test-"))
    try:
        spec = temp / "spec.md"
        write_text(spec, sample)
        summary = analyze_protocol(spec)
        assert summary.framing.get("prefix_width") == 5
        assert "ready" in summary.messages
        assert "INVALID_JSON" in summary.error_codes
        encoded = frame_message("ready", {"playerId": 1})
        split = [encoded[:3], encoded[3:9], encoded[9:]]
        decoded = decode_frames(split)
        assert decoded[0]["msg_name"] == "ready"
        scaffold(spec, temp / "out-java", "java", "example.protocol")
        scaffold(spec, temp / "out-python", "python", "")
        assert (temp / "out-java" / "example" / "protocol" / "ProtocolFrameCodec.java").exists()
        assert (temp / "out-python" / "protocol_codec.py").exists()
    finally:
        shutil.rmtree(temp, ignore_errors=True)
    print("self-test passed")
    return 0


def build_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(description="Analyze protocol docs and generate client adaptation helpers.")
    sub = parser.add_subparsers(dest="command", required=True)

    analyze = sub.add_parser("analyze", help="Analyze a protocol document and write an adaptation report.")
    analyze.add_argument("protocol", help="Markdown/text protocol document.")
    analyze.add_argument("--out", help="Write Markdown report to this path.")
    analyze.add_argument("--summary-json", help="Write machine-readable summary JSON to this path.")
    analyze.set_defaults(func=command_analyze)

    frame = sub.add_parser("frame", help="Create a length-prefixed JSON message.")
    frame.add_argument("--name", required=True, help="Message name, for example registration/action.")
    frame.add_argument("--data", required=True, help="JSON object for msg_data.")
    frame.add_argument("--prefix-width", type=int, default=DEFAULT_PREFIX_WIDTH)
    frame.set_defaults(func=command_frame)

    decode = sub.add_parser("decode", help="Decode length-prefixed JSON frames from a file or stdin.")
    decode.add_argument("--input", help="Input file. Reads stdin when omitted.")
    decode.add_argument("--prefix-width", type=int, default=DEFAULT_PREFIX_WIDTH)
    decode.set_defaults(func=command_decode)

    gen = sub.add_parser("scaffold", help="Generate report plus Java/Python codec scaffold.")
    gen.add_argument("protocol", help="Markdown/text protocol document.")
    gen.add_argument("--out-dir", required=True, help="Output directory.")
    gen.add_argument("--language", choices=("java", "python"), default="java")
    gen.add_argument("--package", default="protocol.generated", help="Java package name; ignored for Python.")
    gen.set_defaults(func=command_scaffold)

    test = sub.add_parser("self-test", help="Run built-in smoke tests.")
    test.set_defaults(func=command_self_test)
    return parser


def main(argv: Optional[Sequence[str]] = None) -> int:
    parser = build_parser()
    args = parser.parse_args(argv)
    try:
        return args.func(args)
    except Exception as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
