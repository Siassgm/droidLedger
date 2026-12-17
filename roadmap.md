PaperLedger — Technical Roadmap

1. Project Vision

PaperLedger is a live, text-based ledger editor inspired by a code editor (IDE) and a notebook.

The user writes accounting data as plain text. The application continuously parses the text, analyzes its structure, calculates balances, and displays contextual hints and diagnostics alongside the source.

The source text is the single source of truth.

The application must never silently rewrite, normalize, reorder, or delete user-written text. Parsing, structural analysis, calculations, and editor hints are derived from the source and must remain separate from it.

The application should support incremental development, predictable behavior, and automated testing.

2. Core Architectural Principles

1. Source-first: The document text is the authoritative input.
2. Live updates: Structural analysis and calculations are refreshed after every edit.
3. Separation of concerns: Parsing, structural analysis, calculations, diagnostics, and UI rendering must be separate responsibilities.
4. No silent correction: Invalid or incomplete input must be reported without automatically modifying the source.
5. Explicit scope: Every node has a well-defined parent and scope.
6. Deterministic results: Identical source text must produce identical syntax trees, diagnostics, and calculation results.
7. Testable core: Parsing and calculation logic must be testable without Android UI components.
8. Stable line references: Diagnostics and contextual hints must identify the relevant source lines.
9. No premature optimization: Correctness comes first. Optimize recalculation only when profiling demonstrates a need.
10. Preserve working behavior: Every stage must pass the existing regression tests before new functionality is considered complete.

3. Current Language Contracts

These contracts describe the intended behavior of the document language. Any ambiguous arithmetic semantics must be specified before implementing them.

3.1 Accounts and Categories

- "** Account name" opens an account.
- "**" closes the current account.
- "* Category name" opens a category.
- "*" closes the current category.

Opening markers establish structural scopes. Closing markers end the corresponding scopes.

The analyzer must be able to identify which opening marker a closing marker refers to.

Example:

Line 20: * Cafe
...
Line 40: * /Cafe

The editor should display a derived hint for line 40:

"Close category "Cafe" (opened at line 20)"

This hint must not be inserted into the source text.

The precise closing-marker syntax must be finalized against the current parser implementation before changing it.

3.2 Transactions

- "+" introduces a positive transaction.
- "-" introduces a negative transaction.
- A transaction is a node in the document structure, not merely a line of text.
- A transaction may belong to an account, category, or another transaction if the language's nesting rules allow it.
- A transaction's parent must be represented explicitly in the syntax tree.

The parser must not assume that every transaction is a direct child of the document root.

3.3 Settlement Marker

The current parser recognizes "@" as a settlement or reversal-related marker.

Examples:

+ 100 noodles @
+ 100 noodles @ 70
- 100 cost @ 70

The parser currently extracts the transaction amount, settlement state, and optional settlement amount.

The calculator must not infer the final financial effect of "@" solely from the parsed fields. Its arithmetic and business rules must be documented and tested separately.

3.4 Calculation Markers

Three calculation markers exist:

- "=" — calculation grouped by description and sign.
- "==" — calculation aggregated by sign.
- "===" — final balance calculation.

Scope contract: A calculation marker operates on transactions at its own structural level, up to the boundary of its parent scope. It must not accidentally include transactions inside child accounts, categories, or other nested scopes.

The exact output and arithmetic behavior of each calculation marker must be specified before implementing the calculation engine.

Calculation markers are structural instructions, not ordinary transactions.

3.5 Numeric Input

The parser currently supports Western and Persian digits and normalizes numeric input internally for parsing.

Examples of input formats to preserve and test:

- "100"
- "100.50"
- Persian digits such as "۱۰۰"
- Persian decimal separator "٫"
- Thousands separators where supported by the current parser

Normalization must never alter the source text displayed to the user.

4. Target Architecture

The following modules should have distinct responsibilities. They do not all need to be created at once.

4.1 Document State

Responsibilities:

- Store the original source text.
- Track text changes.
- Provide the current document version or revision number.
- Trigger analysis when the source changes.
- Ensure results correspond to the latest revision.

The editor must remain usable while analysis runs. If asynchronous analysis is introduced, stale results must not overwrite newer results.

4.2 LedgerParser

Input: source text.

Output:

- Syntax tree.
- Source locations for nodes.
- Parse diagnostics.

Responsibilities:

- Recognize markers and line types.
- Parse transaction fields.
- Build the parent-child hierarchy.
- Preserve source line numbers and ranges.
- Report malformed syntax without modifying the input.

The parser must not calculate balances or render UI hints.

4.3 LedgerAnalyzer

Input: syntax tree and source locations.

Output:

- Structural relationships.
- Opening/closing marker matches.
- Scope information.
- Structural diagnostics.
- Contextual editor hints.

Responsibilities:

- Match closing markers with their opening markers.
- Detect unmatched closing markers.
- Detect unclosed accounts and categories.
- Detect invalid nesting.
- Identify each calculation marker's parent scope and applicable range.
- Produce references such as "closes category opened at line 20."

The analyzer must not modify source text or perform financial calculations.

4.4 LedgerCalculator

Input: syntax tree and calculation rules.

Output:

- Calculation results.
- Grouped totals.
- Balances.
- Calculation-specific diagnostics.

Responsibilities:

- Implement "=", "==", and "===".
- Respect the structural scope of each calculation.
- Exclude nested child scopes when the marker operates on its own level.
- Apply documented transaction and settlement rules.
- Represent invalid or incomplete calculations explicitly.

The calculator must not parse raw source text independently or depend on Compose UI components.

4.5 Editor UI

Responsibilities:

- Display and edit plain text.
- Preserve source characters and line order.
- Refresh analysis and calculation results live.
- Display contextual hints and diagnostics alongside relevant lines.
- Make it easy to identify the line and scope referenced by a hint.
- Support RTL/Persian text and mixed numeric input.
- Keep derived hints separate from the editable document.

The UI must not implement independent copies of parser or calculator rules.

4.6 Analysis Coordinator

Responsibilities:

- Connect document changes to parsing, structural analysis, and calculation.
- Ensure the pipeline runs in the correct order.
- Publish a consistent analysis snapshot to the UI.
- Avoid displaying results from an outdated document revision.

Initial implementation may recalculate the entire document after each edit. Incremental parsing and calculation are future optimizations, not prerequisites.

5. Implementation Roadmap

Phase 0 — Establish a Stable Baseline

Tasks

- [ ] Inspect the current repository and confirm the actual implementation.
- [ ] Run the existing unit tests.
- [ ] Run a debug build.
- [ ] Confirm the current parser contracts against the source code.
- [ ] Record existing tests and known limitations.
- [ ] Keep a clean Git commit before beginning architectural changes.

Acceptance criteria

- Existing tests pass.
- A debug APK can be built.
- Current behavior is documented.
- No unrelated UI or parser behavior is accidentally changed.

Phase 1 — Structural Analysis and Marker Matching

Goal

Build a reliable structural analyzer that understands scope boundaries and provides contextual hints for opening and closing markers.

Tasks

- [ ] Review the parser's syntax tree and source-location model.
- [ ] Ensure every node has a stable line reference.
- [ ] Define how opening and closing markers are represented.
- [ ] Implement matching between closing markers and opening markers.
- [ ] Report unmatched closing markers.
- [ ] Report unclosed accounts and categories.
- [ ] Detect invalid nesting and scope violations.
- [ ] Determine the applicable parent scope for each calculation marker.
- [ ] Produce structured hints that reference source lines.
- [ ] Keep all hints outside the original source text.

Tests

- [ ] A category closes the correct category when nested categories exist.
- [ ] An account closes the correct account.
- [ ] A closing marker without a matching opening marker produces a diagnostic.
- [ ] An unclosed category produces a diagnostic.
- [ ] An unclosed account produces a diagnostic.
- [ ] Nested scopes do not accidentally match unrelated markers.
- [ ] Inserting or deleting lines updates the reported line numbers.
- [ ] Editing a scope name updates the match or diagnostic.
- [ ] Analysis never changes the source text.
- [ ] Empty and incomplete documents are handled safely.

Acceptance criteria

The analyzer returns reliable structural information and line-specific hints for the current document. Existing parser tests continue to pass.

Phase 2 — Specify Calculation Semantics

Goal

Define the precise arithmetic contract before implementing the calculation engine.

Tasks

- [ ] Define the behavior of "=".
- [ ] Define the behavior of "==".
- [ ] Define the behavior of "===".
- [ ] Specify which transactions qualify for each calculation.
- [ ] Specify how descriptions are compared and grouped.
- [ ] Specify how positive and negative transactions are grouped.
- [ ] Define how child accounts, categories, and transactions affect calculations.
- [ ] Define settlement and reversal behavior for "@".
- [ ] Define how invalid amounts affect results.
- [ ] Define how incomplete calculations are represented.
- [ ] Define the output format and source-line references for calculation results.

Required scope rule

Calculation markers operate on transactions at their own structural level, up to the boundary of their parent scope. They must not unintentionally absorb transactions inside child scopes.

Tests

Create small example documents with hand-calculated expected results for each marker.

- [ ] Positive transactions only.
- [ ] Negative transactions only.
- [ ] Mixed positive and negative transactions.
- [ ] Repeated descriptions.
- [ ] Different descriptions.
- [ ] Nested categories.
- [ ] Nested accounts.
- [ ] Transactions inside child scopes.
- [ ] Empty calculation ranges.
- [ ] Invalid transaction amounts.
- [ ] Settlement markers with and without a settlement amount.
- [ ] Multiple calculation markers in one document.

Acceptance criteria

Every calculation rule has an explicit definition and at least one test. No arithmetic behavior is inferred merely from the marker's name.

Phase 3 — Implement LedgerCalculator

Goal

Implement the calculation rules independently of the editor.

Tasks

- [ ] Create "LedgerCalculator.kt".
- [ ] Define calculation input and output models.
- [ ] Implement "=" according to the agreed specification.
- [ ] Implement "==" according to the agreed specification.
- [ ] Implement "===" according to the agreed specification.
- [ ] Respect parent scopes and child-scope boundaries.
- [ ] Implement the agreed settlement behavior.
- [ ] Return structured calculation diagnostics.
- [ ] Preserve source references for every result.
- [ ] Avoid UI dependencies.

Tests

- [ ] All Phase 2 arithmetic examples produce their expected results.
- [ ] Nested transactions are included or excluded according to the specification.
- [ ] Child scopes do not leak into parent-level calculations.
- [ ] Results remain deterministic.
- [ ] Invalid input does not crash the calculator.
- [ ] Recalculating the same syntax tree produces the same result.
- [ ] Parser and calculator tests can run without launching Android UI.

Acceptance criteria

The calculation engine works independently and all specified arithmetic tests pass.

Phase 4 — Build the Live Text Editor

Goal

Replace the form-oriented interaction with a notebook-like, text-first editing experience.

Tasks

- [ ] Review the existing MainActivity and UI implementation.
- [ ] Introduce a document state backed by source text.
- [ ] Build the primary editing surface around multiline text.
- [ ] Preserve the user's text exactly as entered.
- [ ] Connect document changes to the analysis pipeline.
- [ ] Display structural hints beside the relevant lines.
- [ ] Display parse and structural diagnostics without rewriting the source.
- [ ] Display calculation results in a separate derived presentation.
- [ ] Support Persian RTL text and mixed-direction numeric content.
- [ ] Preserve cursor position and selection during analysis updates.
- [ ] Avoid rebuilding or replacing the editor contents unnecessarily.
- [ ] Ensure editing remains responsive for realistic document sizes.

Tests

- [ ] Typing updates the analysis.
- [ ] Editing a transaction updates calculation results.
- [ ] Inserting a line updates line references.
- [ ] Deleting a line updates structural matches.
- [ ] Invalid intermediate text remains editable.
- [ ] Hints are not included in copied or exported source text.
- [ ] Reopening a saved document preserves its source.
- [ ] RTL text, digits, punctuation, and markers remain readable and editable.

Acceptance criteria

Users can work directly in a text document while the app displays up-to-date analysis and calculations without modifying the source.

Phase 5 — Integrate the Live Analysis Pipeline

Goal

Connect the editor, parser, analyzer, and calculator into one reliable update cycle.

Pipeline

1. The user edits the source.
2. The document state records the new revision.
3. The parser builds the syntax tree.
4. The analyzer resolves scopes and produces structural hints.
5. The calculator evaluates applicable calculation markers.
6. The UI displays the results for the current revision.

Tasks

- [ ] Implement an analysis coordinator.
- [ ] Define a single analysis snapshot model.
- [ ] Connect parser, analyzer, and calculator outputs.
- [ ] Ensure diagnostics and calculations refer to the correct revision.
- [ ] Handle incomplete input during editing.
- [ ] Prevent stale asynchronous results from replacing newer results.
- [ ] Keep errors local to the relevant lines where possible.

Tests

- [ ] A single edit refreshes all affected derived outputs.
- [ ] A structural edit updates both marker matches and calculations.
- [ ] Rapid successive edits do not leave stale results on screen.
- [ ] Parser errors do not crash the editor.
- [ ] Calculator errors do not prevent source editing.
- [ ] All displayed results correspond to the current document revision.

Acceptance criteria

The application consistently displays a coherent analysis of the latest document state.

Phase 6 — Persistence and Document Management

Goal

Make documents reliable and safe to use as real accounting notebooks.

Tasks

- [ ] Define the document storage format.
- [ ] Save the original source text.
- [ ] Load saved documents without rewriting their contents.
- [ ] Handle unsaved changes.
- [ ] Define basic document creation, naming, and reopening flows.
- [ ] Ensure calculations are derived from saved source rather than becoming a second source of truth.
- [ ] Decide whether and how to store optional metadata separately from the source.

Tests

- [ ] Saving and reopening preserves the source text.
- [ ] Empty documents can be saved and reopened.
- [ ] Invalid or incomplete documents can be saved.
- [ ] Derived results can be regenerated after reopening.
- [ ] Interrupted or failed saves do not silently destroy the last valid document.

Acceptance criteria

The user can reliably save, reopen, and continue editing a document without losing source data.

Phase 7 — Regression, Reliability, and Performance

Goal

Ensure the editor remains correct as the language and application grow.

Tasks

- [ ] Maintain a comprehensive parser test suite.
- [ ] Maintain structural analyzer tests.
- [ ] Maintain calculation tests.
- [ ] Add end-to-end tests for representative documents.
- [ ] Test malformed and incomplete documents.
- [ ] Test large documents.
- [ ] Measure recalculation performance before optimizing.
- [ ] Optimize only demonstrated bottlenecks.
- [ ] Consider incremental parsing and recalculation if necessary.
- [ ] Document language rules and known limitations.

Acceptance criteria

The app builds reliably, automated tests pass, source text remains safe, and live analysis performs adequately for the intended document sizes.

6. Cross-Phase Rules

These rules apply throughout development:

- [ ] Run relevant unit tests after each change.
- [ ] Run the full unit test suite before completing a phase.
- [ ] Build a debug APK at appropriate integration checkpoints.
- [ ] Do not combine unrelated architectural changes into one commit.
- [ ] Keep parser, analyzer, calculator, and UI responsibilities separate.
- [ ] Do not silently change existing language syntax.
- [ ] Add regression tests whenever a bug is fixed.
- [ ] Update this roadmap when a phase is completed or a contract changes.
- [ ] Do not mark a phase complete until its acceptance criteria are met.

7. Immediate Next Steps

Work in this order:

1. Verify the current parser and syntax-tree implementation.
2. Design the structural analyzer's input, output, and diagnostic models.
3. Implement marker matching and scope diagnostics.
4. Add unit tests for nested scopes, mismatches, and source-line references.
5. Run the existing and new tests.
6. Commit the completed structural-analysis phase.
7. Specify and test the exact calculation semantics.
8. Implement the calculation engine.
9. Integrate the live pipeline into the text editor.
10. Complete persistence, regression, and performance work.

Current priority: Phase 1 — Structural Analysis and Marker Matching.

Do not start calculation implementation until the semantics in Phase 2 are explicit. Do not start a major editor rewrite until the parser and analysis interfaces are sufficiently stable.

