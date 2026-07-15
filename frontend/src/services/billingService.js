import api from "./api";

export async function fetchPlans() {
  const { data } = await api.get("/api/billing/plans");
  return data;
}

export async function fetchBillingStatus() {
  const { data } = await api.get("/api/billing/status");
  return data;
}

export async function startUpiPayment(planCode) {
  const { data } = await api.post("/api/billing/upi/start", { planCode });
  return data;
}

export async function submitUpiUtr(paymentRef, utr) {
  const { data } = await api.post("/api/billing/upi/submit-utr", { paymentRef, utr });
  return data;
}

export async function fetchPendingPayments() {
  const { data } = await api.get("/api/billing/upi/pending");
  return data;
}

export async function fetchPaymentHistory() {
  const { data } = await api.get("/api/billing/upi/history");
  return data;
}

export async function fetchNewPaymentCount() {
  const { data } = await api.get("/api/billing/upi/new-count");
  return data;
}

export async function approvePaymentAsOwner(paymentRef) {
  const { data } = await api.post("/api/billing/upi/approve-owner", { paymentRef });
  return data;
}

export async function rejectPaymentAsOwner(paymentRef) {
  const { data } = await api.post("/api/billing/upi/reject-owner", { paymentRef });
  return data;
}

export async function correctPaymentStatus(paymentRef, status) {
  const { data } = await api.post("/api/billing/upi/correct-status", { paymentRef, status });
  return data;
}

/** @deprecated Razorpay optional — UPI QR is primary */
export async function createOrder(planCode) {
  const { data } = await api.post("/api/billing/create-order", { planCode });
  return data;
}

export async function verifyPayment(payload) {
  const { data } = await api.post("/api/billing/verify", payload);
  return data;
}
