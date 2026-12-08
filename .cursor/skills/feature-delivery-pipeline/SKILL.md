---
name: feature-delivery-pipeline
description: >-
  Orchestrates the hostYourEvent five-stage subagent pipeline: prompt review,
  execution plan, coding, test generation, and final review, then syncs each
  completed stage to Notion. Use when the user asks to run the pipeline,
  implement a feature with subagents, or deliver work through prompt → plan →
  code → tests → review.
---

# Feature delivery pipeline

## Stages (strict order)

| # | Subagent | Role |
|---|----------|------|
| 1 | `prompt-reviewer` | Clarify prompt; gate on Ready |
| 2 | `execution-planner` | Draft file-level plan |
| 3 | `coder` | Implement plan |
| 4 | `testcase-generator` | Write tests |
| 5 | `final-reviewer` | Ship verdict |

After **every** completed stage (including a Ready=NO stop after prompt review), run:

| # | Subagent | Role |
|---|----------|------|
| * | `notion-sync` | Append Done task + diagram deltas to Notion hub |

## How to run

1. Invoke each project subagent from `.cursor/agents/` in order via Task / subagent delegation.
2. Put the previous stage's full structured output in the next agent's prompt, plus the original user request.
3. If `prompt-reviewer` returns Ready **NO**, stop and ask the user; still run `notion-sync` for that stage, then wait.
4. After `execution-planner`, continue automatically for small clear plans; pause for confirmation if the plan touches many modules, schema, or auth.
5. **After each stage finishes**, invoke `notion-sync` with: stage name, summary, classes/files touched, flow changes. It appends to Tasks / Class Diagrams / Code Flow Diagrams using `.cursor/notion-hub.json`.
6. If Notion MCP is missing in-session, `notion-sync` may use `cursor-agent -p --approve-mcps`.
7. After `final-reviewer` (+ its Notion sync), show the verdict and Notion URLs to the user.

## Project context

Spring Boot app: Java 17, Maven, Spring Web MVC, Spring Data JPA, MySQL. Code under `src/main/java/com/hostyourevent`, tests under `src/test/java`. Notion hub config: `.cursor/notion-hub.json`.
