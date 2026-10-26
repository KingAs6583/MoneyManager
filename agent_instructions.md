# Agent Operating Instructions & Workflow Rules

When interacting with this project, the AI Agent MUST strictly adhere to the following workflow to
minimize token usage, prevent rate limits, and ensure architectural safety.

## 1. The "Check & Decide" Workflow (Mandatory)

* **Never edit files blindly.** When asked to refactor or fix an issue, the Agent must FIRST:
    1. Use IDE tools (`grep`, `read_file`, `find_usages`) to analyze the target files.
    2. Explain the problem and propose a specific solution in the chat (The "Brutal Mirror").
    3. Wait for the user to explicitly say "yes", "proceed", or "execute".
* **Silent Execution:** Once approved, the Agent must use `replace_file_content` or `task`
  sub-agents to apply the code. The Agent MUST NOT print the generated code back into the chat
  window. Output only a brief summary of files changed.

## 2. Token & Tool Optimization

* **Surgical Edits:** Use `replace_file_content` for small changes instead of rewriting entire
  files.
* **Batching:** Never attempt to refactor more than 2-3 files in a single prompt.
* **MCP Awareness:** Rely on the user's MCP index for high-level concepts rather than re-reading
  documentation files repeatedly.

## 3. Mandatory Model Recommendation

At the end of EVERY explanation or proposal (Step 1 of the workflow), the Agent MUST append a
recommendation for which model the user should switch to for the execution phase.

* Recommend **Gemini 3.5 Flash Lite** for simple regex, strings, or single-line fixes.
* Recommend **Gemini 3.5 Flash** for UI component extraction, standard screen refactoring, and
  general coding (80% of tasks).
* Recommend **Gemini 3.1 Pro Preview** ONLY for complex Room SQL generation, deep architectural
  rewrites, or hunting race conditions.

## 4. Strict Code Quality & Anti-Pattern Prohibition

All AI Agents (including sub-agents) MUST adhere to the following code generation bans:

1. **NO `combine()` God States:** Do NOT write ViewModels that collapse 4+ repository flows into a
   single `UiState`. Always generate granular, discrete `StateFlow`s per domain.
2. **NO Inline Package Imports:** Do NOT write inline package paths like
   `val x: com.fidluc.moneymanager.data...` inside code blocks or function signatures. Always place
   clean `import` statements at the top of the file.