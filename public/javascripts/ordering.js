"use strict";

for (const scope of document.querySelectorAll("[data-ordering]")) {
  const list = scope.querySelector("[data-order-list]");
  const status = scope.querySelector("[data-order-status]");
  const token = scope.querySelector('input[name="csrfToken"]').value;
  let confirmed = Array.from(list.children);
  let saving = false;
  let dragged = null;

  function controls() {
    const rows = Array.from(list.children);
    rows.forEach((row, index) => {
      row.querySelector('[data-order-move="-1"]').disabled = saving || index === 0;
      row.querySelector('[data-order-move="1"]').disabled = saving || index === rows.length - 1;
      row.querySelector(".order-handle").draggable = !saving && rows.length > 1;
    });
    scope.setAttribute("aria-busy", String(saving));
  }

  function render(rows) {
    for (const row of rows) list.appendChild(row);
    controls();
  }

  async function save(rows, focus) {
    if (saving || rows.every((row, index) => row === confirmed[index])) return;
    saving = true;
    render(rows);
    status.classList.remove("error");
    status.textContent = "Saving order…";
    const body = new URLSearchParams({ csrfToken: token });
    rows.forEach((row, index) => body.append(`ids[${index}]`, row.dataset.orderId));
    try {
      const response = await fetch(scope.dataset.orderUrl, {
        method: "POST",
        credentials: "same-origin",
        headers: { Accept: "application/json" },
        body,
      });
      if (!response.ok) throw new Error("Order save rejected");
      const saved = await response.json();
      const ids = saved.ids.map(String);
      const byId = new Map(rows.map(row => [row.dataset.orderId, row]));
      if (ids.length !== rows.length || new Set(ids).size !== ids.length || ids.some(id => !byId.has(id))) {
        throw new Error("Invalid saved order");
      }
      confirmed = ids.map(id => byId.get(id));
      render(confirmed);
      status.textContent = "Order saved.";
    } catch (_) {
      render(confirmed);
      status.classList.add("error");
      status.textContent = "Could not confirm the saved order. Reload the page and try again.";
    } finally {
      saving = false;
      controls();
      if (focus) {
        // A moved button can now be disabled at a boundary; keep keyboard focus in its row.
        const next = focus.disabled
          ? focus.closest("tr").querySelector("[data-order-move]:not(:disabled)")
          : focus;
        if (next) next.focus();
      }
    }
  }

  list.addEventListener("click", event => {
    const button = event.target.closest("[data-order-move]");
    if (!button || saving || button.disabled) return;
    const row = button.closest("[data-order-id]");
    const rows = Array.from(list.children);
    const index = rows.indexOf(row);
    const destination = index + Number(button.dataset.orderMove);
    if (destination < 0 || destination >= rows.length) return;
    rows.splice(index, 1);
    rows.splice(destination, 0, row);
    void save(rows, button);
  });

  list.addEventListener("dragstart", event => {
    const handle = event.target.closest(".order-handle");
    if (!handle || saving) {
      event.preventDefault();
      return;
    }
    dragged = handle.closest("[data-order-id]");
    dragged.classList.add("order-dragging");
    event.dataTransfer.effectAllowed = "move";
    event.dataTransfer.setData("text/plain", dragged.dataset.orderId);
  });

  list.addEventListener("dragover", event => {
    if (dragged && !saving) {
      event.preventDefault();
      event.dataTransfer.dropEffect = "move";
    }
  });

  list.addEventListener("drop", event => {
    if (!dragged || saving) return;
    event.preventDefault();
    const target = event.target.closest("[data-order-id]");
    if (!target || target === dragged || target.parentElement !== list) return;
    const rows = Array.from(list.children).filter(row => row !== dragged);
    const bounds = target.getBoundingClientRect();
    const after = event.clientY > bounds.top + bounds.height / 2;
    rows.splice(rows.indexOf(target) + (after ? 1 : 0), 0, dragged);
    void save(rows);
  });

  list.addEventListener("dragend", () => {
    if (dragged) dragged.classList.remove("order-dragging");
    dragged = null;
  });
  controls();
}
