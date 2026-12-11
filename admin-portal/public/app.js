import { initializeApp } from "https://www.gstatic.com/firebasejs/11.10.0/firebase-app.js";
import {
  getAuth,
  GoogleAuthProvider,
  onAuthStateChanged,
  signInWithEmailAndPassword,
  signInWithPopup,
  signOut
} from "https://www.gstatic.com/firebasejs/11.10.0/firebase-auth.js";
import {
  collection,
  deleteDoc,
  doc,
  getDoc,
  getFirestore,
  onSnapshot,
  orderBy,
  query,
  setDoc
} from "https://www.gstatic.com/firebasejs/11.10.0/firebase-firestore.js";

const firebaseConfig = {
  apiKey: "AIzaSyCkWmAso37spoaitLrv-78VEzeoVHp7ySo",
  authDomain: "mediconnect-care-1456.firebaseapp.com",
  projectId: "mediconnect-care-1456",
  storageBucket: "mediconnect-care-1456.firebasestorage.app",
  messagingSenderId: "707792547009",
  appId: "1:707792547009:web:700499daeaead37538f840"
};

const ADMIN_EMAIL = "navaneeth.j1456@gmail.com";

const app = initializeApp(firebaseConfig);
const auth = getAuth(app);
const db = getFirestore(app);

if ("serviceWorker" in navigator) {
  navigator.serviceWorker.register("/sw.js").catch(() => {});
}

let deferredPrompt = null;
const installPwaBtn = document.getElementById("install-pwa-btn");
window.addEventListener("beforeinstallprompt", (e) => {
  e.preventDefault();
  deferredPrompt = e;
  installPwaBtn?.classList.remove("hidden");
});
installPwaBtn?.addEventListener("click", async () => {
  if (!deferredPrompt) return;
  deferredPrompt.prompt();
  await deferredPrompt.userChoice;
  deferredPrompt = null;
  installPwaBtn.classList.add("hidden");
});

const authScreen = document.getElementById("auth-screen");
const dashboardScreen = document.getElementById("dashboard-screen");
const authError = document.getElementById("auth-error");
const permissionBanner = document.getElementById("permission-banner");
const adminUserChip = document.getElementById("admin-user-chip");

const statUsers = document.getElementById("stat-users");
const statFeedback = document.getElementById("stat-feedback");
const statAvgRating = document.getElementById("stat-avg-rating");
const statFiveStar = document.getElementById("stat-five-star");

const searchInput = document.getElementById("search-input");
const ratingFilter = document.getElementById("rating-filter");
const filterControls = document.getElementById("filter-controls");
const feedbackTbody = document.getElementById("feedback-tbody");
const feedbackEmpty = document.getElementById("feedback-empty");
const usersTbody = document.getElementById("users-tbody");
const usersEmpty = document.getElementById("users-empty");

const apkUrlInput = document.getElementById("apk-url-input");
const apkVersionInput = document.getElementById("apk-version-input");
const apkNotesInput = document.getElementById("apk-notes-input");
const releaseSaveStatus = document.getElementById("release-save-status");

let allUsers = [];
let allFeedback = [];
let activeTab = "feedback";
let unsubUsers = null;
let unsubFeedback = null;

function showAuthError(msg) {
  authError.textContent = msg;
  authError.classList.remove("hidden");
}

function clearAuthError() {
  authError.classList.add("hidden");
  authError.textContent = "";
}

document.getElementById("google-signin-btn").addEventListener("click", async () => {
  clearAuthError();
  try {
    await signInWithPopup(auth, new GoogleAuthProvider());
  } catch (err) {
    showAuthError(err.message || "Google sign-in failed.");
  }
});

document.getElementById("email-login-form").addEventListener("submit", async (e) => {
  e.preventDefault();
  clearAuthError();
  const email = document.getElementById("admin-email").value.trim();
  const password = document.getElementById("admin-password").value;
  try {
    await signInWithEmailAndPassword(auth, email, password);
  } catch (err) {
    showAuthError(err.message || "Email sign-in failed.");
  }
});

document.getElementById("signout-btn").addEventListener("click", async () => {
  stopListeners();
  await signOut(auth);
});

document.querySelectorAll(".tab-btn").forEach((btn) => {
  btn.addEventListener("click", () => {
    activeTab = btn.dataset.tab;
    document.querySelectorAll(".tab-btn").forEach((b) => b.classList.remove("active"));
    btn.classList.add("active");
    document.getElementById("feedback-tab").classList.toggle("hidden", activeTab !== "feedback");
    document.getElementById("users-tab").classList.toggle("hidden", activeTab !== "users");
    document.getElementById("hosting-tab").classList.toggle("hidden", activeTab !== "hosting");
    filterControls.classList.toggle("hidden", activeTab === "hosting");
    ratingFilter.classList.toggle("hidden", activeTab !== "feedback");
  });
});

document.getElementById("save-release-btn").addEventListener("click", async () => {
  releaseSaveStatus.textContent = "Saving...";
  try {
    await setDoc(doc(db, "config", "appRelease"), {
      apkUrl: apkUrlInput.value.trim(),
      versionName: apkVersionInput.value.trim() || "1.0.0",
      releaseNotes: apkNotesInput.value.trim(),
      updatedAtEpochMs: Date.now()
    });
    releaseSaveStatus.textContent = "Saved! Download page updated.";
  } catch (err) {
    releaseSaveStatus.textContent = "Save failed: " + err.message;
  }
});

searchInput.addEventListener("input", renderAll);
ratingFilter.addEventListener("change", renderAll);
document.getElementById("export-csv-btn").addEventListener("click", exportCurrentCsv);

onAuthStateChanged(auth, async (user) => {
  stopListeners();
  if (!user) {
    authScreen.classList.remove("hidden");
    dashboardScreen.classList.add("hidden");
    return;
  }

  authScreen.classList.add("hidden");
  dashboardScreen.classList.remove("hidden");
  adminUserChip.textContent = user.email || user.uid;

  if ((user.email || "").toLowerCase() !== ADMIN_EMAIL || !user.emailVerified) {
    permissionBanner.textContent =
      `Signed in as ${user.email || user.uid}. Admin access requires verified ${ADMIN_EMAIL}.`;
    permissionBanner.classList.remove("hidden");
  } else {
    permissionBanner.classList.add("hidden");
  }

  startListeners();
  try {
    const relSnap = await getDoc(doc(db, "config", "appRelease"));
    if (relSnap.exists()) {
      const d = relSnap.data();
      apkUrlInput.value = d.apkUrl || "";
      apkVersionInput.value = d.versionName || "1.0.0";
      apkNotesInput.value = d.releaseNotes || "";
    }
  } catch (_) {}
});

function startListeners() {
  const usersQ = query(collection(db, "users"), orderBy("createdAtEpochMs", "desc"));
  unsubUsers = onSnapshot(
    usersQ,
    (snap) => {
      allUsers = snap.docs.map((d) => ({ id: d.id, ...d.data() }));
      renderAll();
    },
    (err) => {
      permissionBanner.textContent = `Firestore users error: ${err.message}`;
      permissionBanner.classList.remove("hidden");
    }
  );

  const fbQ = query(collection(db, "feedback"), orderBy("submittedAtEpochMs", "desc"));
  unsubFeedback = onSnapshot(
    fbQ,
    (snap) => {
      allFeedback = snap.docs.map((d) => ({ id: d.id, ...d.data() }));
      renderAll();
    },
    (err) => {
      permissionBanner.textContent = `Firestore feedback error: ${err.message}`;
      permissionBanner.classList.remove("hidden");
    }
  );
}

function stopListeners() {
  if (unsubUsers) { unsubUsers(); unsubUsers = null; }
  if (unsubFeedback) { unsubFeedback(); unsubFeedback = null; }
}

function renderAll() {
  statUsers.textContent = String(allUsers.length);
  statFeedback.textContent = String(allFeedback.length);
  if (allFeedback.length > 0) {
    const sum = allFeedback.reduce((acc, f) => acc + (Number(f.rating) || 0), 0);
    statAvgRating.textContent = `${(sum / allFeedback.length).toFixed(1)} ★`;
    statFiveStar.textContent = String(allFeedback.filter((f) => Number(f.rating) === 5).length);
  } else {
    statAvgRating.textContent = "—";
    statFiveStar.textContent = "0";
  }

  const q = searchInput.value.trim().toLowerCase();
  const rFilter = ratingFilter.value;

  const filteredFeedback = allFeedback.filter((f) => {
    const matchesRating = rFilter === "all" || String(f.rating) === rFilter;
    const hay = `${f.userId || ""} ${f.userName || ""} ${f.userEmail || ""} ${f.topic || ""} ${f.comment || ""}`.toLowerCase();
    return matchesRating && (!q || hay.includes(q));
  });

  feedbackTbody.innerHTML = "";
  feedbackEmpty.classList.toggle("hidden", filteredFeedback.length > 0);
  filteredFeedback.forEach((f) => {
    const tr = document.createElement("tr");
    const stars = "★".repeat(f.rating || 0) + "☆".repeat(Math.max(0, 5 - (f.rating || 0)));
    tr.innerHTML = `
      <td><span class="stars">${stars}</span><div><small>${f.rating || 0}/5</small></div></td>
      <td>
        <strong>${escapeHtml(f.userName || "Unknown")}</strong>
        <div class="uid-text">${escapeHtml(f.userId || "")}</div>
        <div class="uid-text">${escapeHtml(f.userEmail || "")}</div>
      </td>
      <td><span class="topic-pill">${escapeHtml(f.topic || "General")}</span></td>
      <td>${escapeHtml(f.comment || "—")}</td>
      <td><small>${formatDate(f.submittedAtEpochMs)}</small></td>
      <td><button class="btn-danger-sm" data-del="${escapeHtml(f.id)}">Delete</button></td>
    `;
    tr.querySelector("[data-del]").addEventListener("click", async () => {
      if (confirm("Delete this feedback entry?")) {
        await deleteDoc(doc(db, "feedback", f.id));
      }
    });
    feedbackTbody.appendChild(tr);
  });

  const filteredUsers = allUsers.filter((u) => {
    const hay = `${u.userId || u.id} ${u.fullName || ""} ${u.email || ""} ${u.phone || ""}`.toLowerCase();
    return !q || hay.includes(q);
  });

  usersTbody.innerHTML = "";
  usersEmpty.classList.toggle("hidden", filteredUsers.length > 0);
  filteredUsers.forEach((u) => {
    const uid = u.userId || u.id;
    const tr = document.createElement("tr");
    tr.innerHTML = `
      <td>
        <span class="uid-text">${escapeHtml(uid)}</span>
        <button class="btn-copy" data-copy="${escapeHtml(uid)}">Copy</button>
      </td>
      <td><strong>${escapeHtml(u.fullName || "—")}</strong></td>
      <td>${escapeHtml(u.email || "—")}</td>
      <td>${escapeHtml(u.phone || "—")}</td>
      <td><small>${formatDate(u.createdAtEpochMs)}</small></td>
      <td><small>${formatDate(u.lastLoginAtEpochMs)}</small></td>
    `;
    tr.querySelector("[data-copy]").addEventListener("click", (e) => {
      navigator.clipboard?.writeText(uid);
      e.target.textContent = "Copied";
      setTimeout(() => (e.target.textContent = "Copy"), 1200);
    });
    usersTbody.appendChild(tr);
  });
}

function exportCurrentCsv() {
  let rows = [];
  let filename = "mediconnect-export.csv";
  if (activeTab === "users") {
    filename = "mediconnect-users.csv";
    rows.push(["User ID", "Full Name", "Email", "Phone", "Registered", "Last Login"]);
    allUsers.forEach((u) => {
      rows.push([
        u.userId || u.id,
        u.fullName || "",
        u.email || "",
        u.phone || "",
        formatDate(u.createdAtEpochMs),
        formatDate(u.lastLoginAtEpochMs)
      ]);
    });
  } else {
    filename = "mediconnect-feedback.csv";
    rows.push(["Rating", "User ID", "User Name", "Email", "Topic", "Comment", "Submitted"]);
    allFeedback.forEach((f) => {
      rows.push([
        f.rating || 0,
        f.userId || "",
        f.userName || "",
        f.userEmail || "",
        f.topic || "",
        f.comment || "",
        formatDate(f.submittedAtEpochMs)
      ]);
    });
  }
  const csv = rows
    .map((r) => r.map((cell) => `"${String(cell).replace(/"/g, '""')}"`).join(","))
    .join("\n");
  const blob = new Blob([csv], { type: "text/csv;charset=utf-8;" });
  const a = document.createElement("a");
  a.href = URL.createObjectURL(blob);
  a.download = filename;
  a.click();
}

function formatDate(ms) {
  if (!ms) return "—";
  return new Date(Number(ms)).toLocaleString();
}

function escapeHtml(str) {
  return String(str)
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;");
}
