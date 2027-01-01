#!/bin/bash
# interrupt.sh - ends a running level_wait of the playtest agent at once (within ~0.2 s), without MCP.
# The wait answers with "interrupted": true. The flag fires once and is consumed; a flag set while no
# level_wait runs is dropped when the next one starts. Run it in WSL, after you sent the agent a message.
# Path: $OPENKEEPER_MCP_INTERRUPT, default ~/.OpenKeeper/mcp-interrupt (the game and this script must agree).
F=${OPENKEEPER_MCP_INTERRUPT:-$HOME/.OpenKeeper/mcp-interrupt}
mkdir -p "$(dirname "$F")" && : > "$F" && echo "interrupt flag set: $F"
