---
name: playtest-guide-quiz
description: Test whether the OpenKeeper play guides (dk2-gameplay, dk2-m*-campaign, openkeeper-playtest) are good enough for a playtester, by letting a fresh agent read them and answer questions from memory. Use when the user asks for a quiz, or after a larger change to the guides. It finds gaps, contradictions and unclear passages; it does not change the guides.
---

# Playtest guide quiz

A fresh agent reads the guides like a playtester would, then answers questions without opening them again. Wrong or missing answers show where the guides fail. The agent is not being graded, the guides are.

## Run a round

1. **Freeze the guides.** Copy `dk2-*/` and `openkeeper-playtest/` from the state to be tested into an empty folder outside the repository. Note the commit. Leave this skill out of the copy: the agent must not see the questions early.
2. **Start a fresh agent** with the model and effort playtesters use (default: sonnet, low). Never reuse one that has played, edited the guides or taken the quiz: it answers from experience. Tell it openly that this is a quiz about the guides. It reads every `SKILL.md` in that folder and other files only if a guide sends it there, as a player would; no code, no web, no running game. Then it reports that it is ready.
3. **Send the questions** from [questions.md](questions.md) only after it is ready.
4. **Check every answer yourself** against the guides, and against the code or `docs/mcp-world.md` where the guides are silent or contradict each other. The agent's own "it is in the guides" is a claim, not proof.
5. **Sort each answer** with the table below, then report.
6. **Record the round** in the history at the end of questions.md.

| Verdict | Meaning | Consequence |
|---|---|---|
| right | correct and found in the guides | none |
| gap | the guides don't say it | add it, if a player needs it |
| buried | the guides say it, the agent missed it | move or shorten, don't repeat it |
| contradiction | two passages disagree | find out which is true, fix the other |
| wrong guide | the agent repeats the guide, but the game does something else | fix the guide first, it misleads every player |
| own knowledge | right, but not from the guides | treat as a gap |

## Report

- Count per verdict, compared with the last round for the same questions.
- The gaps that cost most in a real game first, each with the guide section it belongs in.
- Quotes of unclear passages, and what is superfluous.
- Suggested changes with effort. **Change the guides only after the user agrees**; then run the questions that failed again with a new agent.

## Rules

- Keep the numbers and wording of old questions, otherwise rounds can't be compared. Add new ones at the end.
- Don't write the answers into the guides question by question. A guide that only passes the quiz is worse than before.
- Add a question when a playtest failed because its player did not know something.
- One round shows weak spots, not a precise score: another agent may miss other things.
