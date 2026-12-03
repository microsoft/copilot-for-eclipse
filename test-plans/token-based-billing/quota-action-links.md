# Quota and onboarding link destinations

## Preconditions

- Run Eclipse with the GitHub Copilot plugin from this branch.
- Sign in with accounts that can exercise both additional-usage states where available.
- Allow the system browser to open links from Eclipse.

## TC-001: Upgrade Plan

1. Open a quota warning or usage menu that shows **Upgrade Plan**.
2. Activate the action.

Expected: the browser opens
`https://github.com/github-copilot/upgrade?utm_source=eclipse`.

## TC-002: Enable Additional Usage

1. Use a paid individual account whose premium quota reports `overagePermitted = false`.
2. Open the status-bar and menu-bar usage menus.
3. Activate **Enable Additional Usage** in each menu.
4. Trigger a quota-warning banner and activate the same action.

Expected: every action opens
`https://github.com/settings/billing/summary?utm_source=eclipse`.

## TC-003: Increase Budget

1. Use a paid individual account whose premium quota reports `overagePermitted = true`.
2. Repeat the usage-menu and quota-warning checks from TC-002.

Expected: every **Increase Budget** action opens
`https://github.com/settings/billing/budgets?utm_source=eclipse`.

## TC-004: Legacy Manage Premium Requests

1. Use a paid non-organization account with token-based billing disabled.
2. Open the status-bar and menu-bar usage menus.
3. Activate **Manage Premium Requests**.

Expected: the browser opens
`https://github.com/settings/billing/budgets?utm_source=eclipse` instead of the expired
`aka.ms/github-copilot-manage-overage` redirect.

## TC-005: Welcome links

1. Sign out and open the Copilot welcome panel.
2. Activate **Copilot for Free**, **Terms**, **Privacy Policy**, **public code**, and **settings**.

Expected: each link uses the listed URL. GitHub Docs URLs omit the `/en` locale prefix so the
browser's language is used. Fixed docs and settings links reuse the managed
`aka.ms/ghcp/jetbrains/*` aliases shared with the IntelliJ plugin, so they land on
`utm_source=jetbrains` destinations:

| Link | Configured URL | Final destination |
| --- | --- | --- |
| Copilot for Free | `https://docs.github.com/copilot/get-started/plans?utm_source=eclipse` | Same page in the browser's language (for example `/zh/` or `/ja/`) |
| Terms | `https://aka.ms/ghcp/jetbrains/additionalfeatures` | GitHub Terms for Additional Products and Features, `#github-copilot` section |
| Privacy Policy | `https://aka.ms/ghcp/jetbrains/privacypolicy` | GitHub General Privacy Statement |
| public code | `https://aka.ms/ghcp/jetbrains/codesuggestion` | Find matching code documentation |
| settings | `https://aka.ms/ghcp/jetbrains/settings` | `https://github.com/settings/copilot?utm_source=jetbrains` |

## TC-006: Subscription plans

1. Sign in with an account that does not have a Copilot subscription.
2. Activate **Check subscription plans**.

Expected: the link uses `https://aka.ms/ghcp/jetbrains/pricing` and lands on
`https://github.com/features/copilot/plans?utm_source=jetbrains`.

## TC-007: Copilot settings links

1. Open a menu that shows **Configure GitHub Copilot Settings** and activate it.
2. Trigger the unsupported-model warning and activate its displayed settings URL.

Expected: both links use `https://aka.ms/ghcp/jetbrains/settings` and land on
`https://github.com/settings/copilot?utm_source=jetbrains`. The unsupported-model warning continues
to display `https://github.com/settings/copilot` as its visible text.

## TC-008: Coding agent, MCP policy, and custom instructions help

1. Open a GitHub Copilot coding agent dialog and activate **Learn more**.
2. Open **Preferences > GitHub Copilot > MCP Servers** with MCP disabled by organization policy.
3. Activate **Get More Info about Copilot policies**.
4. Open **Preferences > GitHub Copilot > Custom Instructions** and activate both **Get more info**
   links (workspace and project sections).

Expected:

- Coding agent help uses `https://aka.ms/ghcp/jetbrains/cca` and lands on the coding agent
  documentation.
- MCP policy help uses `https://aka.ms/ghcp/jetbrains/mcppolicy` and lands on the Copilot policy
  documentation.
- Both custom instructions links open
  `https://docs.github.com/copilot/how-tos/copilot-on-github/customize-copilot/add-custom-instructions/add-repository-instructions?tool=eclipse&utm_source=eclipse`
  and GitHub Docs redirects them to the page in the browser's language.
