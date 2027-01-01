#!/usr/bin/env python3
"""Client for the OpenKeeper MCP bridge (the running game, port 7345). Use this, do not write your own.

  mcp.py --list [tool]                  all tools with their arguments (name, type, required, meaning); one tool in full
  mcp.py <tool> '<json args>'           one call, the answer is printed as the game sent it (JSON)
  mcp.py <tool> '{...}' <tool> '{...}'  several calls on ONE connection, in order
  mcp.py -                              calls from stdin, one per line: <tool> <json args>
  mcp.py --short <calls as above>       the same calls, answers in a short form for reading by eye (see below)

Arguments are optional ('{}' when left out). Port: MCP_PORT (default 7345). Exit code 1 if a call was a tool error
(also printed as [isError]), 2 if the game is not reachable. The bridge serves one connection at a time and many
requests on it, so give all calls that belong together to one run. To wait for something use the tool level_wait
(untilEvent: "attack", seconds: 20), do not poll in a loop.

--short (works with calls as arguments and with -; --list ignores it):
  level_creatures (an answer with creatures and count): one line per type and owner, "Type pN (count): " and then
      "id tile Llevel state health" per creature, separated by "; " (health/maxHealth when the answer has maxHealth;
      tile "hand" for one in the hand; spaces in names become _; a missing value is -)
  level_status (an answer with players and ticks): one line: tick, gold, mana, number of things in hand, result.
      The keeper is the player whose id is the answer's keeper field, else player 3 (the keeper is always
      player 3, docs/mcp-world.md). Players are found by id, never by position.
  anything else: the first 500 characters, then [cut: 500 of N characters] when it was longer
  tool errors and JSON-RPC errors stay in full, [isError] and the exit codes are as without --short
"""
import json
import os
import socket
import sys

SHORT_LIMIT = 500
HUMAN_KEEPER = 3  # the keeper is always player 3 (LevelWorld.KEEPER, docs/mcp-world.md); used when the answer has no keeper


class Bridge:
    def __init__(self, port, short=False):
        self.short = short
        try:
            self.sock = socket.create_connection(("localhost", port), timeout=700)
        except OSError as e:
            print("no game listens on localhost:%d (%s). Start it with runWithMcp, see the skill." % (port, e), file=sys.stderr)
            sys.exit(2)
        self.file = self.sock.makefile("rwb")
        self.next_id = 1
        self.request("initialize", {"protocolVersion": "2024-11-05", "capabilities": {},
                                    "clientInfo": {"name": "mcp.py", "version": "1"}})
        self.send({"jsonrpc": "2.0", "method": "notifications/initialized"})

    def send(self, message):
        self.file.write((json.dumps(message) + "\n").encode())
        self.file.flush()

    def request(self, method, params):
        self.next_id += 1
        self.send({"jsonrpc": "2.0", "id": self.next_id, "method": method, "params": params})
        while True:
            line = self.file.readline()
            if not line:
                sys.exit("the game closed the connection")
            line = line.strip()
            if line:
                reply = json.loads(line)
                if reply.get("id") == self.next_id:
                    return reply

    def call(self, tool, arguments):
        """Prints the answer, returns whether the call was ok"""
        reply = self.request("tools/call", {"name": tool, "arguments": arguments})
        if "result" not in reply:
            print(json.dumps(reply.get("error", reply)))
            return False
        failed = reply["result"].get("isError")
        for part in reply["result"].get("content", []):
            if self.short and not failed:
                text = part.get("text", part)
                for line in short_lines(text if isinstance(text, str) else json.dumps(text)):
                    print(line)
            else:
                print(part.get("text", part))
        if failed:
            print("[isError]")
            return False
        return True

    def tools(self):
        return self.request("tools/list", {})["result"]["tools"]


def cell(value):
    """One value of a short line: no spaces (names with a space get _), None is -"""
    if value is None:
        return "-"
    if isinstance(value, list):
        text = ",".join(str(v) for v in value)
    elif isinstance(value, dict):
        text = json.dumps(value, separators=(",", ":"))
    else:
        text = str(value)
    return text.replace(" ", "_")


def cut(text):
    if len(text) <= SHORT_LIMIT:
        return text
    return text[:SHORT_LIMIT] + " [cut: %d of %d characters]" % (SHORT_LIMIT, len(text))


def creature_lines(answer):
    """One line per type and owner, ordered by owner and type"""
    groups = {}
    for c in answer["creatures"]:
        health = cell(c.get("health"))
        if "maxHealth" in c:
            health += "/" + cell(c["maxHealth"])
        tile = "hand" if c.get("tile") is None and c.get("inHand") else cell(c.get("tile"))
        entry = " ".join([cell(c.get("id")), tile, "L" + cell(c.get("level")), cell(c.get("state")), health])
        groups.setdefault((cell(c.get("owner")), cell(c.get("type"))), []).append(entry)
    return ["%s p%s (%d): %s" % (kind, owner, len(entries), "; ".join(entries))
            for (owner, kind), entries in sorted(groups.items())] or ["no creatures"]


def status_line(answer):
    keeper = answer.get("keeper", HUMAN_KEEPER)
    player = next((p for p in answer["players"] if p.get("id") == keeper), None)
    if player is None:
        raise ValueError("no player %s in the answer" % keeper)
    hand = answer.get("hand")
    return "tick %s gold %s mana %s hand %s result %s" % (
        cell(answer["ticks"]), cell(player.get("gold")), cell(player.get("mana")),
        cell(len(hand)) if isinstance(hand, list) else "-", cell(answer.get("result")))


def short_lines(text):
    """The short form of one answer text: a list of lines"""
    try:
        answer = json.loads(text)
        if isinstance(answer, dict) and "creatures" in answer and "count" in answer:
            return creature_lines(answer)
        if isinstance(answer, dict) and "players" in answer and "ticks" in answer:
            return [status_line(answer)]
    except (ValueError, KeyError, TypeError, AttributeError):
        pass
    return [cut(text)]


def describe(tool, full):
    schema = tool.get("inputSchema", {})
    required = set(schema.get("required", []))
    properties = schema.get("properties", {})
    names = sorted(properties, key=lambda n: (n not in required, n))
    signature = ", ".join(n if n in required else "[%s]" % n for n in names)
    description = tool.get("description", "")
    print("%s(%s)" % (tool["name"], signature))
    print("    " + (description if full else description.split(". ")[0].rstrip(".") + "."))
    for n in names:
        p = properties[n]
        t = p["type"] if isinstance(p.get("type"), str) else "|".join(p.get("type", ["?"]))
        extra = "".join(" %s=%s" % (k, p[k]) for k in ("minimum", "maximum", "enum") if k in p)
        print("      %s: %s%s%s - %s" % (n, t, " (required)" if n in required else "", extra, p.get("description", "")))


def main(argv):
    short = "--short" in argv
    argv = [a for a in argv if a != "--short"]
    if not argv or argv[0] in ("-h", "--help"):
        print(__doc__)
        return 0
    bridge = Bridge(int(os.environ.get("MCP_PORT", "7345")), short=short)
    if argv[0] == "--list":
        tools = bridge.tools()
        if len(argv) > 1:
            tools = [t for t in tools if t["name"] == argv[1]] or sys.exit("no tool '%s'" % argv[1])
        for tool in tools:
            describe(tool, len(argv) > 1)
        return 0
    calls = []
    if argv[0] == "-":
        for line in sys.stdin:
            if line.strip():
                tool, _, rest = line.strip().partition(" ")
                calls.append((tool, rest or "{}"))
    else:
        if len(argv) % 2:
            argv = argv + ["{}"]
        calls = list(zip(argv[0::2], argv[1::2]))
    ok = True
    for tool, text in calls:
        try:
            arguments = json.loads(text)
        except ValueError as e:
            sys.exit("the arguments of %s are not JSON: %s (%s)" % (tool, text, e))
        ok = bridge.call(tool, arguments) and ok
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
