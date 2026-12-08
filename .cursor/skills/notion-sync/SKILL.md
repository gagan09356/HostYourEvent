---
name: notion-sync
description: >-
  Syncs completed hostYourEvent work to Notion by appending Tasks, class
  diagrams, and code flow diagrams. Use after every pipeline stage or when the
  user asks to push a summary to Notion.
---

# Notion sync

## When

After each feature-delivery stage completes, or on explicit “push to Notion”.

## Steps

1. Read `.cursor/notion-hub.json` for hub / Class Diagrams / Code Flow / Tasks URLs.
2. Delegate to the `notion-sync` project subagent (`.cursor/agents/notion-sync.md`) with stage summary, files/classes touched, and flow notes.
3. Agent must append only — fetch existing pages first; never wipe content.
4. Always add a Tasks row (`Status=Done`). Append Mermaid only when classes or flows changed.
5. If Notion MCP is unavailable, use:
   `cursor-agent -p --force --approve-mcps --trust --output-format text "..."`
6. Report updated Notion URLs to the user.
