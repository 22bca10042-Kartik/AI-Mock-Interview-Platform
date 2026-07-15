import { useEffect, useState } from "react";
import { Check, Clock, History, RefreshCw, X } from "lucide-react";
import AppLayout from "../components/AppLayout";
import {
  approvePaymentAsOwner,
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

function PaymentApprovals() {
  const user = getStoredUser();
  const [tab, setTab] = useState("new");
  const [newPayments, setNewPayments] = useState([]);
  const [history, setHistory] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [message, setMessage] = useState("");
  const [busy, setBusy] = useState("");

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

  const list = tab === "new" ? newPayments : history;

  return (
    <AppLayout>
      <div className="approvals-page">
        <div className="approvals-header">
          <div>
            <h1>Payment approvals</h1>
            <p>Review UPI payments. Approve to unlock Pro, or reject if the payment is invalid.</p>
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
            {list.map((p) => (
              <li key={`${p.paymentRef}-${p.status}`} className="approvals-card">
                <div className="approvals-card-body">
                  <div className="approvals-card-top">
                    <strong>{p.userName || "—"}</strong>
                    <span className={`approvals-status status-${(p.status || "").toLowerCase()}`}>
                      {statusLabel(p.status)}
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
              </li>
            ))}
          </ul>
        )}
      </div>
    </AppLayout>
  );
}

export default PaymentApprovals;
