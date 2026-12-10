"use strict";

const byId = (id) => document.getElementById(id);
const authForm = byId("auth-form");
const actionForm = byId("action-form");
const dialog = byId("action-dialog");
const accountSelect = byId("account-select");
const sessionKey = "ledger.session";
const pageSize = 10;
const actionLabels = {
  account: "Create account",
  deposit: "Deposit",
  withdrawal: "Withdraw",
  transfer: "Transfer"
};

let token = sessionStorage.getItem(sessionKey);
let session = new AbortController();
let register = false;
let accounts = [];
let account = null;
let action = null;
let actionPending = false;
let page = 0;
let historyRequest = 0;

function showMessage(element, message = "") {
  element.textContent = message;
  element.hidden = !message;
}

function notify(message, tone = "success") {
  byId("notice").dataset.tone = tone;
  showMessage(byId("notice"), message);
}

async function api(path, body) {
  const signal = session.signal;
  const headers = { Accept: "application/json" };
  if (token) headers.Authorization = "Bearer " + token;
  if (body) headers["Content-Type"] = "application/json";

  let response;
  try {
    response = await fetch("/api/v1" + path, {
      method: body ? "POST" : "GET",
      headers,
      body: body ? JSON.stringify(body) : undefined,
      signal
    });
  } catch (error) {
    if (signal.aborted) throw error;
    throw new Error("Could not reach the banking service. Check your connection and try again.");
  }

  const data = await response.json().catch(() => null);
  signal.throwIfAborted();
  if (response.status === 401 && token) {
    signOut("Your session expired. Sign in again to continue.");
  }
  if (!response.ok) {
    const validation = Object.values(data?.fieldErrors ?? {}).join(". ");
    throw new Error(validation || data?.message || "The banking service returned an error.");
  }
  return data;
}

function formatMoney(value, currency) {
  return new Intl.NumberFormat(undefined, { style: "currency", currency }).format(value);
}

function showDashboard() {
  byId("auth").hidden = true;
  byId("dashboard").hidden = false;
  loadAccounts();
}

function signOut(message = "") {
  session.abort();
  session = new AbortController();
  sessionStorage.removeItem(sessionKey);
  token = null;
  accounts = [];
  account = null;
  historyRequest++;
  accountSelect.replaceChildren();
  renderAccount();
  activityMessage("Loading accounts…");
  byId("transactions").replaceChildren();
  if (dialog.open) dialog.close();
  byId("dashboard").hidden = true;
  byId("auth").hidden = false;
  notify("");
  showMessage(byId("auth-error"), message);
  authForm.elements.email.focus();
}

byId("sign-out").addEventListener("click", () => signOut());
byId("auth-toggle").addEventListener("click", () => {
  register = !register;
  byId("auth-title").textContent = register ? "Create your profile" : "Welcome back";
  byId("auth-copy").textContent = register ? "Register to open your first bank account." : "Sign in to your banking dashboard.";
  byId("auth-submit").textContent = register ? "Register" : "Sign in";
  byId("auth-toggle").textContent = register ? "Back to sign in" : "Create a profile";
  byId("name-field").hidden = !register;
  authForm.elements.fullName.disabled = !register;
  authForm.elements.fullName.required = register;
  authForm.elements.password.autocomplete = register ? "new-password" : "current-password";
  byId("password-hint").hidden = !register;
  showMessage(byId("auth-error"));
});

authForm.addEventListener("submit", async (event) => {
  event.preventDefault();
  const submit = byId("auth-submit");
  submit.disabled = true;
  byId("auth-toggle").disabled = true;
  showMessage(byId("auth-error"));
  const body = Object.fromEntries(new FormData(authForm));
  body.email = body.email.trim();
  if (register) body.fullName = body.fullName.trim();

  try {
    const data = await api(register ? "/auth/register" : "/auth/login", body);
    token = data.token;
    sessionStorage.setItem(sessionKey, token);
    authForm.elements.password.value = "";
    showDashboard();
    byId("overview").querySelector("h1").setAttribute("tabindex", "-1");
    byId("overview").querySelector("h1").focus();
  } catch (error) {
    showMessage(byId("auth-error"), error.message);
  } finally {
    submit.disabled = false;
    byId("auth-toggle").disabled = false;
  }
});

async function loadAccounts(selectedId = account?.id) {
  const activeSession = session;
  try {
    accounts = await api("/accounts");
    account = accounts.find((item) => item.id === selectedId) ?? accounts[0] ?? null;
    accountSelect.replaceChildren(...accounts.map((item) =>
      new Option(item.currency + " • " + item.accountNumber.slice(-8), item.id)
    ));
    if (account) accountSelect.value = String(account.id);
    renderAccount();
    await loadHistory();
  } catch (error) {
    if (session === activeSession) activityMessage(error.message);
  }
}

function renderAccount() {
  accountSelect.disabled = !account;
  if (!account) accountSelect.replaceChildren(new Option("No accounts", ""));
  byId("balance").textContent = account ? formatMoney(account.balance, account.currency) : "—";
  byId("account-number").textContent = account?.accountNumber ?? "No account selected";
  byId("copy-number").disabled = !account;
  document.querySelectorAll(".actions button").forEach((button) => { button.disabled = !account; });
}

accountSelect.addEventListener("change", () => {
  account = accounts.find((item) => String(item.id) === accountSelect.value);
  renderAccount();
  loadHistory();
});

byId("copy-number").addEventListener("click", async () => {
  if (!account) return;
  try {
    await navigator.clipboard.writeText(account.accountNumber);
    if (token) notify("Account number copied.");
  } catch {
    if (token) notify("Select the account number to copy it.", "error");
  }
});

function activityMessage(message) {
  byId("activity-table").hidden = true;
  byId("pagination").hidden = true;
  showMessage(byId("activity-message"), message);
  byId("activity-summary").textContent = "";
}

async function loadHistory(requestedPage = 0) {
  const request = ++historyRequest;
  if (!account) {
    activityMessage("Create an account to see transaction activity here.");
    return;
  }

  const selected = account;
  activityMessage("Loading transactions…");
  try {
    const result = await api("/accounts/" + selected.id + "/transactions?page=" + requestedPage + "&size=" + pageSize);
    if (request !== historyRequest) return;
    if (!result.content.length && requestedPage > 0) {
      await loadHistory(Math.max(0, result.totalPages - 1));
      return;
    }
    if (!result.content.length) {
      activityMessage("No transactions yet. Make a deposit to get started.");
      return;
    }

    page = result.page;
    byId("transactions").replaceChildren(...result.content.map((transaction) => buildRow(transaction, selected)));
    showMessage(byId("activity-message"));
    byId("activity-table").hidden = false;
    byId("activity-summary").textContent = result.totalElements + (result.totalElements === 1 ? " transaction" : " transactions");
    byId("pagination").hidden = result.totalPages <= 1;
    byId("page-label").textContent = "Page " + (page + 1) + " of " + result.totalPages;
    byId("prev").disabled = page === 0;
    byId("next").disabled = page + 1 >= result.totalPages;
  } catch (error) {
    if (request === historyRequest) activityMessage(error.message);
  }
}

function buildRow(transaction, selected) {
  const row = document.createElement("tr");
  const title = document.createElement("div");
  title.className = "kind";
  title.textContent = transaction.type[0] + transaction.type.slice(1).toLowerCase();
  const detail = document.createElement("div");
  detail.className = "detail";
  detail.textContent = transaction.description ?? "";
  row.insertCell().append(title, detail);

  const date = new Date(transaction.createdAt);
  row.insertCell().textContent = new Intl.DateTimeFormat(undefined, { dateStyle: "medium", timeStyle: "short" }).format(date);
  const status = row.insertCell();
  status.append(badge(transaction.status));
  const risk = row.insertCell();
  risk.append(badge(transaction.riskLevel + " · " + transaction.riskScore, transaction.riskLevel));
  if (transaction.riskReasons) {
    const details = document.createElement("details");
    const summary = document.createElement("summary");
    summary.textContent = "Reasons";
    const reasons = document.createElement("p");
    reasons.textContent = transaction.riskReasons;
    details.append(summary, reasons);
    risk.append(details);
  }

  const amount = formatMoney(transaction.amount, transaction.currency);
  const outgoing = transaction.sourceAccountNumber === selected.accountNumber;
  row.insertCell().textContent = transaction.status === "COMPLETED" ? (outgoing ? "−" : "+") + amount : amount;
  return row;
}

function badge(text, value = text) {
  const span = document.createElement("span");
  span.className = "pill";
  span.dataset.value = value.toLowerCase();
  span.textContent = text[0] + text.slice(1).toLowerCase();
  return span;
}

byId("prev").addEventListener("click", () => loadHistory(page - 1));
byId("next").addEventListener("click", () => loadHistory(page + 1));
document.querySelectorAll(".sidebar nav a").forEach((link) => {
  link.addEventListener("click", () => {
    document.querySelector(".sidebar nav [aria-current]")?.removeAttribute("aria-current");
    link.setAttribute("aria-current", "location");
  });
});

function actionField(id, visible, required = true) {
  const label = byId(id);
  const input = label.querySelector("input");
  label.hidden = !visible;
  input.disabled = !visible;
  input.required = visible && required;
}

document.querySelectorAll("[data-action]").forEach((button) => {
  button.addEventListener("click", () => {
    if (actionPending) return;
    action = button.dataset.action;
    if (action !== "account" && !account) return;
    const creating = action === "account";
    actionForm.reset();
    showMessage(byId("action-error"));
    showMessage(byId("action-context"), creating ? "" : account.currency + " • " + account.accountNumber);
    actionField("currency-field", creating);
    actionField("recipient-field", action === "transfer");
    actionField("amount-field", !creating);
    actionField("description-field", !creating, false);
    byId("action-title").textContent = actionLabels[action];
    byId("action-submit").textContent = actionLabels[action];
    dialog.showModal();
  });
});

byId("close-dialog").addEventListener("click", () => dialog.close());
dialog.addEventListener("cancel", (event) => {
  if (actionPending) event.preventDefault();
});

actionForm.addEventListener("submit", async (event) => {
  event.preventDefault();
  if (actionPending) return;
  const activeSession = session;
  const body = Object.fromEntries(new FormData(actionForm));
  let path = "/accounts";
  if (action === "account") {
    body.currency = body.currency.toUpperCase();
  } else {
    body.amount = body.amount.replace(",", ".");
    if (action === "transfer") {
      path = "/transfers";
      body.sourceAccountId = account.id;
      body.targetAccountNumber = body.targetAccountNumber.replace(/\s/g, "").toUpperCase();
    } else {
      path += "/" + account.id + "/" + (action === "deposit" ? "deposits" : "withdrawals");
    }
  }

  actionPending = true;
  byId("action-submit").disabled = true;
  byId("close-dialog").disabled = true;
  showMessage(byId("action-error"));
  try {
    const result = await api(path, body);
    dialog.close();
    if (action === "account") {
      notify("Account created.");
      await loadAccounts(result.id);
    } else {
      if (result.status === "BLOCKED") {
        notify("Transaction blocked. " + (result.riskReasons ?? "Review the risk details in Activity."), "error");
      } else {
        notify(actionLabels[action] + " completed.");
      }
      await loadAccounts();
    }
  } catch (error) {
    if (session === activeSession) showMessage(byId("action-error"), error.message);
  } finally {
    actionPending = false;
    byId("action-submit").disabled = false;
    byId("close-dialog").disabled = false;
  }
});

if (token) showDashboard();
