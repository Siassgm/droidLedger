PaperLedger — Project Vision

1. Product Philosophy

PaperLedger is not an accounting form that happens to display text. It is a text editor that understands an accounting language.

The user owns the text. The interpreter must never rewrite, reorder, normalize, or repair the user's writing without explicit permission. Its responsibility is to read the text, interpret its meaning, calculate results, and report errors or warnings.

The source of truth is always the editable notebook text. Any parsed structure or calculation result is derived data that can be regenerated from that text.

2. The "@" Settlement Contract

In PaperLedger, a positive amount represents a claim or receivable, while a negative amount represents a debt or payable.

The "@" marker means that a transaction has been settled. Settlement does not remove or hide the original transaction. Instead, the interpreter includes both the original amount and an equal, opposite settlement effect in the calculation for the relevant scope.

Transaction Text| Original Effect| Settlement Effect
"- 45 @"| −45| +45
"+ 195 @"| +195| −195
"- 100"| −100| None
"+ 250"| +250| None

For example:

* Mehrad
- 45 @
+ 195 @
=
- 45 + 45
+ 195 - 195
= 0
*

The exact presentation of generated calculation details may evolve, but the semantic contract must remain stable:

- "@" does not exclude a transaction from calculation.
- The interpreter generates the opposite settlement effect exactly once within the relevant calculation scope.
- A calculated "=" result must not be added again to its parent as if it were a raw transaction.
- Settled transactions remain in the notebook's history while their outstanding balance is neutralized.

This ensures that the historical record remains intact while the outstanding balance reflects settlement.

3. Product Experience: A Notebook with IDE Capabilities

The everyday interface should feel like a personal notebook, not a complicated accounting dashboard. The document should occupy the screen by default, while development-style tools appear only when useful.

PaperLedger has three logical layers. They do not need to be presented as three large, permanent panels.

3.1. Text Editor

The editor is the user's primary workspace.

It should support:

- Free typing, deletion, selection, and movement of text without rigid form fields.
- Optional line numbers in the margin.
- Subtle syntax coloring for markers and amounts, without making the notebook feel like a conventional code editor.
- Line-type recognition based on the leading marker, while keeping the text freely editable.
- Smart completion of a new line's type based on the preceding line, with sensible behavior when the preceding line is blank.
- Reliable Undo and Redo, so users can experiment without fear of losing work.
- Inline transaction amounts and a notebook-like visual presentation.
- Right-to-left layout and Persian text support.

The editor must never silently repair the document.

For example, if the user deletes a closing "*", the interpreter must report the resulting state rather than inserting the marker again.

The interpreter adapts to the user's text; the user's text must not be silently adapted to the interpreter.

3.2. Live Interpreter

The interpreter reads the current document and produces structured meaning, calculations, diagnostics, and status information.

For example:

** Personal Account
* Café
+ 190 Purchase
- 120 Expense
=

The interpreter should recognize that the account is open, the Café category is open, two valid transactions have been entered, and the current net result is "+70".

The interpreter must distinguish between different document states:

- Valid: The line or structure can be interpreted successfully.
- Incomplete Input: The user may still be typing; the current text is not necessarily an error.
- Warning: The text is interpretable, but something may be unintended.
- Structural Error: The document contains an invalid structure, such as closing a scope that is not open.

Incomplete input should not immediately be treated as a severe error. The experience should support natural, uninterrupted writing.

3.3. Results and Diagnostics

The interpreter supplies information to the interface; it does not control or rewrite the interface.

The UI may present:

- The current balance of each account or category.
- The result of each "=" calculation boundary.
- The exact location and explanation of an error.
- A concise explanation when a scope is closed.
- The original transaction and its settlement effect for "@" transactions.

Selecting a structural diagnostic may move the cursor to the relevant line, but it must not change the document's text or line order.

The interface should make the interpreter's understanding visible without taking control away from the user.

4. Interpreter Play/Pause

The interpreter may expose two states:

- Play — Live Interpretation: Changes to the text trigger updated calculations and diagnostics. This is the default mode.
- Pause — Interpretation Suspended: The user can edit larger documents without repeatedly interpreting every intermediate change. Text editing, saving, Undo, and Redo remain active.

While paused, PaperLedger must preserve the last interpreted result and clearly indicate that it belongs to an earlier version of the document.

Stale results must never appear to represent the current text.

When Play is resumed, the interpreter processes the current document and refreshes its results.

4.1. Initial Performance Strategy

A dedicated Pause control may not be necessary in the first release. Typical notebooks should be small enough for a simple full-document interpreter to run quickly.

The initial implementation should:

1. Debounce rapid typing and interpret approximately 150–250 milliseconds after the last edit.
2. Interpret the document once per settled burst of edits, rather than once per keystroke.
3. Start with a simple, deterministic full-document pass.
4. Consider incremental interpretation only if real-world document sizes make it necessary.
5. Treat Pause as a genuine interpreter state, not a decorative button, even if its first-release UI is minimal.

Pausing interpretation must never pause document editing or saving.

5. Architectural Principle: Text Is the Source of Truth

The data flow should be:

Editable Notebook Text
          |
          v
      Interpreter
          |
          v
   Parsed Structure
          |
          v
 Calculation Results
   and Diagnostics

The parsed structure and results are derived from the text and can be regenerated whenever needed.

This principle provides several benefits:

- Interpreter errors cannot overwrite or destroy the user's original writing.
- Language rules can evolve, allowing old notebooks to be reinterpreted.
- The UI remains independent of accounting algorithms and internal parser details.
- The accounting engine can be tested without launching the Android application.
- Future features can be added without tightly coupling the editor to the calculation logic.

The editor, interpreter, parsed representation, calculation engine, and diagnostic presentation should have clear responsibilities and interfaces.

6. Independent Core Engine Before UI Refactoring

Before rewriting "MainActivity.kt", build a small, independent core that accepts notebook text and returns a structured interpretation.

The core should be deterministic and testable without Android UI dependencies.

At minimum, automated tests must cover:

- Opening and closing accounts and categories.
- Nested scopes and same-type nested scopes.
- Incoming, outgoing, and net totals at each "=" boundary.
- "@" settlement effects and the guarantee that each effect is applied exactly once.
- Prevention of double-counting calculated "=" results in parent scopes.
- Incomplete text while typing and structural errors.
- Reinterpretation after changing a marker or moving lines.
- Preservation of the original input text.
- Consistent results for equivalent input.
- Clear diagnostics for invalid input.

Only after the core behavior is well-defined and tested should the notebook UI be built on top of it.

The interface must preserve the intended notebook experience, including theming, right-to-left layout, inline editing, and transaction amounts within their own lines.

7. Guiding Principles

1. The user owns the document. Never silently rewrite or rearrange it.
2. Text is the source of truth. Parsed structures and calculations are derived data.
3. Interpretation is separate from editing. The interpreter explains the text; it does not control it.
4. Settlement preserves history. "@" adds an opposite calculation effect rather than deleting the transaction.
5. Calculation boundaries have precise semantics. Results must not be counted again as raw transactions in parent scopes.
6. Incomplete input is a normal editing state. Do not confuse it with a confirmed structural error.
7. The notebook comes first. Advanced diagnostics should support writing rather than dominate the screen.
8. Test the engine independently. Accounting rules must be verifiable without running the UI.
9. Keep the first implementation simple. Optimize based on measured needs, not speculative complexity.
10. Protect user intent. Never make silent document modifications in the name of convenience.

8. Long-Term Vision

PaperLedger should grow from a simple personal ledger into a text-based accounting editor with its own well-defined language.

Its strength is the combination of:

- A familiar, notebook-like writing experience.
- Editable, human-readable financial records.
- Explicit calculation boundaries.
- Transparent settlement behavior.
- A deterministic interpreter.
- Clear diagnostics that explain what the system understands.
- A modular architecture that supports future growth.

Future capabilities should build on this foundation rather than forcing the project to repeatedly reconnect UI behavior and accounting logic from scratch.

The long-term goal is not merely to digitize an accounting notebook. It is to create an environment in which users can write naturally, understand their financial records, and trust that every calculation follows explicit, testable rules.
