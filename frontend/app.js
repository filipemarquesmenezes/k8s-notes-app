(() => {
  const API_ROOT = "/api/notes";
  const HEALTH_URL = "/actuator/health";

  const state = {
    notes: [],
    query: "",
    activeEditId: null,
  };

  const els = {
    healthDot: document.getElementById("healthDot"),
    filterBox: document.getElementById("filterBox"),
    refreshBtn: document.getElementById("refreshBtn"),
    editorHeading: document.getElementById("editorHeading"),
    cancelEditBtn: document.getElementById("cancelEditBtn"),
    form: document.getElementById("noteEditorForm"),
    editingId: document.getElementById("editingNoteId"),
    titleField: document.getElementById("titleField"),
    contentField: document.getElementById("contentField"),
    feedback: document.getElementById("formFeedback"),
    submitBtn: document.getElementById("submitNoteBtn"),
    counter: document.getElementById("noteCounter"),
    emptyNotice: document.getElementById("emptyNotice"),
    deck: document.getElementById("notesDeck"),
  };

  function showError(message) {
    if (!message) {
      els.feedback.textContent = "";
      els.feedback.classList.add("hidden");
      return;
    }
    els.feedback.textContent = message;
    els.feedback.classList.remove("hidden");
  }

  async function checkBackendHealth() {
    try {
      const res = await fetch(HEALTH_URL, { headers: { Accept: "application/json" } });
      const ok = res.ok;
      els.healthDot.classList.toggle("healthy", ok);
      els.healthDot.classList.toggle("offline", !ok);
      els.healthDot.title = ok ? "Backend UP" : "Backend degraded";
    } catch {
      els.healthDot.classList.remove("healthy");
      els.healthDot.classList.add("offline");
      els.healthDot.title = "Backend unreachable";
    }
  }

  async function fetchNotes() {
    showError("");
    try {
      const res = await fetch(API_ROOT, { headers: { Accept: "application/json" } });
      if (!res.ok) {
        throw new Error(`Backend responded with status ${res.status}`);
      }
      state.notes = await res.json();
      renderCatalog();
    } catch (err) {
      showError(`Unable to load notes: ${err.message}`);
    }
  }

  function formatTimestamp(iso) {
    if (!iso) return "";
    const parsed = new Date(iso);
    if (Number.isNaN(parsed.getTime())) return iso;
    return parsed.toLocaleString(undefined, {
      month: "short",
      day: "numeric",
      hour: "2-digit",
      minute: "2-digit",
    });
  }

  function enterEditMode(note) {
    state.activeEditId = note.id;
    els.editingId.value = String(note.id);
    els.titleField.value = note.title || "";
    els.contentField.value = note.content || "";
    els.editorHeading.textContent = `Edit Note #${note.id}`;
    els.submitBtn.textContent = "Update Note";
    els.cancelEditBtn.classList.remove("hidden");
    showError("");
    renderCatalog();
    els.titleField.focus();
  }

  function resetComposer() {
    state.activeEditId = null;
    els.editingId.value = "";
    els.form.reset();
    els.editorHeading.textContent = "Create Note";
    els.submitBtn.textContent = "Save Note";
    els.cancelEditBtn.classList.add("hidden");
    showError("");
    renderCatalog();
  }

  async function removeNoteById(noteId) {
    try {
      const res = await fetch(`${API_ROOT}/${encodeURIComponent(noteId)}`, {
        method: "DELETE",
      });
      if (!res.ok && res.status !== 404) {
        throw new Error(`Delete failed (${res.status})`);
      }
      if (state.activeEditId === noteId) {
        resetComposer();
      }
      await fetchNotes();
    } catch (err) {
      showError(err.message);
    }
  }

  function buildCard(note) {
    const article = document.createElement("article");
    article.className = "note-card";
    if (state.activeEditId === note.id) {
      article.classList.add("active-edit");
    }

    const topBlock = document.createElement("div");
    const heading = document.createElement("h3");
    heading.textContent = note.title;
    const bodyPara = document.createElement("p");
    bodyPara.className = "note-body";
    bodyPara.textContent = note.content || "—";
    topBlock.append(heading, bodyPara);

    const footer = document.createElement("div");
    footer.className = "note-footer";

    const timeEl = document.createElement("span");
    timeEl.className = "note-timestamp";
    timeEl.textContent = formatTimestamp(note.updatedAt || note.createdAt);

    const actions = document.createElement("div");
    actions.className = "card-actions";

    const editBtn = document.createElement("button");
    editBtn.type = "button";
    editBtn.className = "btn-ghost";
    editBtn.textContent = "Edit";
    editBtn.addEventListener("click", () => enterEditMode(note));

    const delBtn = document.createElement("button");
    delBtn.type = "button";
    delBtn.className = "btn-danger";
    delBtn.textContent = "Delete";
    delBtn.addEventListener("click", () => removeNoteById(note.id));

    actions.append(editBtn, delBtn);
    footer.append(timeEl, actions);
    article.append(topBlock, footer);
    return article;
  }

  function renderCatalog() {
    const needle = state.query.trim().toLowerCase();
    const visible = needle
      ? state.notes.filter((n) =>
          `${n.title || ""} ${n.content || ""}`.toLowerCase().includes(needle)
        )
      : state.notes;

    els.counter.textContent = `${visible.length} ${visible.length === 1 ? "item" : "items"}`;
    els.deck.replaceChildren(...visible.map(buildCard));
    els.emptyNotice.classList.toggle("hidden", visible.length > 0);
  }

  els.form.addEventListener("submit", async (event) => {
    event.preventDefault();
    const title = els.titleField.value.trim();
    const content = els.contentField.value;

    if (!title) {
      showError("Please provide a non-empty note title.");
      els.titleField.focus();
      return;
    }

    const targetId = els.editingId.value;
    const isUpdate = Boolean(targetId);
    const endpoint = isUpdate ? `${API_ROOT}/${encodeURIComponent(targetId)}` : API_ROOT;
    const method = isUpdate ? "PUT" : "POST";

    els.submitBtn.disabled = true;
    try {
      const res = await fetch(endpoint, {
        method,
        headers: {
          "Content-Type": "application/json",
          Accept: "application/json",
        },
        body: JSON.stringify({ title, content }),
      });

      if (!res.ok) {
        const problem = await res.json().catch(() => null);
        throw new Error(problem?.detail || `Save failed with status ${res.status}`);
      }

      resetComposer();
      await fetchNotes();
    } catch (err) {
      showError(err.message);
    } finally {
      els.submitBtn.disabled = false;
    }
  });

  els.cancelEditBtn.addEventListener("click", resetComposer);

  els.filterBox.addEventListener("input", (e) => {
    state.query = e.target.value;
    renderCatalog();
  });

  els.refreshBtn.addEventListener("click", () => {
    checkBackendHealth();
    fetchNotes();
  });

  checkBackendHealth();
  fetchNotes();
})();
