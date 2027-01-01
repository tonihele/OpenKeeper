#!/usr/bin/env python3
"""Tests for mcp.py --short on made-up answers and a fake bridge (no game): python3 test_mcp_short.py"""
import contextlib
import io
import json
import os
import socket
import socketserver
import sys
import threading
import unittest
from pathlib import Path
from unittest import mock

sys.dont_write_bytecode = True
sys.path.insert(0, str(Path(__file__).resolve().parent.parent))
import mcp  # noqa: E402

# Made-up answers in the shape the bridge gives (docs/mcp-world.md)
CREATURES = {"creatures": [
    {"id": 41, "type": "Imp", "owner": 3, "tile": [9, 27], "inHand": False, "level": 1, "state": "working",
     "health": 80, "maxHealth": 100, "gold": 0, "task": "Dig"},
    {"id": 57, "type": "Bile Demon", "owner": 4, "tile": [12, 4], "inHand": False, "level": None, "state": None,
     "health": 0, "maxHealth": None},
], "count": 2}
CREATURES_SHORT = {"creatures": [
    {"id": 7, "type": "Warlock", "owner": 3, "tile": [1, 2], "level": 3, "state": "fighting", "health": "5/20"},
], "count": 1}
# The rival (id 4) comes first on purpose: the keeper must be found by id, not by position
STATUS = {"level": "level1", "time": 120.5, "ticks": 482, "paused": False,
          "players": [{"id": 4, "gold": 4000, "mana": 0, "creatures": 3},
                      {"id": 3, "gold": 1234, "mana": 56, "creatures": 7}],
          "callToArms": None, "hand": [{"kind": "creature"}, {"kind": "gold"}], "result": None}
STATUS_KEEPER_4 = dict(STATUS, keeper=4, ticks=900,
                       hand=[])
STATUS_ENDED = dict(STATUS, result={"ended": True, "won": False})


class FakeBridgeHandler(socketserver.StreamRequestHandler):
    """Answers initialize and tools/call like the game; the answers are in server.answers by tool name"""

    def handle(self):
        while True:
            line = self.rfile.readline()
            if not line:
                return
            message = json.loads(line)
            if "id" not in message:
                continue  # notifications get no answer
            if message["method"] == "initialize":
                reply = {}
            else:
                text, failed = self.server.answers[message["params"]["name"]]
                reply = {"content": [{"type": "text", "text": text}]}
                if failed:
                    reply["isError"] = True
            self.wfile.write((json.dumps({"jsonrpc": "2.0", "id": message["id"], "result": reply}) + "\n").encode())


class FakeBridge(socketserver.ThreadingTCPServer):
    allow_reuse_address = True
    daemon_threads = True

    def __init__(self, answers):
        super().__init__(("127.0.0.1", 0), FakeBridgeHandler)
        self.answers = answers
        threading.Thread(target=self.serve_forever, daemon=True).start()


class ShortTest(unittest.TestCase):
    def setUp(self):
        self.answers = {}
        self.server = FakeBridge(self.answers)
        self.addCleanup(self.close)
        environment = mock.patch.dict(os.environ, {"MCP_PORT": str(self.server.server_address[1])})
        environment.start()
        self.addCleanup(environment.stop)

    def close(self):
        self.server.shutdown()
        self.server.server_close()

    def run_client(self, *args, stdin=None):
        out, err = io.StringIO(), io.StringIO()
        with contextlib.redirect_stdout(out), contextlib.redirect_stderr(err):
            if stdin is None:
                code = mcp.main(list(args))
            else:
                with mock.patch("sys.stdin", io.StringIO(stdin)):
                    code = mcp.main(list(args))
        return code, out.getvalue()

    def test_creatures_one_line_each(self):
        self.answers["level_creatures"] = (json.dumps(CREATURES), False)
        code, out = self.run_client("--short", "level_creatures", "{}")
        self.assertEqual(0, code)
        self.assertEqual("Imp p3 (1): 41 9,27 L1 working 80/100\nBile_Demon p4 (1): 57 12,4 L- - 0/-\n", out)

    def test_creatures_with_health_as_text_from_short_answers(self):
        self.answers["level_creatures"] = (json.dumps(CREATURES_SHORT), False)
        code, out = self.run_client("--short", "level_creatures", '{"short": true}')
        self.assertEqual("Warlock p3 (1): 7 1,2 L3 fighting 5/20\n", out)

    def test_creatures_grouped_by_type_and_owner(self):
        def creature(id, type, owner, tile=(1, 1), **more):
            return dict({"id": id, "type": type, "owner": owner, "tile": tile and list(tile), "level": 2,
                         "state": "idle", "health": "9/9"}, **more)

        answer = {"count": 4, "creatures": [
            creature(1, "Imp", 4), creature(2, "Goblin", 3), creature(3, "Imp", 3, None, inHand=True),
            creature(4, "Goblin", 3, (5, 6))]}
        self.answers["level_creatures"] = (json.dumps(answer), False)
        self.assertEqual("Goblin p3 (2): 2 1,1 L2 idle 9/9; 4 5,6 L2 idle 9/9\n"
                         "Imp p3 (1): 3 hand L2 idle 9/9\n"
                         "Imp p4 (1): 1 1,1 L2 idle 9/9\n",
                         self.run_client("--short", "level_creatures", "{}")[1])

    def test_no_creatures(self):
        self.answers["level_creatures"] = (json.dumps({"count": 0, "creatures": []}), False)
        self.assertEqual("no creatures\n", self.run_client("--short", "level_creatures", "{}")[1])

    def test_status_takes_the_keeper_by_id(self):
        self.answers["level_status"] = (json.dumps(STATUS), False)
        code, out = self.run_client("--short", "level_status", "{}")
        self.assertEqual(0, code)
        self.assertEqual("tick 482 gold 1234 mana 56 hand 2 result -\n", out)

    def test_status_follows_the_keeper_field_of_the_answer(self):
        self.answers["level_status"] = (json.dumps(STATUS_KEEPER_4), False)
        self.assertEqual("tick 900 gold 4000 mana 0 hand 0 result -\n",
                         self.run_client("--short", "level_status", "{}")[1])

    def test_status_result_when_set(self):
        self.answers["level_status"] = (json.dumps(STATUS_ENDED), False)
        self.assertEqual("tick 482 gold 1234 mana 56 hand 2 result {\"ended\":true,\"won\":false}\n",
                         self.run_client("--short", "level_status", "{}")[1])

    def test_status_without_the_keeper_is_cut_like_anything_else(self):
        answer = dict(STATUS, players=[{"id": 4, "gold": 1, "mana": 1}])
        self.answers["level_status"] = (json.dumps(answer), False)
        code, out = self.run_client("--short", "level_status", "{}")
        self.assertEqual(0, code)
        self.assertEqual(json.dumps(answer) + "\n", out)

    def test_other_answers_cut_at_500_with_a_mark(self):
        long = "x" * 1200
        self.answers["level_map"] = (long, False)
        code, out = self.run_client("--short", "level_map", "{}")
        self.assertEqual(0, code)
        self.assertEqual("x" * 500 + " [cut: 500 of 1200 characters]\n", out)

    def test_short_answer_stays_whole(self):
        self.answers["level_summary"] = ("plain text", False)
        self.assertEqual("plain text\n", self.run_client("--short", "level_summary", "{}")[1])

    def test_tool_error_stays_in_full(self):
        text = json.dumps({"error": "no room there", "detail": "y" * 40})
        self.answers["level_build_room"] = (text, True)
        code, out = self.run_client("--short", "level_build_room", "{}")
        self.assertEqual(1, code)
        self.assertEqual(text + "\n[isError]\n", out)

    def test_default_output_is_unchanged(self):
        self.answers["level_creatures"] = (json.dumps(CREATURES), False)
        self.answers["level_status"] = (json.dumps(STATUS), False)
        code, out = self.run_client("level_creatures", "{}", "level_status", "{}")
        self.assertEqual(0, code)
        self.assertEqual(json.dumps(CREATURES) + "\n" + json.dumps(STATUS) + "\n", out)

    def test_stdin_with_short(self):
        self.answers["level_status"] = (json.dumps(STATUS), False)
        self.answers["level_summary"] = ("x" * 600, False)
        code, out = self.run_client("--short", "-", stdin="level_status\nlevel_summary {}\n")
        self.assertEqual(0, code)
        self.assertEqual("tick 482 gold 1234 mana 56 hand 2 result -\n" + "x" * 500 +
                         " [cut: 500 of 600 characters]\n", out)

    def test_no_game_exit_code_2(self):
        probe = socket.socket()
        probe.bind(("127.0.0.1", 0))
        port = probe.getsockname()[1]
        probe.close()
        with mock.patch.dict(os.environ, {"MCP_PORT": str(port)}):
            err = io.StringIO()
            with contextlib.redirect_stderr(err), self.assertRaises(SystemExit) as caught:
                mcp.main(["--short", "level_status", "{}"])
        self.assertEqual(2, caught.exception.code)
        self.assertIn("no game listens", err.getvalue())


if __name__ == "__main__":
    unittest.main()
