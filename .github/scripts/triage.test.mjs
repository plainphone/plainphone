// SPDX-License-Identifier: Apache-2.0
// Runs the scripts inside triage.yml and triage-pulls.yml against a fake GitHub client. No network.
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { test } from "node:test";

const AsyncFunction = (async () => {}).constructor;
const WELCOME = "Thanks for the pull request. This is what happens next:";

function script(file) {
  const text = readFileSync(new URL(`../workflows/${file}`, import.meta.url), "utf8");
  const [, body] = text.split("          script: |\n");
  assert.ok(body, `${file} has a script`);
  return new AsyncFunction("github", "context", "core", body.replace(/^ {12}/gm, ""));
}

const httpError = (status) => Object.assign(new Error(`HTTP ${status}`), { status });

/** `comments` is shared between runs, like on GitHub. `fail` throws for a call such as "label 1". */
async function run(file, { eventName = "schedule", issue, pulls = [], comments = {}, fail = () => false } = {}) {
  const calls = [];
  const failures = [];
  const act = (what, number) => {
    if (fail(`${what} ${number}`)) throw httpError(500);
    calls.push(`${what} ${number}`);
  };
  const list = () => {};
  const listComments = () => {};
  const github = {
    paginate: async (method, args) => {
      if (method === list) {
        assert.equal(args.state, "open");
        return pulls;
      }
      assert.equal(method, listComments);
      return comments[args.issue_number] ?? [];
    },
    rest: {
      pulls: { list },
      repos: {
        getCollaboratorPermissionLevel: async ({ username }) => {
          if (username === "stranger") throw httpError(404);
          if (username === "broken") throw httpError(500);
          return { data: { permission: username === "maintainer" ? "admin" : "read" } };
        },
      },
      issues: {
        listComments,
        addLabels: async ({ issue_number: number, labels }) => {
          act("label", number);
          calls.push(...labels);
        },
        createComment: async ({ issue_number: number, body }) => {
          act("comment", number);
          assert.ok(body.endsWith("— the Plainphone bot"));
          (comments[number] ??= []).push({ user: { login: "github-actions[bot]" }, body });
        },
      },
    },
  };
  const core = { info() {}, error() {}, setFailed: (message) => failures.push(message) };
  const context = { eventName, payload: { issue }, repo: { owner: "o", repo: "r" }, serverUrl: "https://github.com" };
  await script(file)(github, context, core);
  return { calls, failures };
}

const user = (login, type = "User") => ({ login, type });
const pull = (number, { by = user("outsider"), days = 0, labels = [] } = {}) => ({
  number,
  user: by,
  created_at: new Date(Date.now() - days * 24 * 60 * 60 * 1000).toISOString(),
  labels: labels.map((name) => ({ name })),
});
const handled = (number) => [`comment ${number}`, `label ${number}`, "external"];

test("a new issue from outside gets the label and one answer", async () => {
  const open = (login, type) => run("triage.yml", { eventName: "issues", issue: { number: 1, user: user(login, type) } });
  assert.deepEqual((await open("outsider")).calls, ["label 1", "needs-triage", "comment 1"]);
  assert.deepEqual((await open("stranger")).calls, ["label 1", "needs-triage", "comment 1"]);
  assert.deepEqual((await open("maintainer")).calls, []);
  assert.deepEqual((await open("some-app[bot]", "Bot")).calls, []);
});

test("only new pull requests from outside are answered", async () => {
  const { calls, failures } = await run("triage-pulls.yml", {
    pulls: [
      pull(1),
      pull(2, { by: user("maintainer") }),
      pull(3, { by: user("some-app[bot]", "Bot") }),
      pull(4, { labels: ["external", "translation"] }),
      pull(5, { days: 8 }),
      pull(6, { by: user("stranger"), days: 6 }),
      pull(7, { by: null, labels: ["translation"] }),
    ],
  });
  assert.deepEqual(calls, [...handled(1), ...handled(6), ...handled(7)]);
  assert.deepEqual(failures, []);
});

test("one failing pull request does not stop the others, and the run fails", async () => {
  const { calls, failures } = await run("triage-pulls.yml", {
    pulls: [pull(1, { by: user("broken") }), pull(2), pull(3)],
    fail: (call) => call === "comment 2",
  });
  assert.deepEqual(calls, handled(3));
  assert.equal(failures.length, 1);
  assert.match(failures[0], /#1, #2/);
});

test("a run that stops between the answer and the label is finished without a second answer", async () => {
  const comments = {};
  const pulls = [pull(1)];
  const first = await run("triage-pulls.yml", { pulls, comments, fail: (call) => call === "label 1" });
  assert.deepEqual(first.calls, ["comment 1"]);
  assert.equal(first.failures.length, 1);
  const second = await run("triage-pulls.yml", { pulls, comments });
  assert.deepEqual(second.calls, ["label 1", "external"]);
  assert.deepEqual(second.failures, []);
});

test("only the bot's own welcome counts as an answer", async () => {
  const comments = {
    1: [
      { user: { login: "outsider" }, body: WELCOME },
      { user: { login: "github-actions[bot]" }, body: "Another reply from the bot" },
      { user: null, body: null },
    ],
  };
  assert.deepEqual((await run("triage-pulls.yml", { pulls: [pull(1)], comments })).calls, handled(1));
});

test("neither workflow uses a pull request event, a checkout or a value from outside", () => {
  for (const file of ["triage.yml", "triage-pulls.yml"]) {
    const text = readFileSync(new URL(`../workflows/${file}`, import.meta.url), "utf8");
    assert.doesNotMatch(text, /^ {2}pull_request/m, file);
    assert.doesNotMatch(text, /uses: actions\/checkout|^\s+(?:- )?run:|\$\{\{/m, file);
  }
});
