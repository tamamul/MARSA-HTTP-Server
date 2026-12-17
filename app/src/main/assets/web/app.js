const params = new URLSearchParams(window.location.search);
const token = params.get("token") || "";
let currentPath = "";
let items = [];
let viewMode = "grid";

const fileContainer = document.getElementById("fileContainer");
const breadcrumb = document.getElementById("breadcrumb");
const searchInput = document.getElementById("searchInput");
const filterType = document.getElementById("filterType");
const sortBy = document.getElementById("sortBy");
const btnToggleView = document.getElementById("btnToggleView");
const fileInput = document.getElementById("fileInput");

function apiUrl(endpoint, query = {}) {
  const qs = new URLSearchParams({ token, ...query }).toString();
  return `${endpoint}?${qs}`;
}

function formatSize(bytes) {
  if (!bytes) return "0 B";
  const units = ["B", "KB", "MB", "GB"];
  let i = 0;
  while (bytes >= 1024 && i < units.length - 1) {
    bytes /= 1024;
    i++;
  }
  return `${bytes.toFixed(1)} ${units[i]}`;
}

function isImage(mime) { return mime.startsWith("image/"); }
function isVideo(mime) { return mime.startsWith("video/"); }

async function loadFiles(path = currentPath) {
  currentPath = path;
  breadcrumb.textContent = "/" + currentPath;
  const res = await fetch(apiUrl("/api/files", { path: currentPath }));
  if (!res.ok) {
    fileContainer.innerHTML = "<p>Akses ditolak. Periksa token pada URL.</p>";
    return;
  }
  const data = await res.json();
  items = data.items || [];
  render();
}

function render() {
  const query = searchInput.value.toLowerCase();
  const filter = filterType.value;
  const sort = sortBy.value;

  let filtered = items.filter(it => {
    if (query && !it.name.toLowerCase().includes(query)) return false;
    if (filter === "folder") return it.isDirectory;
    if (filter === "image") return !it.isDirectory && isImage(it.mimeType);
    if (filter === "video") return !it.isDirectory && isVideo(it.mimeType);
    if (filter === "doc") return !it.isDirectory && !isImage(it.mimeType) && !isVideo(it.mimeType);
    return true;
  });

  filtered.sort((a, b) => {
    if (a.isDirectory !== b.isDirectory) return a.isDirectory ? -1 : 1;
    if (sort === "size") return b.size - a.size;
    if (sort === "date") return b.lastModified - a.lastModified;
    return a.name.localeCompare(b.name);
  });

  fileContainer.className = viewMode === "grid" ? "file-grid" : "file-list";
  fileContainer.innerHTML = "";

  if (currentPath) {
    const up = document.createElement("div");
    up.className = "card";
    up.innerHTML = `<div class="thumb">⬆️</div><div class="name">.. (Kembali)</div>`;
    up.onclick = () => {
      const parts = currentPath.split("/").filter(Boolean);
      parts.pop();
      loadFiles(parts.join("/"));
    };
    fileContainer.appendChild(up);
  }

  filtered.forEach(item => {
    const card = document.createElement("div");
    card.className = "card";
    const fileUrl = apiUrl("/api/file", { path: item.path });
    const dlUrl = apiUrl("/api/file", { path: item.path, download: "1" });

    let thumbContent = item.isDirectory ? "📁" : "📄";
    if (!item.isDirectory && isImage(item.mimeType)) {
      thumbContent = `<img src="${fileUrl}" loading="lazy" alt="${item.name}" />`;
    } else if (!item.isDirectory && isVideo(item.mimeType)) {
      thumbContent = `<video src="${fileUrl}#t=0.5" muted preload="metadata"></video>`;
    }

    card.innerHTML = `
      <div class="thumb">${thumbContent}</div>
      <div>
        <div class="name">${item.name}</div>
        <div class="meta">${item.isDirectory ? "Folder" : formatSize(item.size)}</div>
      </div>
      <div class="card-actions">
        ${!item.isDirectory ? `<a href="${dlUrl}">Download</a>` : ""}
        <button class="btn-ren">Rename</button>
        <button class="btn-del">Hapus</button>
      </div>
    `;

    const openAction = () => {
      if (item.isDirectory) loadFiles(item.path);
      else openPreview(item, fileUrl);
    };
    card.querySelector(".thumb").onclick = openAction;
    card.querySelector(".name").onclick = openAction;

    card.querySelector(".btn-ren").onclick = async () => {
      const newName = prompt("Nama baru:", item.name);
      if (!newName || newName === item.name) return;
      await fetch(apiUrl("/api/rename"), {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ path: item.path, newName })
      });
      loadFiles();
    };

    card.querySelector(".btn-del").onclick = async () => {
      if (!confirm(`Hapus "${item.name}"?`)) return;
      await fetch(apiUrl("/api/delete"), {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ path: item.path })
      });
      loadFiles();
    };

    fileContainer.appendChild(card);
  });
}

function openPreview(item, url) {
  const modal = document.getElementById("previewModal");
  const title = document.getElementById("previewTitle");
  const body = document.getElementById("previewBody");
  title.textContent = item.name;
  if (isImage(item.mimeType)) {
    body.innerHTML = `<img src="${url}" alt="${item.name}" />`;
  } else if (isVideo(item.mimeType)) {
    body.innerHTML = `<video src="${url}" controls autoplay></video>`;
  } else {
    body.innerHTML = `<a class="btn btn-blue" href="${apiUrl("/api/file", { path: item.path, download: "1" })}">Download ${item.name}</a>`;
  }
  modal.classList.remove("hidden");
}

document.getElementById("closeModal").onclick = () => {
  document.getElementById("previewModal").classList.add("hidden");
  document.getElementById("previewBody").innerHTML = "";
};

btnToggleView.onclick = () => {
  viewMode = viewMode === "grid" ? "list" : "grid";
  btnToggleView.textContent = viewMode === "grid" ? "Grid" : "List";
  render();
};

document.getElementById("btnNewFolder").onclick = async () => {
  const name = prompt("Nama folder baru:");
  if (!name) return;
  await fetch(apiUrl("/api/mkdir"), {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ path: currentPath, name })
  });
  loadFiles();
};

fileInput.onchange = async () => {
  if (!fileInput.files.length) return;
  const formData = new FormData();
  for (const f of fileInput.files) formData.append("file", f);
  await fetch(apiUrl("/api/upload", { path: currentPath }), {
    method: "POST",
    body: formData
  });
  fileInput.value = "";
  loadFiles();
};

searchInput.oninput = render;
filterType.onchange = render;
sortBy.onchange = render;

loadFiles("");