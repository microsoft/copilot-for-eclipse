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
2. Activate **Terms**, **Privacy Policy**, **public code**, and **settings**.

Expected: each link opens its direct GitHub Docs or GitHub Settings destination. None of these
links uses an `aka.ms/github-copilot-*` redirect.
