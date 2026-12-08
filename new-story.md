---
name: uzzo-story
description: Analyzes a scope.md file (and an optional users.md for persona/actor mapping) to break its functional domains into actionable, INVEST-compliant user stories with BDD/Gherkin acceptance criteria. Writes one markdown file per story under uzz/stories/[DOMAIN]/[US-ID]/, plus a domain-indexed index.md. Use this skill whenever the user asks to generate, break down, split, or update user stories from a scope or requirements document, mentions INVEST criteria or Gherkin/BDD acceptance criteria, or wants a scope.md turned into a backlog of stories — even if they don't say "user story generator" by name.
metadata:
  version: "20261207"
---

# Skill: Generate User Stories from Scope for a Uzzo driven project

## Goal
Analyze a `scope.md` file and systematically break down its functional domains into actionable, **INVEST-compliant user stories** complete with **BDD (Given/When/Then) acceptance criteria**.

This skill needs to: read files, create nested directories, and create/edit markdown files. Use whichever file-reading and file-writing tools are available in the current environment — the workflow below is described in terms of what needs to happen, not specific tool names.
Use skill `uzzo-kb` to learn how to structure project information and Uzzo KB articles.
---

## Execution Rules & Standards

1. **INVEST Principle**: Every user story must be Independent, Negotiable, Valuable, Estimable, Small (executable within 1–3 days of work), and Testable. Split complex features into thin vertical slices rather than horizontal architectural layers (e.g., do not create standalone "database" or "API framework" stories).
2. **Strict Scope Compliance**: Do **NOT** generate user stories for any items, systems, or features explicitly listed under an "Out-of-Scope" or "Future Enhancements" heading in `scope.md`. An in-scope item that carries a deferred-phase qualifier (e.g. "post-MVP", "phase 2") is still in-scope — generate its story as normal, but note the qualifier under **Notes** so the deferral stays visible.
3. **Actor Matching**: Resolve the user roles in the `As a [User Role]` segment by reading and matching actors defined inside `users.md`. Do not invent unmapped user roles. If `users.md` is missing or doesn't cover a needed role, stop and ask rather than guessing.
4. **Identifier Formatting**: Assign a unique identifier to each story using the pattern `[DOMAIN]/US-[NUMBER]`, where `[NUMBER]` is a zero-padded, **6-digit integer** and the counter is **global across all domains** (not per-domain) — e.g. `auth/US-000001`, then `billing/US-000002`.
5. **Perspective Enforcement**: Every story must be written from the perspective of the **actual end-user/actor** who benefits from the capability, not from an internal implementation role (e.g., "Tool Developer", "System Administrator"). The `users.md` file is the authoritative source for valid actors.

---

## Execution Pipeline

### Step 0: Validate users.md (MANDATORY PRE-CHECK)
Before any story decomposition:
* **Read `users.md` first**. It must contain concrete, project-specific actor definitions with descriptions.
* If `users.md` is missing, contains only placeholders (e.g., `[ROLE]: [description]`), or lacks actors needed for the scope:
  - **STOP** and ask the user to define the actual actors in `users.md`.
  - Do NOT proceed to Step 1 until `users.md` is populated with real roles.
* **Trap warning**: The `scope.md` often contains example user stories with roles like "Tool Developer" or "Server Administrator" — these are **template examples**, not your project's actors. Always use `users.md` as the source of truth.

### Step 1: Parse & Map Domains
* **Ingest Assets**: Read and parse `scope.md` and `users.md`.
* **Map Vectors**: Extract distinct functional domains, platform environments, constraints, and valid user roles (from `users.md` only).
* **Derive Domain Codes**: If `scope.md` already labels functional domains explicitly, use those labels directly. Otherwise, derive short, stable, lowercase domain codes from the named submodules/components in the Overall Description and In-Scope Capabilities (e.g. a submodule called "BillingService" → `billing`). Group cross-cutting capabilities with no obvious owning submodule (e.g. a shared data model, persistence) under a `core` domain unless a clearer split is obvious. Before inventing a new domain code, check for an existing `uzz/stories/<DOMAIN>/` folder covering the same area and reuse it rather than creating a near-duplicate.

### Step 2: Story Decomposition
* **Slice Vertically**: Evaluate every in-scope functional domain. Slice capabilities into the smallest independent blocks that provide direct business value **to the actors in users.md**.
* **Format Structure**: Frame statements tightly around the standard format:
  `AS A [role from users.md], I WANT [capability], SO THAT [value/benefit for that role]`
* **Perspective Check**: For each draft story, ask: "Does this role in users.md actually want this, or am I writing from an implementer's view?" If the latter, reframe to the real beneficiary.
* **Actor Validation Gate**: After drafting each story, verify its `AS A [role]` exists verbatim in `users.md`. If not, either add the role to `users.md` (with user confirmation) or reframe the story.

### Step 3: Assign IDs and Persist
* **Determine the next ID**: Scan all existing `uzz/stories/*/US-*/` folders, across every domain, and take the highest `US-NUMBER` found. Continue numbering from there. Do not maintain a separate counter file — the folder structure is the single source of truth, so there is nothing that can drift out of sync with it.
* **Check for conflicts before writing**: For each story, if `uzz/stories/[DOMAIN]/[US-ID]/[US-ID].md` already exists, generate the new content and diff it against the current file content.
  - Identical → skip, no write needed.
  - Different → do **not** overwrite. Report the story ID and a short description of what changed, and wait for explicit confirmation before applying that specific update. Handle each conflicting story individually; never batch several conflicts into one blanket yes/no.
* **Write new stories**: For every story with no existing file, create the parent directories recursively and write the file at:
  `uzz/stories/[DOMAIN]/[US-ID]/[US-ID].md`
* **Keywords update**: Make sure the Keywords, References, Dependencies are properly set/updated

### Step 4: Review and Update index.md
After a user story writing/updating session, update `uzz/stories/index.md` so it reflects the current state:
- One section per domain, domain name as a second-level heading.
- In each section, a table of that domain's stories: `id | title | status`, where status is one of the values defined in User Story Standard Reference. New stories default to `TODO`; preserve the existing status of any story already in the index.

---

## 📄 Output File Template

For the full template, field specifications, INVEST principles, identifier format, Gherkin acceptance criteria rules, scope compliance, conflict resolution, and index maintenance standards, refer to the shared reference:

→ **[User Story Standard Reference](../kb/references/user_story.md)**

**Additional required field in story template:**
```
#### Perspective
[end-user | operator | developer | system] — who directly benefits from this story
```

---

## Additional Operational Instructions
* **Directory Creation**: Ensure parent directories for the domain and the `US-ID` are generated recursively before writing the file.
* **No Merged Files**: Do not lump multiple user stories together into a single file or a generic folder root. Every story demands its own folder and dedicated markdown document.
* **users.md sync**: If the scope implies actors not in `users.md`, update `users.md` first (with user agreement) before generating stories.

---

## Common Pitfalls (Lessons Learned)

| Pitfall | Symptom | Fix |
|---------|---------|-----|
| Using scope's example roles | Stories say "AS A Tool Developer" but users.md has "AI Assistant" | Read users.md **before** Step 1; treat scope roles as documentation examples only |
| Placeholder users.md | users.md contains only `[ROLE]: [description]` | **Stop at Step 0** and ask user to populate real actors |
| Implementer perspective | Stories describe internal classes/methods instead of user value | Apply Perspective Check in Step 2; reframe to "AS A [real actor] I WANT [outcome]" |
| Missing actor validation | Story references role not in users.md | Actor Validation Gate in Step 2 catches this |
| Horizontal slicing | Separate stories for "constructor", "execute method", "result object" | Slice vertically: one story per user-visible capability (execute commands, pipe, structured output) |

---

*Base directory for this skill: /home/ste/.config/kilo/skills/uzzo-init/story*
*Relative paths in this skill (e.g., scripts/, reference/) are relative to this base directory.*