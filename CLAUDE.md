-Write as little code as possible
-Always ask about big decisions and provide brief overview of the decisions and assumptions you've made
-slowly accumulate list of future todos which will be good to implement in docs/todos.txt
-Every new feature starts with a plan in docs/plans/<feature>.md and is built by subagents:
  1. Plan: what it does, decisions and assumptions, then work packages split down to files, with exact signatures. No file has two owners. Copy the layout of docs/plans/speditor.md
  2. A planner subagent checks the plan against the code before anything is written
  3. Haiku subagents (implementer) write the packages. Shared types first, then the independent packages in parallel
  4. The main session reviews every package, builds, runs all tests and checks the pages in a browser. Subagents do not run Maven, Docker or git
  5. Update the docs and the status line of the plan, then commit. Push only when the user agrees
  Small fixes (a few files) need no plan and no subagents
