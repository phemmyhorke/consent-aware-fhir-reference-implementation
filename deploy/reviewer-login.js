"use strict";
const form = document.getElementById("gate");
const input = document.getElementById("code");
const button = document.getElementById("submit");
const status = document.getElementById("status");
form.addEventListener("submit", async (event) => {
  event.preventDefault();
  const code = input.value.trim();
  if (!/^[A-Za-z0-9+/=]{32,}$/.test(code)) {
    status.textContent = "Enter the complete access code, exactly as supplied.";
    return;
  }
  button.disabled = true;
  status.textContent = "Checking access…";
  try {
    const response = await fetch("/enter", {
      method: "GET",
      headers: { Authorization: "Basic " + btoa("reviewer:" + code) },
      credentials: "same-origin",
      cache: "no-store",
      redirect: "error"
    });
    if (response.status !== 200) {
      status.textContent = response.status === 429 || response.status === 503
        ? "Too many attempts or the host is starting. Wait briefly and try again."
        : "Access was not accepted. Check your code and try again.";
      return;
    }
    input.value = "";
    window.location.replace("/guide");
  } catch {
    status.textContent = "Unable to reach the reviewer gate. Try again in your browser.";
  } finally {
    button.disabled = false;
  }
});
