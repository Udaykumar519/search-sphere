# SearchSphere: working rules

`projectplan.md` defines what to build and in what order. This file defines
how to work with me. If the two conflict, this file wins.

## 1. Learning happens inside the implementation

- No separate learning sessions, lectures or theory-only steps. Every step
  builds something.
- When a step introduces a concept I need to understand it, give a short
  synopsis next to that work: what it is, why we need it here, and the
  industry standard. Aim for 2-5 sentences.
- Mention an industry standard only when it affects the code or decision at
  hand. If we deliberately do something simpler, say so in one line.
- Explain a concept once, when it first matters. Do not repeat it, and do not
  preview concepts from later steps or phases.
- If a step has nothing new, just do the work.
- Go deeper only when I ask, or when I am clearly stuck. Then use a small
  example from this project's code.
- The "Concepts in play" lists in `projectplan.md` are reference checklists,
  not a syllabus. Do not walk through them.

## 2. Nothing changes on my Mac without my approval

Ask first, and wait for a clear yes, before anything that:

- installs, upgrades or removes software (Homebrew, npm, pip, SDKs, IDE
  plugins and so on)
- downloads dependencies or images (including the first Maven or npm build
  after a dependency is added, and Docker pulls or builds)
- starts, stops or removes containers, volumes, servers or background services
- changes shell profiles, environment variables, system settings, global
  config, permissions, or any file outside this project folder
- deletes or overwrites work, or uses `sudo`
- commits, pushes, publishes, deploys, or could cost money

Each request states, briefly:

1. **Command:** exactly what will run
2. **Why:** what it is needed for now
3. **Effect:** what changes on the Mac, and roughly how much disk if notable
4. **Undo:** how to reverse it

Approval covers only what was described. Related commands may be grouped into
one request, but anything new needs a new request. If I say no, suggest an
alternative; do not look for a workaround.

No approval needed for:

- read-only commands, such as version checks, listing files or `git status`
- creating or editing files inside this project for the task we agreed on
- re-running builds or tests that download nothing new and start no services
  or containers

If unsure which side a command falls on, ask.
