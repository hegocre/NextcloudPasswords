# Contributing Guidelines

Thank you for your interest in contributing to this project! Because this repository is maintained with limited time and resources, please follow these guidelines so I can review contributions effectively.

## Discuss Big Changes First

Please open an Issue before submitting a Pull Request for:
- New features or major enhancements
- Architectural changes or large refactors
- Any PR exceeding 300–400 lines of changed code (excluding lockfiles or auto-generated files)
Unsolicited PRs that introduce major changes or large volumes of code without prior discussion may be closed without review. Opening an Issue first ensures your idea aligns with the project's scope and saves you from writing code that won't be merged.

## Keep Pull Requests Small and Focused

- One concern per PR: Do not bundle unrelated bug fixes, formatting changes, and features into the same PR.
- Limit open PRs: Please avoid opening multiple large PRs at the same time. Wait until your current PR is reviewed or merged before submitting the next one.

## What You Can Submit Directly

You do not need to open an Issue beforehand for small, self-contained improvements, such as:
- Fixing typos or improving documentation
- Resolving minor, well-defined bugs (especially if accompanied by a test)

## Before Submitting a PR

- Ensure all existing tests pass and add tests for any new bug fixes.
- Keep your commit history clean and write a clear PR description explaining what changed and why.
- Keep the project's scope in mind. Not every useful feature belongs in this project.

## AI-Assisted Contributions

Using AI tools to assist with writing, refactoring, or testing code is welcome, provided you take full human ownership of the final result. However, fully automated, unreviewed AI-generated PRs are not accepted.
If you use AI to help create your contribution, you must follow these rules:
- Full comprehension: You must understand every line of code you submit. If you cannot explain how your code works, justify the design choices, or answer technical questions during review, the PR will be closed.
- Mandatory disclosure: You must explicitly disclose in your PR description which AI models and tools were used (e.g., Claude Opus 5.6, DeepSeek V4.1 Flash 1214, Cursor, GitHub Copilot) and briefly note how they were used.
- Human-written descriptions: Do not submit auto-generated PR summaries. Write the PR description yourself so it accurately reflects your intent and testing.
- Thorough verification: AI-generated code can introduce subtle edge-case bugs or non-existent APIs. Verify and test all changes locally before submitting.
