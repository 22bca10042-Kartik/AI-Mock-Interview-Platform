import { useEffect, useState } from "react";
import { Check, Clock, History, Pencil, RefreshCw, X } from "lucide-react";
import AppLayout from "../components/AppLayout";
import {
  approvePaymentAsOwner,
  correctPaymentStatus,
  fetchPaymentHistory,
  fetchPendingPayments,
  rejectPaymentAsOwner,
} from "../services/billingService";
import { getStoredUser } from "../services/userService";
import { Navigate } from "react-router-dom";

function formatWhen(iso) {
  if (!iso) return "—";
  try {
    const d = new Date(iso);
    if (Number.isNaN(d.getTime())) return String(iso);
    return d.toLocaleString(undefined, {
      dateStyle: "medium",
      timeStyle: "short",
    });
  } catch {
    return String(iso);
  }
}

function statusLabel(status) {
  const s = (status || "").toUpperCase();
  if (s === "PAID" || s === "APPROVED") return "Approved";
  if (s === "REJECTED") return "Rejected";
  return status || "—";
}

function normalizeStatus(status) {
  const s = (status || "").toUpperCase();
  if (s === "APPROVED") return "PAID";
  return s;
}

function PaymentApprovals() {
  const user = getStoredUser();
  const [tab, setTab] = useState("new");
  const [newPayments, setNewPayments] = useState([]);
  const [history, setHistory] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [message, setMessage] = useState("");
  const [busy, setBusy] = useState("");
  const [editingRef, setEditingRef] = useState("");

  const load = async ({ silent = false } = {}) => {
    if (!silent) setLoading(true);
    setError("");
    let loadError = "";
    try {
      const pending = await fetchPendingPayments();
      setNewPayments((pending.payments || []).filter((p) => p.utr));
    } catch (e) {
      loadError = e.response?.data?.message || e.message || "Could not load new payments";
    }
    try {
      const hist = await fetchPaymentHistory();
      setHistory(hist.payments || []);
    } catch (e) {
      const histErr = e.response?.data?.message || e.message || "Could not load history";
      loadError = loadError ? `${loadError}; ${histErr}` : histErr;
    }
    if (loadError) setError(loadError);
    if (!silent) setLoading(false);
  };

  useEffect(() => {
    load();
  }, []);

  if (!user?.owner) {
    return <Navigate to="/dashboard" replace />;
  }

  const moveToHistory = (paymentRef, nextStatus) => {
    const item = newPayments.find((p) => p.paymentRef === paymentRef);
    setNewPayments((prev) => prev.filter((p) => p.paymentRef !== paymentRef));
    if (item) {
      const decided = {
        ...item,
        status: nextStatus,
        decidedAt: new Date().toISOString(),
      };
      setHistory((prev) => [decided, ...prev.filter((p) => p.paymentRef !== paymentRef)]);
    }
    setTab("history");
  };

  const approve = async (paymentRef) => {
    setBusy(paymentRef);
    setMessage("");
    setError("");
    try {
      const res = await approvePaymentAsOwner(paymentRef);
      setMessage(res.message || "Approved");
      moveToHistory(paymentRef, "PAID");
      await load({ silent: true });
      setTab("history");
    } catch (e) {
      setError(e.response?.data?.message || e.message || "Approve failed");
    } finally {
      setBusy("");
    }
  };

  const reject = async (paymentRef) => {
    if (!window.confirm("Reject this payment request?")) return;
    setBusy(paymentRef);
    setMessage("");
    setError("");
    try {
      const res = await rejectPaymentAsOwner(paymentRef);
      setMessage(res.message || "Rejected");
      moveToHistory(paymentRef, "REJECTED");
      await load({ silent: true });
      setTab("history");
    } catch (e) {
      setError(e.response?.data?.message || e.message || "Reject failed");
    } finally {
      setBusy("");
    }
  };

  const correctStatus = async (paymentRef, nextStatus) => {
    const label = nextStatus === "PAID" ? "Approved" : "Rejected";
    const warn =
      nextStatus === "PAID"
        ? "Change this payment to Approved and unlock the plan for this user?"
        : "Change this payment to Rejected and revoke the plan for this user (if no other approved payment)?";
    if (!window.confirm(warn)) return;

    setBusy(paymentRef);
    setMessage("");
    setError("");
    try {
      const res = await correctPaymentStatus(paymentRef, nextStatus);
      setMessage(res.message || `Updated to ${label}`);
      setHistory((prev) =>
        prev.map((p) =>
          p.paymentRef === paymentRef
            ? { ...p, status: nextStatus, decidedAt: new Date().toISOString() }
            : p
        )
      );
      setEditingRef("");
      await load({ silent: true });
    } catch (e) {
      setError(e.response?.data?.message || e.message || "Could not update status");
    } finally {
      setBusy("");
    }
  };

  const list = tab === "new" ? newPayments : history;

  return (
    <AppLayout>
      <div className="approvals-page">
        <div className="approvals-header">
          <div>
            <h1>Payment approvals</h1>
            <p>
              Review UPI payments. Approve to unlock Pro, or reject if invalid. In History you can
              edit a mistaken decision.
            </p>
          </div>
          <button type="button" className="pricing-btn ghost" onClick={load} disabled={loading}>
            <RefreshCw size={16} /> Refresh
          </button>
        </div>

        <div className="approvals-tabs" role="tablist">
          <button
            type="button"
            role="tab"
            aria-selected={tab === "new"}
            className={`approvals-tab${tab === "new" ? " active" : ""}`}
            onClick={() => setTab("new")}
          >
            <Clock size={15} />
            New
            {newPayments.length > 0 && <span className="approvals-tab-count">{newPayments.length}</span>}
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={tab === "history"}
            className={`approvals-tab${tab === "history" ? " active" : ""}`}
            onClick={() => {
              setTab("history");
              setEditingRef("");
              load({ silent: true });
            }}
          >
            <History size={15} />
            History
            {history.length > 0 && <span className="approvals-tab-count">{history.length}</span>}
          </button>
        </div>

        {message && <div className="pricing-success">{message}</div>}
        {error && <div className="pricing-error">{error}</div>}

        {loading ? (
          <p className="dashboard-panel-empty">Loading…</p>
        ) : list.length === 0 ? (
          <div className="approvals-empty">
            <Clock size={28} />
            <p>{tab === "new" ? "No new payment requests." : "No approval history yet."}</p>
          </div>
        ) : (
          <ul className="approvals-list">
            {list.map((p) => {
              const status = normalizeStatus(p.status);
              const isEditing = editingRef === p.paymentRef;
              return (
                <li key={`${p.paymentRef}-${p.status}`} className="approvals-card">
                  <div className="approvals-card-body">
                    <div className="approvals-card-top">
                      <strong>{p.userName || "—"}</strong>
                      <span className={`approvals-status status-${status.toLowerCase()}`}>
                        {statusLabel(status)}
                      </span>
                    </div>
                    <p className="approvals-email">{p.email}</p>
                    <p>
                      {p.planCode} · {p.displayAmount}
                      {p.utr ? (
                        <>
                          {" "}
                          · UTR <code>{p.utr}</code>
                        </>
                      ) : (
                        " · waiting for UTR"
                      )}
                    </p>
                    <small>
                      {formatWhen(p.decidedAt || p.createdAt)} · Ref {p.paymentRef}
                    </small>
                  </div>

                  {tab === "new" && (
                    <div className="approvals-actions">
                      <button
                        type="button"
                        className="pricing-btn gold"
                        disabled={busy === p.paymentRef || !p.utr}
                        onClick={() => approve(p.paymentRef)}
                      >
                        <Check size={16} />
                        {busy === p.paymentRef ? "…" : "Approve"}
                      </button>
                      <button
                        type="button"
                        className="pricing-btn ghost danger-outline"
                        disabled={busy === p.paymentRef}
                        onClick={() => reject(p.paymentRef)}
                      >
                        <X size={16} />
                        Reject
                      </button>
                    </div>
                  )}

                  {tab === "history" && (
                    <div className="approvals-actions">
                      {!isEditing ? (
                        <button
                          type="button"
                          className="pricing-btn ghost"
                          disabled={busy === p.paymentRef}
                          onClick={() => setEditingRef(p.paymentRef)}
                        >
                          <Pencil size={16} />
                          Edit status
                        </button>
                      ) : (
                        <>
                          {status !== "PAID" && (
                            <button
                              type="button"
                              className="pricing-btn gold"
                              disabled={busy === p.paymentRef || !p.utr}
                              onClick={() => correctStatus(p.paymentRef, "PAID")}
                            >
                              <Check size={16} />
                              {busy === p.paymentRef ? "…" : "Set Approved"}
                            </button>
                          )}
                          {status !== "REJECTED" && (
                            <button
                              type="button"
                              className="pricing-btn ghost danger-outline"
                              disabled={busy === p.paymentRef}
                              onClick={() => correctStatus(p.paymentRef, "REJECTED")}
                            >
                              <X size={16} />
                              {busy === p.paymentRef ? "…" : "Set Rejected"}
                            </button>
                          )}
                          <button
                            type="button"
                            className="pricing-btn ghost"
                            disabled={busy === p.paymentRef}
                            onClick={() => setEditingRef("")}
                          >
                            Cancel
                          </button>
                        </>
                      )}
                    </div>
                  )}
                </li>
              );
            })}
          </ul>
        )}
      </div>
    </AppLayout>
  );
}

export default PaymentApprovals;
