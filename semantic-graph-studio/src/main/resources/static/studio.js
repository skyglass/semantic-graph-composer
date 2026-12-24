"use strict";

// The admin UI: the logged-in person's own workspace, from GET api/workspace (A3, A5, A9).
function cookie(name) {
  const found = document.cookie.split("; ").find((entry) => entry.startsWith(name + "="));
  return found ? decodeURIComponent(found.substring(name.length + 1)) : "";
}

function text(id, value) {
  document.getElementById(id).textContent = value;
}

function show(view) {
  text("name", view.workspace);
  text("schema", view.schema);
  text("namespace", view.namespace);
  text("role", view.role);
  text("gateway-url", view.gatewayUrl);
  text("client-id", view.clientId);
  text("token-endpoint", view.tokenEndpoint);
  text("application-address", view.applicationAddress
    + (view.applicationServed ? "" : " (served once the studio is installed)"));
  const steps = document.getElementById("next-steps");
  steps.replaceChildren(...view.nextSteps.map((step) => {
    const item = document.createElement("li");
    const button = document.createElement("button");
    button.type = "button";
    button.textContent = step.title;
    button.disabled = !step.available;
    item.append(button);
    if (!step.available) {
      const later = document.createElement("span");
      later.className = "later";
      later.textContent = " coming with " + step.issue;
      item.append(later);
    }
    return item;
  }));
  // The settings of the library's data source, ready for application.properties (K9); the secret stays a placeholder.
  document.getElementById("copy").onclick = () => navigator.clipboard.writeText([
    "semantic-graph.gateway.url=" + view.gatewayUrl, "semantic-graph.gateway.user=" + view.role,
    "semantic-graph.gateway.client-id=" + view.clientId,
    "semantic-graph.gateway.client-secret=${WORKSPACE_CLIENT_SECRET}",
    "semantic-graph.gateway.token-endpoint=" + view.tokenEndpoint].join("\n"));
  document.getElementById("status").hidden = true;
  document.getElementById("refusal").hidden = true;
  document.getElementById("workspace").hidden = false;
}

function refuse(refusal) {
  text("refusal-code", refusal.code);
  text("refusal-message", refusal.message);
  document.getElementById("status").hidden = true;
  document.getElementById("refusal").hidden = false;
}

async function load() {
  text("status", "Preparing your workspace…");
  document.getElementById("status").hidden = false;
  const answer = await fetch("api/workspace", { headers: { Accept: "application/json" } });
  if (answer.status === 401) {
    window.location.assign("oauth2/authorization/keycloak");
    return;
  }
  const body = await answer.json();
  if (answer.ok) {
    show(body);
  } else {
    refuse(body);
  }
}

document.addEventListener("DOMContentLoaded", () => {
  document.getElementById("csrf").value = cookie("XSRF-TOKEN");
  document.getElementById("retry").onclick = load;
  load();
});
