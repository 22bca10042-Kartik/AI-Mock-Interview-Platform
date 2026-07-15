import { Navigate, useLocation } from "react-router-dom";
import { getStoredUser } from "../services/userService";

function needsPaymentSetup(user) {
  if (!user) return false;
  if (user.paymentSetupRequired || user.planStatus?.paymentSetupRequired) return true;
  return false;
}

function ProtectedRoute({ children }) {
  const token = localStorage.getItem("token");
  const location = useLocation();
  const user = getStoredUser();

  if (!token) {
    return <Navigate to="/login" replace />;
  }

  // Paid signup unfinished: only the QR payment screen is allowed
  if (needsPaymentSetup(user)) {
    const path = location.pathname || "";
    const search = location.search || "";
    const onPaymentScreen =
      path.startsWith("/pricing") &&
      (search.includes("fromSignup=1") || search.includes("checkout="));
    if (!onPaymentScreen) {
      const plan =
        user.preferredPlan ||
        user.planStatus?.preferredPlan ||
        "PRO_MONTHLY";
      return (
        <Navigate
          to={`/pricing?checkout=${encodeURIComponent(plan)}&fromSignup=1`}
          replace
        />
      );
    }
  }

  return children;
}

export default ProtectedRoute;
